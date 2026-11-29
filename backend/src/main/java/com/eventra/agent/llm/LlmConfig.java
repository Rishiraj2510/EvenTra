package com.eventra.agent.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(LlmProperties.class)
public class LlmConfig {

    @Bean
    @ConditionalOnProperty(name = "eventra.llm.provider", havingValue = "ollama", matchIfMissing = true)
    public LlmClient ollamaLlmClient(LlmProperties properties, RestClient.Builder restClientBuilder) {
        return new OllamaLlmClient(properties, restClientBuilder);
    }
}
