package org.akira.laptopstore.mail.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.akira.laptopstore.mail.dto.EmailRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@ConditionalOnProperty(name = "app.mail.provider", havingValue = "brevo")
public class BrevoMailClient {
    private static final URI SEND_EMAIL_URI = URI.create("https://api.brevo.com/v3/smtp/email");

    private final RestClient http;
    private final String apiKey;
    private final Map<String, String> sender;

    @Autowired
    public BrevoMailClient(
            @Value("${app.mail.brevo.api-key}") String apiKey,
            @Value("${app.mail.brevo.sender-email}") String senderEmail) {
        this(createHttpClient(), apiKey, senderEmail);
    }

    BrevoMailClient(RestClient http, String apiKey, String senderEmail) {
        if (!StringUtils.hasText(apiKey) || !StringUtils.hasText(senderEmail)) {
            throw new IllegalArgumentException("Brevo requires BREVO_API_KEY and BREVO_SENDER_EMAIL");
        }
        this.http = http;
        this.apiKey = apiKey.trim();
        this.sender = Map.of("email", senderEmail.trim(), "name", "LaptopStore");
    }

    boolean send(String recipient, EmailRequest request) {
        String contentField = request.isHtml() ? "htmlContent" : "textContent";
        try {
            ResponseEntity<SendResponse> response = http.post()
                    .uri(SEND_EMAIL_URI)
                    .header("api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "sender", sender,
                            "to", List.of(Map.of("email", recipient)),
                            "subject", request.getSubject(),
                            contentField, request.getContent()))
                    .retrieve()
                    .toEntity(SendResponse.class);

            SendResponse body = response.getBody();
            if (response.getStatusCode() == HttpStatus.CREATED && body != null && StringUtils.hasText(body.messageId())) {
                log.info("[EMAIL] Brevo accepted email, messageId={}", body.messageId());
                return true;
            }
            log.warn("[EMAIL] Unexpected Brevo send response, HTTP {}", response.getStatusCode().value());
        } catch (RestClientResponseException ex) {
            log.warn("[EMAIL] Brevo rejected email, HTTP {}", ex.getStatusCode().value());
        } catch (RestClientException ex) {
            log.warn("[EMAIL] Brevo request failed ({})", ex.getClass().getSimpleName());
        }
        return false;
    }

    private static RestClient createHttpClient() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(factory).build();
    }

    private record SendResponse(String messageId) {}
}
