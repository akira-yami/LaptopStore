package org.akira.laptopstore.ai.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.akira.laptopstore.ai.dto.ContextualChatRequest;
import org.akira.laptopstore.ai.dto.ContextualChatResponse.ProductCard;
import org.akira.laptopstore.ai.service.AiTokenQuotaService;
import org.akira.laptopstore.ai.service.ChatbotCatalogService;
import org.akira.laptopstore.ai.service.ChatbotService;
import org.akira.laptopstore.catalog.dto.response.CatalogProductAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.CatalogVariantAiSnapshot;
import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse;
import org.akira.laptopstore.catalog.dto.response.SuggestionProductResponse;
import org.akira.laptopstore.catalog.service.CatalogAiQueryService;
import org.akira.laptopstore.catalog.service.DiscoveryService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.chat.client.autoconfigure.ChatClientAutoConfiguration;
import org.springframework.ai.model.deepseek.autoconfigure.DeepSeekChatAutoConfiguration;
import org.springframework.ai.model.deepseek.autoconfigure.DeepSeekChatProperties;
import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiEmbeddingConnectionAutoConfiguration;
import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiTextEmbeddingAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreAutoConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

class DeepSeekAutoConfigurationFallbackTest {

    private static final ProductCard PRODUCT = new ProductCard(1L, 101L, "ThinkPad T14", BigDecimal.valueOf(22_000_000),
            null);

    @Test
    void chatbotKeepsVerifiedProductsWhenNoApiKeysAreConfigured() {
        try (var context = start("--DEEPSEEK_API_KEY=")) {
            assertThat(context.getBeansOfType(ChatClient.Builder.class)).isEmpty();
            assertThat(context.getBeansOfType(EmbeddingModel.class)).isEmpty();
            assertThat(context.getBeansOfType(VectorStore.class)).isEmpty();

            var response = context.getBean(ChatbotService.class)
                    .contextualChat(new ContextualChatRequest("Tư vấn", "conv-1", List.of(101L)));
            assertThat(response.products()).containsExactly(PRODUCT);
            assertThat(response.text()).contains("tạm thời không khả dụng");
        }
    }

    @Test
    void deepSeekKeyEnablesChatWithoutAGeminiKey() {
        try (var context = start("--DEEPSEEK_API_KEY=deepseek-test-key")) {
            assertThat(context.getBeansOfType(ChatClient.Builder.class)).hasSize(1);
            assertThat(context.getBeansOfType(DeepSeekChatModel.class)).hasSize(1);
            assertThat(context.getBean(DeepSeekChatProperties.class).toOptions().getModel())
                    .isEqualTo("deepseek-flash");
            assertThat(context.getBean(AIProperties.class).getModel()).isEqualTo("deepseek-flash");
            assertThat(context.getBeansOfType(EmbeddingModel.class)).isEmpty();
        }
    }

    @Test
    void chatbotFindsVerifiedProductsByNameWithoutAVectorStore() {
        try (var context = start("--DEEPSEEK_API_KEY=")) {
            var response = context.getBean(ChatbotService.class)
                    .contextualChat(new ContextualChatRequest("ThinkPad", "conv-2", List.of()));
            assertThat(response.products()).containsExactly(PRODUCT);
        }
    }

    private ConfigurableApplicationContext start(String deepSeekKeyArgument) {
        return new SpringApplicationBuilder(AiTestConfig.class)
                .web(WebApplicationType.NONE)
                .run(deepSeekKeyArgument, "--GOOGLE_GENAI_API_KEY=", "--AI_API_KEY=", "--AI_ENABLED=true",
                        "--DEEPSEEK_CHAT_MODEL=deepseek-flash", "--spring.main.banner-mode=off");
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import({ AIProperties.class, AiTokenQuotaProperties.class, AiTokenQuotaService.class,
            ChatbotCatalogService.class, ChatbotService.class })
    @ImportAutoConfiguration({ DeepSeekChatAutoConfiguration.class, ChatClientAutoConfiguration.class,
            ToolCallingAutoConfiguration.class, GoogleGenAiEmbeddingConnectionAutoConfiguration.class,
            GoogleGenAiTextEmbeddingAutoConfiguration.class, PgVectorStoreAutoConfiguration.class })
    static class AiTestConfig {

        @Bean
        CatalogAiQueryService catalogAiQueryService() {
            CatalogAiQueryService catalog = mock(CatalogAiQueryService.class);
            var variant = new CatalogVariantAiSnapshot(101L, 1L, "ThinkPad T14", "T14", "16 GB", "512 GB",
                    null, BigDecimal.valueOf(22_000_000), 1, true, true, null, null, null, null, null, null, null,
                    BigDecimal.valueOf(22_000_000), null);
            when(catalog.getVariantsForAiByIds(List.of(101L))).thenReturn(List.of(variant));
            when(catalog.getProductsForAiByIds(List.of(1L))).thenReturn(List.of(new CatalogProductAiSnapshot(
                    1L, "ThinkPad T14", null, null, null, null, null, null, null, null,
                    null, null, null, true, null, List.of(variant))));
            return catalog;
        }

        @Bean
        DiscoveryService discoveryService() {
            DiscoveryService discovery = mock(DiscoveryService.class);
            var suggestion = new SuggestionProductResponse(1L, 101L, "ThinkPad T14", PRODUCT.price(), null, true);
            when(discovery.suggest("ThinkPad")).thenReturn(new DiscoverySuggestionResponse(
                    DiscoverySuggestionResponse.Mode.SEARCH, List.of(), List.of(suggestion)));
            return discovery;
        }
    }
}
