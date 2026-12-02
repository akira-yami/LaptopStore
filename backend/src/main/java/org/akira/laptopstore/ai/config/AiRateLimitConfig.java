package org.akira.laptopstore.ai.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableConfigurationProperties({ AiRateLimitProperties.class, AiTokenQuotaProperties.class })
public class AiRateLimitConfig implements WebMvcConfigurer {

    private final AiRateLimitProperties properties;

    public AiRateLimitConfig(AiRateLimitProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AiRateLimitInterceptor(properties))
                .addPathPatterns("/api/v1/ai/**", "/api/v1/chatbot/chat", "/api/v1/chatbot/contextual-chat",
                        "/api/v1/smartfit/recommend")
                .excludePathPatterns(
                        "/api/v1/chatbot/index-product/**",
                        "/api/v1/chatbot/index-all",
                        "/api/v1/chatbot/embedding-status",
                        "/api/v1/admin/chatbot/**");
    }
}
