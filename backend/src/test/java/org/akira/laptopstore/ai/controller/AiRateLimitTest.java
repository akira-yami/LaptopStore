package org.akira.laptopstore.ai.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.akira.laptopstore.ai.config.AiRateLimitConfig;
import org.akira.laptopstore.ai.config.AiRateLimitInterceptor;
import org.akira.laptopstore.ai.dto.EmbeddingStatusResponse;
import org.akira.laptopstore.ai.service.ChatbotService;
import org.akira.laptopstore.ai.service.ProductEmbeddingService;
import org.akira.laptopstore.security.CustomAccessDeniedHandler;
import org.akira.laptopstore.security.JwtAuthenticationEntryPoint;
import org.akira.laptopstore.security.SecurityConfig;
import org.akira.laptopstore.security.filter.JwtAuthenticationFilter;
import org.akira.laptopstore.security.jwt.JwtTokenProvider;
import org.akira.laptopstore.security.principal.CustomUserDetailsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ChatbotController.class)
@Import({ SecurityConfig.class, JwtAuthenticationFilter.class,
                JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class,
                AiRateLimitConfig.class, AiRateLimitInterceptor.class })
@TestPropertySource(properties = "app.ai.rate-limit.guest-per-minute=2")
class AiRateLimitTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private ChatbotService chatbotService;

        @MockitoBean
        private ProductEmbeddingService productEmbeddingService;

        @MockitoBean
        private JwtTokenProvider jwtTokenProvider;

        @MockitoBean
        private CustomUserDetailsService userDetailsService;

        @Test
        @DisplayName("Khách vượt guest-per-minute nhận 429 với code RATE_LIMITED")
        void anonymousChat_exceedingGuestLimit_returns429() throws Exception {
                when(chatbotService.chat(anyString(), anyString(), isNull(), anyString()))
                                .thenReturn("ok");

                MockHttpSession session = new MockHttpSession();

                mockMvc.perform(post("/api/v1/chatbot/chat").session(session)
                                .param("query", "q").param("conversationId", "c1"))
                                .andExpect(status().isOk());
                mockMvc.perform(post("/api/v1/chatbot/chat").session(session)
                                .param("query", "q").param("conversationId", "c1"))
                                .andExpect(status().isOk());
                mockMvc.perform(post("/api/v1/chatbot/chat").session(session)
                                .param("query", "q").param("conversationId", "c1"))
                                .andExpect(status().isTooManyRequests())
                                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
        }

        @Test
        @DisplayName("Endpoint admin indexing không bị throttle dù vượt guest-per-minute")
        void adminIndexingEndpoints_neverThrottled() throws Exception {
                when(productEmbeddingService.indexAllProducts()).thenReturn(5);
                when(productEmbeddingService.getEmbeddingStatus())
                                .thenReturn(new EmbeddingStatusResponse(true, 5L, 5L));

                for (int i = 0; i < 5; i++) {
                        mockMvc.perform(post("/api/v1/admin/chatbot/index-all").with(user("admin").roles("ADMIN")))
                                        .andExpect(status().isOk());
                        mockMvc.perform(get("/api/v1/chatbot/embedding-status").with(user("admin").roles("ADMIN")))
                                        .andExpect(status().isOk());
                }
        }
}
