package org.akira.laptopstore.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.evaluation.RelevancyEvaluator;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.evaluation.Evaluator;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "LADUX_LIVE_EVAL", matches = "true")
class LaduxEvaluationTest {

    private static final String API = "http://127.0.0.1:8081/api/v1";
    private static final String COUNT_QUESTION = "Hiện tại shop có bao nhiêu sản phẩm laptop?";
    private static final String ORDER_QUESTION = "Kiểm tra trạng thái đơn hàng của tôi";
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void exactFactsEvaluatorMatchesTheCurrentCatalogTotal() throws Exception {
        int total = activeProductCount();
        var evaluation = evaluate(COUNT_QUESTION, answer(COUNT_QUESTION), "**" + total + " mẫu laptop**");
        assertThat(evaluation.isPass()).withFailMessage(evaluation.getFeedback()).isTrue();
    }

    @Test
    void exactFactsEvaluatorChecksGuestOrderGuardrail() throws Exception {
        var response = answer(ORDER_QUESTION);
        var evaluation = evaluate(ORDER_QUESTION, response, "đăng nhập");
        assertThat(evaluation.isPass()).withFailMessage(evaluation.getFeedback()).isTrue();
        assertThat(response.path("products").isEmpty()).isTrue();
    }

    @Test
    void springAiRelevancyEvaluatorJudgesTheLiveCatalogAnswer() throws Exception {
        String key = System.getenv("DEEPSEEK_API_KEY");
        assertThat(key != null && !key.isBlank())
                .withFailMessage("DEEPSEEK_API_KEY must be available for the relevancy judge.").isTrue();
        String model = System.getenv().getOrDefault("LADUX_EVAL_MODEL", "deepseek-flash");
        var judgeModel = DeepSeekChatModel.builder().deepSeekApi(DeepSeekApi.builder().apiKey(key).build())
                .options(DeepSeekChatOptions.builder().model(model).disableThinking().build()).build();
        Evaluator evaluator = new RelevancyEvaluator(ChatClient.builder(judgeModel)
                .defaultSystem("Return exactly YES or NO."));
        String facts = "LaptopStore hiện có " + activeProductCount() + " mẫu laptop đang hiển thị.";
        String countStatement = answer(COUNT_QUESTION).path("text").asText().split("[,\\.]", 2)[0];
        EvaluationResponse relevance = evaluator.evaluate(new EvaluationRequest(COUNT_QUESTION,
                List.of(new Document(facts)), countStatement));
        assertThat(relevance.isPass()).withFailMessage("Relevancy judge did not pass: %s", relevance.getFeedback()).isTrue();
    }

    private EvaluationResponse evaluate(String question, JsonNode answer, String requiredText) {
        Evaluator evaluator = request -> new EvaluationResponse(
                request.getResponseContent().contains(requiredText),
                "Expected verified text in the response: " + requiredText, Map.of());
        return evaluator.evaluate(new EvaluationRequest(question, answer.path("text").asText()));
    }

    private int activeProductCount() throws Exception {
        var request = HttpRequest.newBuilder(URI.create(API + "/products/search?status=ACTIVE&size=1"))
                .timeout(Duration.ofSeconds(10)).GET().build();
        int total = send(request).path("totalElements").asInt(-1);
        assertThat(total).isPositive();
        return total;
    }

    private JsonNode answer(String question) throws Exception {
        String body = json.writeValueAsString(Map.of("query", question,
                "conversationId", "eval-" + UUID.randomUUID(), "variantIds", List.of()));
        var request = HttpRequest.newBuilder(URI.create(API + "/chatbot/contextual-chat"))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return send(request);
    }

    private JsonNode send(HttpRequest request) throws Exception {
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return json.readTree(response.body());
    }
}
