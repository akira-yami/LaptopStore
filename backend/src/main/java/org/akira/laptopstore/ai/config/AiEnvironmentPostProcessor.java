package org.akira.laptopstore.ai.config;

import org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiEmbeddingConnectionAutoConfiguration;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public class AiEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> disabledProviders = new HashMap<>();
        if ("deepseek".equals(environment.getProperty("spring.ai.model.chat"))
                && (!environment.getProperty("app.ai.enabled", Boolean.class, true)
                || !hasCredential(environment, "app.ai.api-key"))) {
            disabledProviders.put("spring.ai.model.chat", "none");
            disabledProviders.put("spring.ai.chat.client.enabled", false);
        }

        boolean geminiConfigured = hasCredential(environment, "spring.ai.google.genai.embedding.api-key")
                || (hasCredential(environment, "spring.ai.google.genai.embedding.project-id")
                && hasCredential(environment, "spring.ai.google.genai.embedding.location"));
        String embeddingProvider = environment.getProperty("spring.ai.model.embedding.text");
        if (!geminiConfigured) {
            // Spring AI creates the Gemini connection independently of the embedding model selection.
            String excludeProperty = "spring.autoconfigure.exclude";
            var exclusions = new LinkedHashSet<>(Binder.get(environment)
                    .bind(excludeProperty, Bindable.listOf(String.class))
                    .orElse(List.of()));
            exclusions.add(GoogleGenAiEmbeddingConnectionAutoConfiguration.class.getName());
            disabledProviders.put(excludeProperty, String.join(",", exclusions));
        }
        if ("google-genai".equals(embeddingProvider) && !geminiConfigured) {
            disabledProviders.put("spring.ai.model.embedding.text", "none");
            embeddingProvider = "none";
        }
        if ("none".equals(embeddingProvider)) {
            disabledProviders.put("spring.ai.vectorstore.type", "none");
        }

        if (!disabledProviders.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource("laptopStoreAiFallback", disabledProviders));
        }
    }

    private boolean hasCredential(ConfigurableEnvironment environment, String property) {
        String value = environment.getProperty(property);
        return StringUtils.hasText(value) && !"mock-key".equalsIgnoreCase(value);
    }
}
