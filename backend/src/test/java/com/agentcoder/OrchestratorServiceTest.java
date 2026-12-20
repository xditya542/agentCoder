package com.agentcoder;

import com.agentcoder.service.OrchestratorService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrchestratorServiceTest {

    @Test
    void maxIterationsGuardrailIsThree() {
        assertEquals(3, OrchestratorService.MAX_ITERATIONS);
    }
}
