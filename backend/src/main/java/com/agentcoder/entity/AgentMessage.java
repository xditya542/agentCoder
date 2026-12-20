package com.agentcoder.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A single step in a run: the user prompt, a plan, generated code,
 * sandbox output, or a review verdict.
 */
@Entity
@Table(name = "agent_messages")
public class AgentMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private ChatSession session;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MessageRole role;

    /** PlannerAgent, CoderAgent, SandboxService, ReviewerAgent, Orchestrator, or User. */
    @Column(name = "agent_name", nullable = false, length = 60)
    private String agentName;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** Generated source code, or sandbox stdout/stderr, when this step produced any. */
    @Column(name = "code_output", columnDefinition = "TEXT")
    private String codeOutput;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AgentStatus status;

    /** 0 for planning, 1..MAX_ITERATIONS for code/test/review rounds. */
    @Column(nullable = false)
    private int iteration;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AgentMessage() {
        // JPA
    }

    public AgentMessage(MessageRole role, String agentName, String content,
                        String codeOutput, AgentStatus status, int iteration) {
        this.role = role;
        this.agentName = agentName;
        this.content = content;
        this.codeOutput = codeOutput;
        this.status = status;
        this.iteration = iteration;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public ChatSession getSession() { return session; }
    public void setSession(ChatSession session) { this.session = session; }
    public MessageRole getRole() { return role; }
    public String getAgentName() { return agentName; }
    public String getContent() { return content; }
    public String getCodeOutput() { return codeOutput; }
    public AgentStatus getStatus() { return status; }
    public int getIteration() { return iteration; }
    public Instant getCreatedAt() { return createdAt; }
}
