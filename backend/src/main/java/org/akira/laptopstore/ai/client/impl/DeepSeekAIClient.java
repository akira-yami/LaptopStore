package org.akira.laptopstore.ai.client.impl;

import lombok.extern.slf4j.Slf4j;
import org.akira.laptopstore.ai.client.AIModelClient;
import org.akira.laptopstore.ai.config.AIProperties;
import org.akira.laptopstore.ai.dto.AIChatRequest;
import org.akira.laptopstore.ai.dto.AIChatResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DeepSeekAIClient implements AIModelClient {

    private final AIProperties aiProperties;
    private final ObjectProvider<ChatClient.Builder> chatClientBuilderProvider;

    public DeepSeekAIClient(AIProperties aiProperties, ObjectProvider<ChatClient.Builder> chatClientBuilderProvider) {
        this.aiProperties = aiProperties;
        this.chatClientBuilderProvider = chatClientBuilderProvider;
    }

    @Override
    public AIChatResponse chat(AIChatRequest request) {
        long startTime = System.currentTimeMillis();
        ChatClient.Builder builder = chatClientBuilderProvider.getIfAvailable();

        if (!aiProperties.isEnabled()
                || builder == null
                || aiProperties.getApiKey() == null
                || aiProperties.getApiKey().isBlank()
                || "mock-key".equalsIgnoreCase(aiProperties.getApiKey())) {
            log.info("DeepSeek AI is not configured with a live API key; returning fallback guidance.");
            return AIChatResponse.builder()
                    .reply("Trợ lý AI hiện chưa sẵn sàng. Bạn có thể sử dụng SmartFit để chọn laptop phù hợp.")
                    .model(aiProperties.getModel())
                    .executionTimeMs(System.currentTimeMillis() - startTime)
                    .build();
        }

        try {
            ChatClient client = builder.build();
            var spec = client.prompt();
            if (request.getSystemInstruction() != null && !request.getSystemInstruction().isBlank()) {
                spec.system(request.getSystemInstruction());
            }
            String reply = spec.user(request.getPrompt()).call().content();
            return AIChatResponse.builder()
                    .reply(reply != null && !reply.isBlank()
                            ? reply
                            : "Trợ lý AI hiện chưa thể tạo phản hồi. Vui lòng thử lại sau.")
                    .model(aiProperties.getModel())
                    .executionTimeMs(System.currentTimeMillis() - startTime)
                    .build();
        } catch (RuntimeException ex) {
            log.warn("Spring AI DeepSeek call failed ({})", ex.getClass().getSimpleName());
            return AIChatResponse.builder()
                    .reply("Trợ lý AI DeepSeek đang tạm thời không phản hồi. Bạn vui lòng thử lại sau hoặc dùng SmartFit Advisor.")
                    .model(aiProperties.getModel())
                    .executionTimeMs(System.currentTimeMillis() - startTime)
                    .build();
        }
    }

    @Override
    public boolean isAvailable() {
        return aiProperties.isEnabled();
    }
}
