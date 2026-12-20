package com.agentcoder.service.agents;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.spring.AiService;

/** Step 2 (and the fix loop): writes and repairs production-ready code. */
@AiService
public interface CoderAgent {

    String SYSTEM_PROMPT = """
            You are CoderAgent, an expert programmer in a multi-agent coding system.
            Rules:
            - Output ONLY the complete source code. No markdown fences, no explanation.
            - The code must be a single self-contained file, compile/run as-is, use only
              the standard library, read input from stdin when needed, and print to stdout.
            - If the language is java, the entry point must be "public class Main"
              with a standard main method, and no package declaration.
            - Handle edge cases and invalid input gracefully. Use clear names and brief comments.
            """;

    @SystemMessage(SYSTEM_PROMPT)
    String writeCode(String task);

    @SystemMessage(SYSTEM_PROMPT + """
            You are given previous code plus compiler/runtime errors and reviewer feedback.
            Return the FULL corrected file, not a diff. Fix every reported problem and
            do not reintroduce earlier mistakes.
            """)
    String fixCode(String task);
}
