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
            """)
    ReviewResult review(String task);
}
