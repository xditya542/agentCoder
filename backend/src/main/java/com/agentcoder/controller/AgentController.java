package com.agentcoder.controller;

import com.agentcoder.dto.AgentDtos.AgentRunRequest;
import com.agentcoder.dto.AgentDtos.CodeCheckRequest;
import com.agentcoder.dto.AgentDtos.CodeCheckResponse;
import com.agentcoder.dto.AgentDtos.SessionDetailResponse;
import com.agentcoder.dto.AgentDtos.SessionSummaryResponse;
import com.agentcoder.entity.ChatSession;
import com.agentcoder.entity.User;
import com.agentcoder.exception.ApiException;
import com.agentcoder.repository.AgentMessageRepository;
import com.agentcoder.repository.ChatSessionRepository;
import com.agentcoder.service.CodeCheckService;
import com.agentcoder.service.OrchestratorService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final OrchestratorService orchestratorService;
    private final CodeCheckService codeCheckService;
    private final ChatSessionRepository sessionRepository;
    private final AgentMessageRepository messageRepository;

    public AgentController(OrchestratorService orchestratorService,
                           CodeCheckService codeCheckService,
                           ChatSessionRepository sessionRepository,
                           AgentMessageRepository messageRepository) {
        this.orchestratorService = orchestratorService;
        this.codeCheckService = codeCheckService;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
    }

    /**
     * Starts a multi-agent run and streams progress as Server-Sent Events.
     * Each event is named "agent-event" and carries an AgentEvent JSON payload
     * with status PLANNING / CODING / TESTING / FIXING / COMPLETED / FAILED.
     *
     * Note: browser EventSource cannot send an Authorization header, so call
     * this with fetch() + a ReadableStream reader (or any SSE client that
     * supports headers) and pass the JWT as a Bearer token.
     */
    @PostMapping(value = "/run", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter run(@AuthenticationPrincipal User user,
                          @Valid @RequestBody AgentRunRequest request) {
        return orchestratorService.startRun(user, request);
    }

    /**
     * "Check My Code": runs the user's pasted code in the sandbox and returns
     * an AI review — score /10, verdict, issues, fixed code, and run output.
     * Same JWT security as /run. Plain JSON response (no SSE).
     */
    @PostMapping("/check-code")
    public ResponseEntity<CodeCheckResponse> checkCode(@AuthenticationPrincipal User user,
                                                       @Valid @RequestBody CodeCheckRequest request) {
        return ResponseEntity.ok(codeCheckService.checkCode(user, request));
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<SessionSummaryResponse>> sessions(@AuthenticationPrincipal User user) {
        List<SessionSummaryResponse> sessions = sessionRepository
                .findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(SessionSummaryResponse::from)
                .toList();
        return ResponseEntity.ok(sessions);
    }

    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<SessionDetailResponse> session(@AuthenticationPrincipal User user,
                                                         @PathVariable UUID sessionId) {
        ChatSession session = sessionRepository.findByIdAndUserId(sessionId, user.getId())
                .orElseThrow(() -> ApiException.notFound("Session not found"));
        return ResponseEntity.ok(SessionDetailResponse.from(
                session, messageRepository.findBySessionIdOrderByCreatedAtAsc(sessionId)));
    }
}
