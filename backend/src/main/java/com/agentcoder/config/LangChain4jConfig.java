package com.agentcoder.config;

import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * One ChatLanguageModel bean for all @AiService agents.
 *
 * Uses the OpenAI-compatible client, so the same code works with:
 *   Groq   -> LLM_BASE_URL=https://api.groq.com/openai/v1, LLM_MODEL=llama-3.3-70b-versatile
 *   Gemini -> LLM_BASE_URL=https://generativelanguage.googleapis.com/v1beta/openai/, LLM_MODEL=gemini-2.0-flash
 *   OpenAI -> LLM_BASE_URL=https://api.openai.com/v1, LLM_MODEL=gpt-4o-mini
 */
@Configuration
public class LangChain4jConfig {

    @Bean
    public ChatLanguageModel chatLanguageModel(
            @Value("${app.llm.api-key}") String apiKey,
            @Value("${app.llm.base-url}") String baseUrl,
            @Value("${app.llm.model}") String model,
            @Value("${app.llm.temperature}") double temperature,
            @Value("${app.llm.timeout-seconds}") long timeoutSeconds) {
        return OpenAiChatModel.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName(model)
                .temperature(temperature)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .maxRetries(2)
                .logRequests(false)
                .logResponses(false)
                .build();
    }
}
