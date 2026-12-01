package org.akira.laptopstore.payment.integration;

import org.akira.laptopstore.payment.config.VnPayProperties;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VnPayGatewayTest {

    @Test
    void createPaymentUrl_usesReturnUrlOverrideAndProducesValidSignature() {
        VnPayProperties properties = new VnPayProperties();
        properties.setPayUrl("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html");
        properties.setTmnCode("TESTTMN01");
        properties.setHashSecret("TESTSECRETKEY0123456789ABCDEF");
        properties.setReturnUrl("https://web-production-9909b59f.up.railway.app/payment/vnpay-return");

        VnPayGateway gateway = new VnPayGateway(properties);
        String url = gateway.createPaymentUrl(
                new BigDecimal("15000000"),
                "ref-123456",
                "127.0.0.1",
                Instant.now().plusSeconds(900),
                "http://localhost:5173/payment/vnpay-return"
        );

        Map<String, String> params = parseQueryParams(url);
        assertEquals("http://localhost:5173/payment/vnpay-return", params.get("vnp_ReturnUrl"));
        assertFalse(url.contains("web-production-9909b59f.up.railway.app"));
        assertTrue(gateway.verifySignature(params));
    }

    private Map<String, String> parseQueryParams(String url) {
        String rawQuery = URI.create(url).getRawQuery();
        Map<String, String> params = new LinkedHashMap<>();
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.US_ASCII);
            String value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.US_ASCII);
            params.put(key, value);
        }
        return params;
    }
}
