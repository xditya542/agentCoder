package com.agentcoder.service.agents;

/** Structured verdict of ReviewerAgent. */
public class ReviewResult {

    /** True only when the code is correct, complete, and the sandbox run succeeded. */
    public boolean approved;

    /** Concrete problems to fix, or a short approval note. */
    public String feedback;

    /** Big-O time complexity, e.g. "O(n log n)". */
    public String timeComplexity;

    /** Big-O space complexity, e.g. "O(1)" or "O(n)". */
    public String spaceComplexity;

    /** One easy sentence: why this complexity (loop, recursion, extra array...). */
    public String complexityReason;

    /** Short step-by-step dry run on one small example, max 8 steps. */
    public String dryRun;
}
