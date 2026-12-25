package com.agentcoder.dto;

import com.agentcoder.entity.AgentMessage;
import com.agentcoder.entity.AgentStatus;
import com.agentcoder.entity.ChatSession;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AgentDtos {

    private AgentDtos() {
    }

    public record AgentRunRequest(
            @NotBlank @Size(max = 8000) String prompt,
            @Size(max = 255) String title,
            /** Optional target language, e.g. "python". Null/blank/"auto" = planner decides. */
            @Size(max = 32) String language) {
    }

    /** "Check My Code": user-pasted code to run in the sandbox and review. */
    public record CodeCheckRequest(
            @NotBlank @Size(max = 20000) String code,
            @NotBlank @Size(max = 32) String language,
            @Size(max = 4000) String stdin) {
    }

    /** Result of a code check: score, verdict, issues, fixed code, run output. */
    public record CodeCheckResponse(
            String language,
            int score,
            String verdict,
            String summary,
            List<String> issues,
            String fixedCode,
            String executionOutput,
            String executionError,
            boolean ranSuccessfully,
            String timeComplexity,
            String spaceComplexity,
            String complexityReason,
            String dryRun) {
    }

    /** One Server-Sent Event pushed to the client on every agent transition. */
    public record AgentEvent(
            UUID sessionId,
            AgentStatus status,
            String agentName,
            String message,
            String code,
            String output,
            int iteration,
            /** Reviewer analysis; null on events before the review step. */
            String timeComplexity,
            String spaceComplexity,
            String complexityReason,
            String dryRun,
            Instant timestamp) {

        public static AgentEvent of(UUID sessionId, AgentStatus status, String agentName,
                                    String message, String code, String output, int iteration) {
            return new AgentEvent(sessionId, status, agentName, message, code, output,
                    iteration, null, null, null, null, Instant.now());
        }

        public static AgentEvent withAnalysis(UUID sessionId, AgentStatus status, String agentName,
                                              String message, String code, String output, int iteration,
                                              String timeComplexity, String spaceComplexity,
                                              String complexityReason, String dryRun) {
            return new AgentEvent(sessionId, status, agentName, message, code, output,
                    iteration, timeComplexity, spaceComplexity, complexityReason, dryRun,
                    Instant.now());
        }
    }

    public record MessageResponse(
            UUID id, String role, String agentName, String content, String codeOutput,
            AgentStatus status, int iteration, Instant createdAt) {

        public static MessageResponse from(AgentMessage message) {
            return new MessageResponse(message.getId(), message.getRole().name(),
                    message.getAgentName(), message.getContent(), message.getCodeOutput(),
                    message.getStatus(), message.getIteration(), message.getCreatedAt());
        }
    }

    public record SessionSummaryResponse(
            UUID id, String title, String prompt, String language, AgentStatus status,
            Instant createdAt, Instant updatedAt) {

        public static SessionSummaryResponse from(ChatSession session) {
            return new SessionSummaryResponse(session.getId(), session.getTitle(),
                    session.getPrompt(), session.getLanguage(), session.getStatus(),
                    session.getCreatedAt(), session.getUpdatedAt());
        }
    }

    public record SessionDetailResponse(
            UUID id, String title, String prompt, String language, AgentStatus status,
            Instant createdAt, Instant updatedAt, List<MessageResponse> messages) {

        public static SessionDetailResponse from(ChatSession session, List<AgentMessage> messages) {
            return new SessionDetailResponse(session.getId(), session.getTitle(),
                    session.getPrompt(), session.getLanguage(), session.getStatus(),
                    session.getCreatedAt(), session.getUpdatedAt(),
                    messages.stream().map(MessageResponse::from).toList());
        }
    }
}
