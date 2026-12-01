package org.akira.laptopstore.catalog.service;

import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse;

public interface DiscoveryService {
    DiscoverySuggestionResponse suggest(String q);
}
