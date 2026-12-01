package org.akira.laptopstore.ai.tool;

import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/** Tool permissions, limits and successful reads for one chatbot turn. */
public final class LaduxToolSession {

    private static final Set<String> PUBLIC_TOOLS = Set.of("getCatalogOverview", "listBrands", "listCategories",
            "searchProducts", "semanticSearchProducts", "getProductDetail", "getAvailablePromotions");
    private static final Set<String> ACCOUNT_TOOLS = Set.of("getMyOrders", "getMyOrderDetail");
    private static final int MAX_ROUNDS = 4;
    private static final int MAX_CALLS = 8;
    private static final int MAX_ARGUMENT_LENGTH = 4096;
    private static final Pattern ORDER_CODE_FIELD = Pattern.compile("\"orderCode\"\\s*:\\s*\"([A-Za-z0-9-]{3,60})\"");

    private final Set<String> completed = ConcurrentHashMap.newKeySet();
    private final Set<String> orderCodes = ConcurrentHashMap.newKeySet();
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicInteger rounds = new AtomicInteger();

    public List<ToolCallback> callbacks(ChatbotTools tools, Long principal, Map<String, Object> context) {
        ToolContext serverContext = new ToolContext(Map.copyOf(context));
        return Arrays.stream(ToolCallbacks.from(tools))
                .filter(callback -> permitted(callback.getToolDefinition().name(), principal))
                .map(callback -> bounded(callback, serverContext))
                .toList();
    }

    public ToolCallingAdvisor advisor() {
        return ToolCallingAdvisor.builder().toolExecutionEligibilityChecker(response ->
                response != null && response.hasToolCalls() && rounds.incrementAndGet() <= MAX_ROUNDS).build();
    }

    public boolean readAny(String... names) {
        return Arrays.stream(names).anyMatch(completed::contains);
    }

    public boolean verifiedOrderCode(String code) {
        return orderCodes.contains(code.toUpperCase(Locale.ROOT));
    }

    private boolean permitted(String name, Long principal) {
        return PUBLIC_TOOLS.contains(name) || (principal != null && principal > 0 && ACCOUNT_TOOLS.contains(name));
    }

    private ToolCallback bounded(ToolCallback delegate, ToolContext serverContext) {
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return delegate.getToolDefinition();
            }

            @Override
            public ToolMetadata getToolMetadata() {
                return delegate.getToolMetadata();
            }

            @Override
            public String call(String arguments) {
                if (calls.incrementAndGet() > MAX_CALLS || arguments == null || arguments.length() > MAX_ARGUMENT_LENGTH) {
                    return "{\"status\":\"UNAVAILABLE\",\"message\":\"Đã đạt giới hạn tra cứu của lượt này.\"}";
                }
                String result = delegate.call(arguments, serverContext);
                String name = getToolDefinition().name();
                completed.add(name);
                if (result != null && ACCOUNT_TOOLS.contains(name)) {
                    ORDER_CODE_FIELD.matcher(result).results()
                            .map(match -> match.group(1).toUpperCase(Locale.ROOT)).forEach(orderCodes::add);
                }
                return result;
            }

            @Override
            public String call(String arguments, ToolContext ignored) {
                return call(arguments);
            }
        };
    }
}
