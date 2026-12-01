package org.akira.laptopstore.ai.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.akira.laptopstore.ai.dto.ContextualChatRequest;
import org.akira.laptopstore.ai.dto.ContextualChatResponse;
import org.akira.laptopstore.ai.dto.EmbeddingStatusResponse;
import org.akira.laptopstore.ai.dto.SmartFitRequest;
import org.akira.laptopstore.ai.dto.SmartFitResponse;
import org.akira.laptopstore.ai.service.ChatbotService;
import org.akira.laptopstore.ai.service.ProductEmbeddingService;
import org.akira.laptopstore.ai.service.SmartFitService;
import org.akira.laptopstore.security.CustomAccessDeniedHandler;
import org.akira.laptopstore.security.JwtAuthenticationEntryPoint;
import org.akira.laptopstore.security.SecurityConfig;
import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetails;
import org.akira.laptopstore.security.principal.CustomUserDetailsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ChatbotController.class, SmartFitController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class})
class ChatbotAndSmartFitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private ChatbotService chatbotService;

    @MockitoBean
    private ProductEmbeddingService productEmbeddingService;

    @MockitoBean
    private SmartFitService smartFitService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @Test
    @DisplayName("POST /api/v1/chatbot/contextual-chat công khai và trả về câu trả lời kèm thẻ sản phẩm")
    void contextualChat_publicEndpoint_returnsOk() throws Exception {
        when(chatbotService.contextualChat(any(ContextualChatRequest.class), isNull(), anyString()))
                .thenReturn(new ContextualChatResponse(
                        "ThinkPad T14 phù hợp lập trình.",
                        List.of(new ContextualChatResponse.ProductCard(1L, 10L, "ThinkPad T14", BigDecimal.valueOf(22_000_000), null))
                ));

        mockMvc.perform(post("/api/v1/chatbot/contextual-chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ContextualChatRequest("Tư vấn lập trình", "c1", List.of(10L)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("ThinkPad T14 phù hợp lập trình."))
                .andExpect(jsonPath("$.products[0].variantId").value(10));
    }

    @Test
    @DisplayName("POST /api/v1/chatbot/index-all yêu cầu quyền ADMIN (401/403 nếu không có quyền)")
    void indexAll_requiresAdminRole() throws Exception {
        mockMvc.perform(post("/api/v1/chatbot/index-all"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/v1/admin/chatbot/index-all trả 403 Forbidden cho USER thường")
    void indexAll_forbidsRegularUser() throws Exception {
        mockMvc.perform(post("/api/v1/admin/chatbot/index-all").with(user("customer").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /api/v1/admin/chatbot/index-all trả 200 OK cho ADMIN")
    void indexAll_allowsAdmin() throws Exception {
        when(productEmbeddingService.indexAllProducts()).thenReturn(12);

        mockMvc.perform(post("/api/v1/admin/chatbot/index-all").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(12));
    }

    @Test
    @DisplayName("POST /api/v1/smartfit/recommend công khai trả về 200 OK với danh sách gợi ý")
    void smartFitRecommend_publicEndpoint_returnsOk() throws Exception {
        SmartFitRequest request = new SmartFitRequest(
                BigDecimal.valueOf(25_000_000),
                SmartFitRequest.Purpose.PROGRAMMING,
                SmartFitRequest.Priority.VALUE,
                16, 512, 3
        );
        when(smartFitService.recommend(any(SmartFitRequest.class)))
                .thenReturn(new SmartFitResponse(List.of(), new SmartFitResponse.Weights(35, 40, 15, 10), "disclaimer"));

        mockMvc.perform(post("/api/v1/smartfit/recommend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weights.budget").value(40));
    }

    @Test
    @DisplayName("POST /api/v1/chatbot/contextual-chat và /chat truyền userId khi khách hàng đã đăng nhập")
    void chatbotEndpointsForwardAuthenticatedUserId() throws Exception {
        CustomUserDetails principal = new CustomUserDetails(
                42L, "customer", "customer@laptopstore.vn", "pw", 0, "ACTIVE",
                List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        when(chatbotService.contextualChat(any(ContextualChatRequest.class), eq(42L)))
                .thenReturn(new ContextualChatResponse("Đơn hàng của bạn đang giao.", List.of()));
        when(chatbotService.chat("Đơn hàng của tôi", "c2", 42L))
                .thenReturn("Đơn hàng của bạn đang giao.");

        mockMvc.perform(post("/api/v1/chatbot/contextual-chat")
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ContextualChatRequest("Đơn hàng của tôi", "c2", List.of()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Đơn hàng của bạn đang giao."));

        mockMvc.perform(post("/api/v1/chatbot/chat")
                        .with(user(principal))
                        .param("query", "Đơn hàng của tôi")
                        .param("conversationId", "c2"))
                .andExpect(status().isOk());

        verify(chatbotService).contextualChat(any(ContextualChatRequest.class), eq(42L));
        verify(chatbotService).chat("Đơn hàng của tôi", "c2", 42L);
    }

    @Test
    @DisplayName("GET /embedding-status và DELETE /index-product/{id} yêu cầu quyền ADMIN")
    void embeddingStatusAndDeleteRequireAdmin() throws Exception {
        mockMvc.perform(get("/api/v1/chatbot/embedding-status"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/chatbot/embedding-status").with(user("customer").roles("CUSTOMER")))
                .andExpect(status().isForbidden());

        when(productEmbeddingService.getEmbeddingStatus())
                .thenReturn(new EmbeddingStatusResponse(true, 12L, 12L));
        mockMvc.perform(get("/api/v1/chatbot/embedding-status").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vectorStoreReady").value(true))
                .andExpect(jsonPath("$.activeProductCount").value(12))
                .andExpect(jsonPath("$.indexedDocumentCount").value(12));

        mockMvc.perform(delete("/api/v1/chatbot/index-product/5").with(user("customer").roles("CUSTOMER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/chatbot/index-product/5").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        verify(productEmbeddingService).deleteProductEmbedding(5L);
    }
}
