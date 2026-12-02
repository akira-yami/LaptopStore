package org.akira.laptopstore.order.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderDashboardAnalyticsResponse {
    private List<RevenuePointResponse> revenueSeries;
    private List<TopSellingProductResponse> topSellingProducts;
}
