package org.akira.laptopstore.ai.service;

import com.google.genai.errors.ClientException;
import org.akira.laptopstore.ai.dto.ContextualChatRequest;
import org.akira.laptopstore.ai.dto.ContextualChatResponse.ProductCard;
import org.akira.laptopstore.ai.service.result.ChatbotContext;
import org.akira.laptopstore.ai.tool.ChatbotTools;
import org.akira.laptopstore.exception.ValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.dao.DataAccessResourceFailureException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ChatbotServiceTest {

    @Test
    @DisplayName("Lỗi API key Google GenAI suy giảm nhẹ nhàng nhưng lỗi DB vẫn ném ra ngoài")
    void googleApiFailureDegradesGracefullyButDatabaseFailureSurfaces() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient client = mock(ChatClient.class);
        ChatbotCatalogService catalog = mock(ChatbotCatalogService.class);
        when(builder.build()).thenReturn(client);
        when(catalog.resolve("Tư vấn", List.of()))
                .thenThrow(new ClientException(400, "INVALID_ARGUMENT", "API key not valid"));

        ChatbotService service = new ChatbotService(builder, catalog);
        var response = service.contextualChat(new ContextualChatRequest("Tư vấn", "conv-1", List.of()));

        assertThat(response.products()).isEmpty();
        assertThat(response.text()).contains("tạm thời không khả dụng");
        assertThat(service.chat("Tư vấn", "legacy-1")).contains("tạm thời không khả dụng");
        verifyNoInteractions(client);

        doThrow(new DataAccessResourceFailureException("db down")).when(catalog).resolve("Tư vấn", List.of());
        assertThatThrownBy(() -> service.contextualChat(new ContextualChatRequest("Tư vấn", "conv-1", List.of())))
                .isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    @DisplayName("Contextual chat chỉ trả về thẻ sản phẩm đã xác thực và gọi DeepSeek với ngữ cảnh đó")
    void contextualChatUsesVerifiedCatalogCardsStatelessly() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient client = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec prompt = mock(ChatClient.ChatClientRequestSpec.class, RETURNS_SELF);
        ChatClient.CallResponseSpec call = mock(ChatClient.CallResponseSpec.class);
        ChatbotCatalogService catalog = mock(ChatbotCatalogService.class);
        when(builder.build()).thenReturn(client);
        when(client.prompt()).thenReturn(prompt);
        when(prompt.call()).thenReturn(call);
        when(call.content()).thenReturn("Diễn giải từ DeepSeek");

        ProductCard card = new ProductCard(1L, 101L, "ThinkPad T14", BigDecimal.valueOf(22_000_000), "/uploads/1.jpg");
        when(catalog.resolve("So sánh giúp mình", List.of(101L)))
                .thenReturn(new ChatbotContext("Dữ liệu hiện tại", List.of(card)));

        var result = new ChatbotService(builder, catalog)
                .contextualChat(new ContextualChatRequest(" So sánh giúp mình ", "conv-2", List.of(101L)));

        assertThat(result.products()).containsExactly(card);
        assertThat(result.text()).isEqualTo("Diễn giải từ DeepSeek");
        verify(prompt).system(contains("Dữ liệu hiện tại"));
        verify(prompt).user("So sánh giúp mình");
        verify(prompt).call();
        verifyNoMoreInteractions(prompt);
    }

    @Test
    @DisplayName("Khi DeepSeek gặp lỗi vẫn giữ nguyên thẻ sản phẩm đã xác thực từ catalog")
    void modelFailurePreservesVerifiedCardsAndRejectsOversizedQuery() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient client = mock(ChatClient.class);
        ChatbotCatalogService catalog = mock(ChatbotCatalogService.class);
        when(builder.build()).thenReturn(client);
        when(client.prompt()).thenThrow(new NonTransientAiException("quota exceeded"));

        ProductCard card = new ProductCard(2L, 201L, "ASUS ROG", BigDecimal.valueOf(29_000_000), null);
        when(catalog.resolve(eq("Tư vấn"), any())).thenReturn(new ChatbotContext("Catalog data", List.of(card)));

        ChatbotService service = new ChatbotService(builder, catalog);
        var result = service.contextualChat(new ContextualChatRequest("Tư vấn", "conv-3", null));

        assertThat(result.products()).containsExactly(card);
        assertThat(result.text()).contains("tạm thời không khả dụng");
        assertThatThrownBy(() -> service.chat("a".repeat(2001), "conv-3"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("Tool-calling mode truyền currentUserId qua ToolContext cho khách đã đăng nhập và thu thập product cards từ tool")
    @SuppressWarnings("unchecked")
    void toolCallingContextualChatAttachesToolsUserContextAndCollectedCards() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient client = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec prompt = mock(ChatClient.ChatClientRequestSpec.class, RETURNS_SELF);
        ChatClient.CallResponseSpec call = mock(ChatClient.CallResponseSpec.class);
        ChatbotCatalogService catalog = mock(ChatbotCatalogService.class);
        ChatbotTools chatbotTools = mock(ChatbotTools.class);

        when(builder.build()).thenReturn(client);
        when(client.prompt()).thenReturn(prompt);

        ProductCard toolCard = new ProductCard(5L, 501L, "Lenovo Legion 5", BigDecimal.valueOf(31_000_000), "/uploads/5.jpg");
        AtomicReference<Map<String, Object>> capturedContext = new AtomicReference<>();
        when(prompt.toolContext(anyMap())).thenAnswer(inv -> {
            capturedContext.set(inv.getArgument(0));
            return inv.getMock();
        });
        when(prompt.call()).thenAnswer(inv -> {
            Map<String, Object> ctx = capturedContext.get();
            Map<Long, ProductCard> collected = (Map<Long, ProductCard>) ctx.get(ChatbotTools.COLLECTED_CARDS_CONTEXT_KEY);
            collected.put(501L, toolCard);
            return call;
        });
        when(call.content()).thenReturn("Đơn hàng ORD-100 của bạn đang giao và đây là Lenovo Legion 5.");

        ChatbotService service = new ChatbotService(builder, catalog, chatbotTools);
        var response = service.contextualChat(new ContextualChatRequest("Kiểm tra đơn và tư vấn Legion", "conv-42", List.of()), 42L);

        verify(prompt).tools(chatbotTools);
        verify(prompt).toolContext(anyMap());
        verify(prompt).advisors(any(Advisor.class));
        assertThat(capturedContext.get()).containsEntry(ChatbotTools.USER_ID_CONTEXT_KEY, 42L);
        assertThat(response.text()).contains("ORD-100");
        assertThat(response.products()).containsExactly(toolCard);
        verifyNoInteractions(catalog);
    }

    @Test
    @DisplayName("Tool-calling mode với khách ẩn danh không gắn userId vào ToolContext và vẫn giữ thẻ selected khi model lỗi")
    @SuppressWarnings("unchecked")
    void toolCallingAnonymousAndModelFallbackPreserveVerifiedCards() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        ChatClient client = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec prompt = mock(ChatClient.ChatClientRequestSpec.class, RETURNS_SELF);
        ChatClient.CallResponseSpec call = mock(ChatClient.CallResponseSpec.class);
        ChatbotCatalogService catalog = mock(ChatbotCatalogService.class);
        ChatbotTools chatbotTools = mock(ChatbotTools.class);

        when(builder.build()).thenReturn(client);
        when(client.prompt()).thenReturn(prompt);
        when(prompt.call()).thenReturn(call);
        when(call.content()).thenReturn("Vui lòng đăng nhập để xem đơn hàng.");

        ChatbotService service = new ChatbotService(builder, catalog, chatbotTools);
        var anonResp = service.contextualChat(new ContextualChatRequest("Xem đơn hàng", "conv-anon", List.of()), null);

        ArgumentCaptor<Map<String, Object>> ctxCaptor = ArgumentCaptor.forClass(Map.class);
        verify(prompt).toolContext(ctxCaptor.capture());
        assertThat(ctxCaptor.getValue()).doesNotContainKey(ChatbotTools.USER_ID_CONTEXT_KEY);
        assertThat(anonResp.products()).isEmpty();
        assertThat(anonResp.text()).contains("đăng nhập");

        ProductCard selected = new ProductCard(1L, 101L, "ThinkPad T14", BigDecimal.valueOf(22_000_000), null);
        when(catalog.resolve("So sánh", List.of(101L)))
                .thenReturn(new ChatbotContext("Dữ liệu ThinkPad T14", List.of(selected)));
        when(prompt.call()).thenThrow(new NonTransientAiException("DeepSeek timeout"));

        var fallbackResp = service.contextualChat(new ContextualChatRequest("So sánh", "conv-sel", List.of(101L)), 42L);
        assertThat(fallbackResp.products()).containsExactly(selected);
        assertThat(fallbackResp.text()).contains("tạm thời không khả dụng");
    }
}
