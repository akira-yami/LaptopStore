package org.akira.laptopstore.ai.tool;

import org.akira.laptopstore.catalog.dto.response.CatalogOverview;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class LaduxToolSessionTest {
    @Test
    void guestCannotCallAccountToolsAndOnlyEightCallbacksMayReadData() {
        ChatbotTools tools = mock(ChatbotTools.class);
        when(tools.getCatalogOverview()).thenReturn(new CatalogOverview(50, 48, 135, 200));
        var turn = new LaduxToolSession();
        var guest = turn.callbacks(tools, null, Map.of());

        assertThat(guest).extracting(callback -> callback.getToolDefinition().name())
                .contains("getCatalogOverview", "getAvailablePromotions")
                .doesNotContain("getMyOrders", "getMyOrderDetail", "indexProduct");
        var overview = guest.stream().filter(callback -> callback.getToolDefinition().name().equals("getCatalogOverview"))
                .findFirst().orElseThrow();
        for (int i = 0; i < 8; i++) {
            assertThat(overview.call("{}")).contains("activeProducts");
        }
        assertThat(overview.call("{}")).contains("UNAVAILABLE");
        assertThat(turn.readAny("getCatalogOverview")).isTrue();
        verify(tools, times(8)).getCatalogOverview();
    }
}
