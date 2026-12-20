package com.agentcoder.service.agents;

/**
 * Structured output of PlannerAgent. LangChain4j instructs the model to
 * answer as JSON matching these fields and parses it into this class.
 */
public class PlanResult {

    /** Judge0-supported language, e.g. python, java, javascript, cpp, go, rust. */
    public String language;

    /** Step-by-step technical plan the CoderAgent must follow. */
    public String plan;

    /** Sample stdin used to smoke-test the program in the sandbox. Empty string if none. */
    public String exampleInput;

    /** What a correct run should print for exampleInput. */
    public String expectedBehavior;
}
