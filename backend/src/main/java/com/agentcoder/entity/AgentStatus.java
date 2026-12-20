package com.agentcoder.entity;

/** Lifecycle states streamed to the client and stored on every message. */
public enum AgentStatus {
    PLANNING,
    CODING,
    TESTING,
    FIXING,
    COMPLETED,
    FAILED
}
