package com.agentcoder.service.agents;

import java.util.List;

/** Structured verdict of CodeCheckerAgent for user-pasted code. */
public class CodeCheckResult {

    /** Quality score from 0 (does not run / badly broken) to 10 (correct and clean). */
    public int score;

    /** Short verdict, e.g. "Correct", "Has issues", or "Does not run". */
    public String verdict;

    /** One or two easy sentences explaining the verdict. */
    public String summary;

    /** Concrete problems found; empty when the code is correct. */
    public List<String> issues;

    /** Full corrected code when there are issues; empty string when none needed. */
    public String fixedCode;
}
