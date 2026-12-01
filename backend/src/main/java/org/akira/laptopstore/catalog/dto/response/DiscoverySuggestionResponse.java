package org.akira.laptopstore.catalog.dto.response;

import java.io.Serializable;
import java.util.List;

public record DiscoverySuggestionResponse(
        Mode mode,
        List<String> suggestedQueries,
        List<SuggestionProductResponse> products
) implements Serializable {

    public enum Mode {
        BEST_SELLER,
        FEATURED,
        SEARCH
    }
}
