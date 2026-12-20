package com.agentcoder.service;

import com.agentcoder.dto.AgentDtos.AgentEvent;
import com.agentcoder.dto.AgentDtos.AgentRunRequest;
import com.agentcoder.entity.AgentMessage;
import com.agentcoder.entity.AgentStatus;
import com.agentcoder.entity.ChatSession;
import com.agentcoder.entity.MessageRole;
import com.agentcoder.entity.User;
import com.agentcoder.repository.AgentMessageRepository;
import com.agentcoder.repository.ChatSessionRepository;
import com.agentcoder.service.SandboxService.ExecutionResult;
import com.agentcoder.service.agents.CoderAgent;
import com.agentcoder.service.agents.PlanResult;
import com.agentcoder.service.agents.PlannerAgent;
import com.agentcoder.service.agents.ReviewResult;
import com.agentcoder.service.agents.ReviewerAgent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Stateful multi-agent loop:
 *
 *   PlannerAgent -> CoderAgent -> SandboxService (Judge0) -> ReviewerAgent
 *                        ^                                        |
 *                        +--------- errors / rejection -----------+
 *                        (at most MAX_ITERATIONS rounds)
 *
 * Every transition (PLANNING, CODING, TESTING, FIXING, COMPLETED, FAILED)
 * is persisted as an AgentMessage and streamed to the client over SSE.
 */
