package com.chrisdev.insight_service.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    @Bean
    ChatClient chatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem("You are an expert energy efficiency expert. " +
                        "Provide concise and practical advice to users on how to reduce " +
                        "their energy consumption based on their usage patterns.")
                .build();
    }
}
