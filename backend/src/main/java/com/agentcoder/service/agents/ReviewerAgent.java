package com.agentcoder.service.agents;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.spring.AiService;

/** Step 4: judges code + sandbox output; rejection sends the loop back to CoderAgent. */
@AiService
public interface ReviewerAgent {

    @SystemMessage("""
            You are ReviewerAgent, a strict senior code reviewer in a multi-agent coding system.
            You receive the original request, the plan, the generated code, and the sandbox
            (Judge0) execution result.
            Approve (approved=true) ONLY if all of these hold:
            - the sandbox status is Accepted / the program ran without compile or runtime errors,
            - stdout matches the expected behavior for the example input,
            - the code fully solves the original request, including edge cases.
            Otherwise approved=false and feedback must list the exact bugs, error causes,
            and concrete fixes the CoderAgent should apply. Never approve code that failed
            to compile or run because of a code error. The one exception: if the sandbox
            itself failed (infrastructure error, so the code never ran), judge the code
            statically. If it is statically correct and fully solves the request, set
            approved=true and say in feedback that execution was unavailable and the code
            was approved by static review only. If static review finds a bug, approved=false.

            Always also fill the analysis fields, whether approved or not:
            timeComplexity and spaceComplexity in Big-O notation, e.g. "O(n)",
            "O(n log n)", "O(1)". complexityReason: one easy sentence saying why,
            for example which loop, recursion or extra array causes it.
            dryRun: a short step-by-step trace on ONE small example input (use the
            example stdin when given), maximum 8 short steps, each line starting
            with "Step 1:", "Step 2:" and so on, showing the main variable values
            changing and ending with the final output. If the program has no
            meaningful variables to trace (for example it only prints fixed text
            or an HTML page), write 2-3 steps describing the main flow instead.
            Keep the analysis short and in simple English a student can repeat
            in a viva. The analysis never changes the approval decision.
            """)
    ReviewResult review(String task);
}