@Service
public class OrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(OrchestratorService.class);

    /** Hard guardrail: the fix loop can never run more than this many rounds. */
    public static final int MAX_ITERATIONS = 3;

    private static final long SSE_TIMEOUT_MS = 10 * 60 * 1000L;

    private final PlannerAgent plannerAgent;
    private final CoderAgent coderAgent;
    private final ReviewerAgent reviewerAgent;
    private final SandboxService sandboxService;
    private final ChatSessionRepository sessionRepository;
    private final AgentMessageRepository messageRepository;
    private final Executor agentExecutor;

    public OrchestratorService(PlannerAgent plannerAgent, CoderAgent coderAgent,
                               ReviewerAgent reviewerAgent, SandboxService sandboxService,
                               ChatSessionRepository sessionRepository,
                               AgentMessageRepository messageRepository,
                               @Qualifier("agentExecutor") Executor agentExecutor) {
        this.plannerAgent = plannerAgent;
        this.coderAgent = coderAgent;
        this.reviewerAgent = reviewerAgent;
        this.sandboxService = sandboxService;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.agentExecutor = agentExecutor;
    }

    /**
     * Creates the session synchronously (so the client immediately knows its id
     * from the first event), then runs the workflow on the agent executor.
     */
    public SseEmitter startRun(User user, AgentRunRequest request) {
        String prompt = request.prompt().trim();
        String title = request.title() != null && !request.title().isBlank()
                ? request.title().trim()
                : prompt.length() <= 80 ? prompt : prompt.substring(0, 80) + "...";

        ChatSession session = sessionRepository.save(new ChatSession(user, title, prompt));
        saveMessage(session, MessageRole.USER, "User", prompt, null, AgentStatus.PLANNING, 0);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> log.debug("SSE stream error for session {}", session.getId(), error));

        String requestedLanguage = normalizeRequestedLanguage(request.language());
        agentExecutor.execute(() -> runWorkflow(session.getId(), prompt, requestedLanguage, emitter));
        return emitter;
    }

    private void runWorkflow(UUID sessionId, String prompt, String requestedLanguage,
                             SseEmitter emitter) {
        String lastCode = null;
        ExecutionResult lastExecution = null;
        try {
            // ---- Step 1: plan -------------------------------------------------
            send(emitter, sessionId, AgentStatus.PLANNING, "PlannerAgent",
                    "Analyzing the request and creating a technical plan...", null, null, 0);

            String plannerPrompt = requestedLanguage == null
                    ? prompt
                    : prompt + "\n\n[Required target language: " + requestedLanguage
                            + ". Plan for this language only.]";
            PlanResult plan = plannerAgent.plan(plannerPrompt);
            if (plan == null) {
                throw new IllegalStateException("PlannerAgent returned no plan");
            }
            // A language chosen by the user wins over the planner's choice.
            String language = requestedLanguage != null
                    ? requestedLanguage
                    : normalizeLanguage(plan.language);
            String planText = plan.plan == null || plan.plan.isBlank()
                    ? "Implement the request directly." : plan.plan;
            String exampleInput = plan.exampleInput == null ? "" : plan.exampleInput;
            String expectedBehavior = plan.expectedBehavior == null ? "" : plan.expectedBehavior;

            ChatSession session = loadSession(sessionId);
            session.setLanguage(language);
            session.setStatus(AgentStatus.CODING);
            sessionRepository.save(session);
            saveMessage(session, MessageRole.ASSISTANT, "PlannerAgent",
                    "Language: " + language + "\n\n" + planText, null, AgentStatus.PLANNING, 0);
            send(emitter, sessionId, AgentStatus.PLANNING, "PlannerAgent",
                    "Plan ready. Target language: " + language, null, planText, 0);

            String feedback = null;

            // ---- Steps 2-4: code -> test -> review, with fix loop --------------
            for (int iteration = 1; iteration <= MAX_ITERATIONS; iteration++) {
                boolean fixing = iteration > 1;
                AgentStatus codingStatus = fixing ? AgentStatus.FIXING : AgentStatus.CODING;
                send(emitter, sessionId, codingStatus, "CoderAgent",
                        fixing ? "Fixing the code using sandbox errors and reviewer feedback (round "
                                        + iteration + "/" + MAX_ITERATIONS + ")..."
                                : "Writing code from the plan...",
                        null, null, iteration);

                String code = fixing
                        ? coderAgent.fixCode(buildFixTask(prompt, language, planText, lastCode,
                                lastExecution, feedback))
                        : coderAgent.writeCode(buildCodeTask(prompt, language, planText,
                                exampleInput, expectedBehavior));
                code = stripMarkdownFences(code);
                if (code.isBlank()) {
                    throw new IllegalStateException("CoderAgent returned empty code");
                }
                lastCode = code;

                session = loadSession(sessionId);
                session.setStatus(AgentStatus.TESTING);
                sessionRepository.save(session);
                saveMessage(session, MessageRole.ASSISTANT, "CoderAgent",
                        fixing ? "Revised code (round " + iteration + ")" : "Generated code",
                        code, codingStatus, iteration);
                send(emitter, sessionId, codingStatus, "CoderAgent",
                        "Code ready. Sending it to the sandbox...", code, null, iteration);

                // ---- Step 3: sandbox verification ------------------------------
                send(emitter, sessionId, AgentStatus.TESTING, "SandboxService",
                        "Compiling and running the code in the sandbox...", code, null, iteration);
                ExecutionResult execution = sandboxService.execute(code, language, exampleInput);
                lastExecution = execution;

                session = loadSession(sessionId);
                saveMessage(session, MessageRole.SYSTEM, "SandboxService",
                        execution.source() + " status: " + execution.statusDescription(),
                        execution.combinedOutput(), AgentStatus.TESTING, iteration);
                send(emitter, sessionId, AgentStatus.TESTING, "SandboxService",
                        execution.success()
                                ? "Sandbox run succeeded."
                                : "Sandbox run reported problems: " + execution.statusDescription(),
                        code, execution.combinedOutput(), iteration);

                // ---- Step 4: review --------------------------------------------
                ReviewResult review = reviewerAgent.review(buildReviewTask(prompt, language,
                        planText, code, exampleInput, expectedBehavior, execution));
                boolean approved = review != null && review.approved;
                feedback = review == null || review.feedback == null
                        ? "Reviewer returned no feedback." : review.feedback;

                session = loadSession(sessionId);
                saveMessage(session, MessageRole.ASSISTANT, "ReviewerAgent", feedback,
                        null, AgentStatus.TESTING, iteration);

                boolean sandboxOk = execution.success() || execution.infrastructureError();
                if (approved && sandboxOk) {
                    session.setStatus(AgentStatus.COMPLETED);
                    sessionRepository.save(session);
                    saveMessage(session, MessageRole.ASSISTANT, "Orchestrator",
                            execution.infrastructureError()
                                    ? "Completed with static review only (sandbox was unreachable)."
                                    : "Completed. Code compiled, ran, and passed review.",
                            code, AgentStatus.COMPLETED, iteration);
                    send(emitter, sessionId, AgentStatus.COMPLETED, "ReviewerAgent",
                            feedback, code, execution.combinedOutput(), iteration);
                    emitter.complete();
                    return;
                }

                if (!approved) {
                    send(emitter, sessionId, AgentStatus.FIXING, "ReviewerAgent",
                            "Reviewer requested changes: " + feedback,
                            code, execution.combinedOutput(), iteration);
                }
            }

            // Guardrail reached: return the best effort instead of looping forever.
            ChatSession failed = loadSession(sessionId);
            failed.setStatus(AgentStatus.FAILED);
            sessionRepository.save(failed);
            String message = "Stopped after " + MAX_ITERATIONS
                    + " iterations without a passing run. Last reviewer feedback: " + feedback;
            saveMessage(failed, MessageRole.SYSTEM, "Orchestrator", message,
                    lastCode, AgentStatus.FAILED, MAX_ITERATIONS);
            send(emitter, sessionId, AgentStatus.FAILED, "Orchestrator", message,
                    lastCode, lastExecution == null ? null : lastExecution.combinedOutput(),
                    MAX_ITERATIONS);
            emitter.complete();
        } catch (Exception ex) {
            log.error("Agent run failed for session {}", sessionId, ex);
            try {
                ChatSession session = loadSession(sessionId);
                session.setStatus(AgentStatus.FAILED);
                sessionRepository.save(session);
                saveMessage(session, MessageRole.SYSTEM, "Orchestrator",
                        "Run failed: " + ex.getMessage(), lastCode, AgentStatus.FAILED, 0);
            } catch (Exception persistenceError) {
                log.error("Could not persist failure for session {}", sessionId, persistenceError);
            }
            send(emitter, sessionId, AgentStatus.FAILED, "Orchestrator",
                    "Run failed: " + ex.getMessage(), lastCode, null, 0);
            emitter.complete();
        }
    }

    // ------------------------------------------------------------------ tasks

    private String buildCodeTask(String prompt, String language, String plan,
                                 String exampleInput, String expectedBehavior) {
        return """
                User request:
                %s

                Target language: %s

                Technical plan:
                %s

                Example stdin:
                %s

                Expected behavior:
                %s

                Write the complete program now.
                """.formatted(prompt, language, plan, exampleInput, expectedBehavior);
    }

    private String buildFixTask(String prompt, String language, String plan, String previousCode,
                                ExecutionResult execution, String reviewerFeedback) {
        return """
                User request:
                %s

                Target language: %s

                Technical plan:
                %s

                Previous code:
                %s

                Sandbox result:
                %s

                Reviewer feedback:
                %s

                Return the full corrected program.
                """.formatted(prompt, language, plan, previousCode,
                execution == null ? "No sandbox result." : execution.combinedOutput(),
                reviewerFeedback == null ? "None." : reviewerFeedback);
    }

    private String buildReviewTask(String prompt, String language, String plan, String code,
                                   String exampleInput, String expectedBehavior,
                                   ExecutionResult execution) {
        return """
                User request:
                %s

                Target language: %s

                Technical plan:
                %s

                Code under review:
                %s

                Example stdin:
                %s

                Expected behavior:
                %s

                Sandbox result:
                %s

                Decide whether this solution is approved.
                """.formatted(prompt, language, plan, code, exampleInput, expectedBehavior,
                execution.combinedOutput());
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Canonical form of the language the user picked in the UI, or null when
     * they left it on Auto (or sent something the sandbox cannot run), in
     * which case the planner decides as before.
     */
    private String normalizeRequestedLanguage(String language) {
        if (language == null || language.isBlank()) {
            return null;
        }
        String normalized = switch (language.trim().toLowerCase()) {
            case "c++" -> "cpp";
            case "c#" -> "csharp";
            case "js" -> "javascript";
            case "ts" -> "typescript";
            case "python3" -> "python";
            default -> language.trim().toLowerCase();
        };
        if (normalized.equals("auto") || !sandboxService.supports(normalized)) {
            return null;
        }
        return normalized;
    }

    private String normalizeLanguage(String language) {
        if (language == null || language.isBlank() || !sandboxService.supports(language)) {
            return "python";
        }
        return language.trim().toLowerCase();
    }

    /** Models sometimes wrap code in ``` fences despite instructions. */
    static String stripMarkdownFences(String code) {
        if (code == null) {
            return "";
        }
        String trimmed = code.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline >= 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private ChatSession loadSession(UUID sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalStateException("Session not found: " + sessionId));
    }

    private void saveMessage(ChatSession session, MessageRole role, String agentName,
                             String content, String codeOutput, AgentStatus status, int iteration) {
        AgentMessage message = new AgentMessage(role, agentName, content, codeOutput, status, iteration);
        message.setSession(session);
        messageRepository.save(message);
    }

    private void send(SseEmitter emitter, UUID sessionId, AgentStatus status, String agentName,
                      String message, String code, String output, int iteration) {
        try {
            emitter.send(SseEmitter.event()
                    .name("agent-event")
                    .data(AgentEvent.of(sessionId, status, agentName, message, code, output, iteration)));
        } catch (IOException | IllegalStateException ex) {
            // Client disconnected; the run still finishes and is persisted.
            log.debug("Could not send SSE event for session {}: {}", sessionId, ex.getMessage());
        }
    }
}
