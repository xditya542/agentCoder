package com.agentcoder.service;

import com.agentcoder.dto.AgentDtos.CodeCheckRequest;
import com.agentcoder.dto.AgentDtos.CodeCheckResponse;
import com.agentcoder.entity.AgentMessage;
import com.agentcoder.entity.AgentStatus;
import com.agentcoder.entity.ChatSession;
import com.agentcoder.entity.MessageRole;
import com.agentcoder.entity.User;
import com.agentcoder.exception.ApiException;
import com.agentcoder.repository.ChatSessionRepository;
import com.agentcoder.service.SandboxService.ExecutionResult;
import com.agentcoder.service.agents.CodeCheckResult;
import com.agentcoder.service.agents.CodeCheckerAgent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Check My Code": runs user-pasted code in the sandbox, then asks
 * CodeCheckerAgent to review it (correctness, bugs, logic, security, style)
 * and returns a score out of 10, an issues list, and a fixed version.
 * The check is also saved as a chat session so it appears in History.
 */
@Service
public class CodeCheckService {

    private static final Logger log = LoggerFactory.getLogger(CodeCheckService.class);

    /** Matches Groq's "Please try again in 3.915s" rate-limit hint. */
    private static final Pattern RETRY_AFTER =
            Pattern.compile("try again in ([0-9]+(?:\\.[0-9]+)?)s", Pattern.CASE_INSENSITIVE);

    private static final long MAX_RATE_LIMIT_WAIT_MS = 20_000;

    private final SandboxService sandboxService;
    private final CodeCheckerAgent codeCheckerAgent;
    private final ChatSessionRepository sessionRepository;

    public CodeCheckService(SandboxService sandboxService,
                            CodeCheckerAgent codeCheckerAgent,
                            ChatSessionRepository sessionRepository) {
        this.sandboxService = sandboxService;
        this.codeCheckerAgent = codeCheckerAgent;
        this.sessionRepository = sessionRepository;
    }

    public CodeCheckResponse checkCode(User user, CodeCheckRequest request) {
        String language = normalizeLanguage(request.language());
        if (language == null || !sandboxService.supports(language)) {
            throw ApiException.badRequest(
                    "Unsupported language: " + request.language()
                            + ". Please choose Java, Python, C++, C, JavaScript, TypeScript,"
                            + " Go, Rust, PHP, Ruby or C#.");
        }
        String code = request.code();
        String stdin = request.stdin() == null ? "" : request.stdin();

        // 1. Really run the code in the sandbox (Judge0 -> Piston -> Wandbox).
        ExecutionResult execution = sandboxService.execute(code, language, stdin);

        // 2. AI review of code + execution result.
        CodeCheckResult review = reviewWithRateLimitRetry(buildTask(code, language, stdin, execution));
        if (review == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "The AI reviewer returned no result. Please try again in a minute.");
        }

        int score = Math.max(0, Math.min(10, review.score));
        String verdict = normalizeVerdict(review.verdict, score, execution);
        String summary = review.summary == null || review.summary.isBlank()
                ? "Code check complete." : review.summary.trim();
        List<String> issues = review.issues == null ? List.of()
                : review.issues.stream()
                        .filter(i -> i != null && !i.isBlank())
                        .map(String::trim)
                        .limit(6)
                        .toList();
        String fixedCode = stripMarkdownFences(review.fixedCode == null ? "" : review.fixedCode);
        if (issues.isEmpty() && score >= 9) {
            fixedCode = "";
        }

        String executionOutput = execution.stdout() == null ? "" : execution.stdout();
        String executionError = joinErrors(execution);

        CodeCheckResponse response = new CodeCheckResponse(
                language, score, verdict, summary, issues, fixedCode,
                executionOutput, executionError, execution.success(),
                clean(review.timeComplexity), clean(review.spaceComplexity),
                clean(review.complexityReason), clean(review.dryRun));

