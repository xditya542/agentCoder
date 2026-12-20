package com.agentcoder.service.agents;

/** Structured verdict of ReviewerAgent. */
public class ReviewResult {

    /** True only when the code is correct, complete, and the sandbox run succeeded. */
    public boolean approved;

    /** Concrete problems to fix, or a short approval note. */
    public String feedback;
}
