package org.akira.laptopstore.ai.config;

import java.time.Duration;

import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;

/**
 * Applies a hard connect/read deadline to the {@code RestClient} that Spring AI
 * builds for DeepSeek chat calls, turning the previously unused
 * {@code app.ai.timeout-ms} into a real timeout.
 *
 * <p>
 * Spring AI consumes the context's {@code RestClient.Builder}, so this
 * customizer reaches its HTTP client. In this application the Spring
 * {@code RestClient} is used only by the AI model clients (VNPay uses its own
 * gateway, media uses the AWS SDK's own HTTP client), so the timeout is in
 * practice scoped to AI traffic and does not alter other business behaviour.
 */
@Configuration
public class AiHttpClientConfig {

    @Bean
    public RestClientCustomizer aiRestClientTimeoutCustomizer(AIProperties aiProperties) {
        Duration readTimeout = Duration.ofMillis(aiProperties.getTimeoutMs());
        Duration connectTimeout = readTimeout.compareTo(Duration.ofSeconds(10)) > 0
                ? Duration.ofSeconds(10)
                : readTimeout;
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withConnectTimeout(connectTimeout)
                .withReadTimeout(readTimeout);
        ClientHttpRequestFactory requestFactory = ClientHttpRequestFactoryBuilder.detect().build(settings);
        return restClientBuilder -> restClientBuilder.requestFactory(requestFactory);
    }
}