        saveToHistory(user, language, code, response, execution);
        return response;
    }

    /**
     * One LLM call; on a rate-limit error, wait the hinted seconds (capped)
     * and retry exactly once, so a Groq free-limit hit does not fail the check.
     */
    private CodeCheckResult reviewWithRateLimitRetry(String task) {
        try {
            return codeCheckerAgent.check(task);
        } catch (RuntimeException first) {
            if (!isRateLimit(first)) {
                throw friendlyAiError(first);
            }
            long waitMs = rateLimitWaitMs(first);
            log.info("Code check hit AI rate limit; waiting {} ms and retrying once", waitMs);
            try {
                Thread.sleep(waitMs);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                        "AI free limit reached. Please wait a minute and try again.");
            }
            try {
                return codeCheckerAgent.check(task);
            } catch (RuntimeException second) {
                throw friendlyAiError(second);
            }
        }
    }

    private ApiException friendlyAiError(RuntimeException error) {
        if (isRateLimit(error)) {
            return new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "AI free limit reached. Please wait a minute and try again.");
        }
        log.warn("Code check AI review failed", error);
        return new ApiException(HttpStatus.BAD_GATEWAY,
                "The AI reviewer could not check the code right now. Please try again.");
    }

    private boolean isRateLimit(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            String message = t.getMessage() == null ? "" : t.getMessage().toLowerCase();
            if (message.contains("rate limit") || message.contains("rate_limit")
                    || message.contains("429") || message.contains("too many requests")) {
                return true;
            }
        }
        return false;
    }

    private long rateLimitWaitMs(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t.getMessage() == null) {
                continue;
            }
            Matcher matcher = RETRY_AFTER.matcher(t.getMessage());
            if (matcher.find()) {
                double seconds = Double.parseDouble(matcher.group(1));
                long waitMs = (long) Math.ceil(seconds * 1000) + 500;
                return Math.min(waitMs, MAX_RATE_LIMIT_WAIT_MS);
            }
        }
        return 5_000;
    }

    private String buildTask(String code, String language, String stdin, ExecutionResult execution) {
        return """
                Language: %s

                Student code:
                %s

                Input (stdin) used for the run:
                %s

                Sandbox execution result:
                %s
                """.formatted(language, code,
                stdin.isBlank() ? "(no input)" : stdin,
                execution.combinedOutput());
    }

    /** Same normalization as OrchestratorService, so both features agree. */
    private String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) {
            return null;
        }
        return switch (language.trim().toLowerCase()) {
            case "c++" -> "cpp";
            case "c#" -> "csharp";
            case "js" -> "javascript";
            case "ts" -> "typescript";
            case "python3" -> "python";
            default -> language.trim().toLowerCase();
        };
    }

    private String normalizeVerdict(String verdict, int score, ExecutionResult execution) {
        if (verdict != null) {
            String v = verdict.trim();
            if (v.equalsIgnoreCase("Correct")) return "Correct";
            if (v.equalsIgnoreCase("Has issues")) return "Has issues";
            if (v.equalsIgnoreCase("Does not run")) return "Does not run";
        }
        if (!execution.success() && !execution.infrastructureError()) return "Does not run";
        return score >= 8 ? "Correct" : "Has issues";
    }

    private String joinErrors(ExecutionResult execution) {
        StringBuilder sb = new StringBuilder();
        if (execution.compileOutput() != null && !execution.compileOutput().isBlank()) {
            sb.append(execution.compileOutput().trim());
        }
        if (execution.stderr() != null && !execution.stderr().isBlank()) {
            if (!sb.isEmpty()) sb.append('\n');
            sb.append(execution.stderr().trim());
        }
        return sb.toString();
    }

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private String stripMarkdownFences(String code) {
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

    /**
     * Saves the check in History like a normal run. A history-save failure
     * must never fail the check itself, so it is logged and ignored.
     */
    private void saveToHistory(User user, String language, String code,
                               CodeCheckResponse response, ExecutionResult execution) {
        try {
            ChatSession session = new ChatSession(user, "Code check: " + language, code);
            session.setLanguage(language);
            session.setStatus(AgentStatus.COMPLETED);
            session.addMessage(new AgentMessage(MessageRole.USER, "User",
                    "Check this " + language + " code", code, AgentStatus.TESTING, 0));
            StringBuilder content = new StringBuilder()
                    .append("Score: ").append(response.score()).append("/10 — ")
                    .append(response.verdict()).append("\n\n").append(response.summary());
            if (!response.issues().isEmpty()) {
                content.append("\n\nIssues:");
                response.issues().forEach(issue -> content.append("\n- ").append(issue));
            }
            if (!response.timeComplexity().isBlank() || !response.dryRun().isBlank()) {
                content.append("\n\nTime Complexity: ").append(response.timeComplexity())
                        .append("\nSpace Complexity: ").append(response.spaceComplexity());
                if (!response.complexityReason().isBlank()) {
                    content.append("\n").append(response.complexityReason());
                }
                if (!response.dryRun().isBlank()) {
                    content.append("\n\nDry Run:\n").append(response.dryRun());
                }
            }
            String codeOutput = !response.fixedCode().isBlank()
                    ? response.fixedCode()
                    : execution.combinedOutput();
            session.addMessage(new AgentMessage(MessageRole.ASSISTANT, "CodeCheckerAgent",
                    content.toString(), codeOutput, AgentStatus.COMPLETED, 0));
            sessionRepository.save(session);
        } catch (RuntimeException e) {
            log.warn("Could not save code check to history", e);
        }
    }
}
