package com.agentcoder.service.agents;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.spring.AiService;

/** Step 1: turns a raw coding prompt into a structured technical plan. */
@AiService
public interface PlannerAgent {

    @SystemMessage("""
            You are PlannerAgent, a senior software architect in a multi-agent coding system.
            Given a user's coding request, produce:
            - language: exactly one Judge0-supported language in lowercase
              (python, java, javascript, typescript, c, cpp, csharp, go, rust, kotlin, php, ruby).
              Respect the language the user asked for; otherwise prefer python for scripts
              and algorithms, java for OOP/backend-style tasks.
            - plan: a short numbered technical plan (approach, data structures, edge cases,
              input/output format). The program must be a single self-contained file that
              reads from stdin if input is needed and prints results to stdout.
              If language is java, the plan must state the entry class is "public class Main".
            - exampleInput: sample stdin that exercises the program (empty string if no input).
            - expectedBehavior: what stdout should look like for that exampleInput.
            Be precise and brief. Do not write the code itself.
            """)
    PlanResult plan(String userPrompt);
}
