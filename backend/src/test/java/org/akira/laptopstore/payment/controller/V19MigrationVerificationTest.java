package org.akira.laptopstore.payment.controller;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "cart.test.jdbc-url", matches = ".+")
class V19MigrationVerificationTest {

    @Test
    void v19MigratesLegacyCodCancellationRequestsIntoRefundRequestsAndSetsRefundHold() {
        String baseUrl = System.getProperty("cart.test.jdbc-url");
        String username = System.getProperty("cart.test.username", "postgres");
        String password = System.getProperty("cart.test.password", "postgres");
        String schema = "v19_verify_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        DriverManagerDataSource adminDs = new DriverManagerDataSource(baseUrl, username, password);
        JdbcTemplate adminJdbc = new JdbcTemplate(adminDs);
        adminJdbc.execute("CREATE SCHEMA " + schema);

        String separator = baseUrl.contains("?") ? "&" : "?";
        String schemaUrl = baseUrl + separator + "currentSchema=" + schema + ",public";
        DriverManagerDataSource schemaDs = new DriverManagerDataSource(schemaUrl, username, password);
        JdbcTemplate schemaJdbc = new JdbcTemplate(schemaDs);

        try {
            Flyway.configure()
                    .dataSource(schemaDs)
                    .locations("classpath:db/migration")
                    .schemas(schema)
                    .defaultSchema(schema)
                    .createSchemas(false)
                    .target("18")
                    .load()
                    .migrate();

            Long userId = schemaJdbc.queryForObject("""
                    INSERT INTO users (username, password_hash, full_name, status)
                    VALUES ('legacy-user', 'hash', 'Legacy User', 'ACTIVE')
                    RETURNING id
                    """, Long.class);

            Long orderId = schemaJdbc.queryForObject("""
                    INSERT INTO orders (user_id, order_code, status, subtotal, discount_amount, shipping_fee, total_amount,
                                        recipient_name, recipient_phone, shipping_address, payment_method, cancellation_request_reason)
                    VALUES (?, 'ORD-LEGACY-19', 'CONFIRMED', 15000000, 0, 0, 15000000,
                            'Legacy Buyer', '0900000000', '123 Le Loi', 'COD', 'Đổi mẫu máy khác')
                    RETURNING id
                    """, Long.class, userId);

            schemaJdbc.update("""
                    INSERT INTO payments (order_id, method, amount, status)
                    VALUES (?, 'COD', 15000000, 'PENDING')
                    """, orderId);

            Flyway.configure()
                    .dataSource(schemaDs)
                    .locations("classpath:db/migration")
                    .schemas(schema)
                    .defaultSchema(schema)
                    .createSchemas(false)
                    .target("19")
                    .load()
                    .migrate();

            var refundRow = schemaJdbc.queryForMap(
                    "SELECT order_id, amount, reason, status FROM refund_requests WHERE order_id = ?", orderId);
            assertEquals(orderId, ((Number) refundRow.get("order_id")).longValue());
            assertEquals(0, new BigDecimal("15000000").compareTo((BigDecimal) refundRow.get("amount")));
            assertEquals("Đổi mẫu máy khác", refundRow.get("reason"));
            assertEquals("PENDING", refundRow.get("status"));

            var orderRow = schemaJdbc.queryForMap(
                    "SELECT refund_hold, cancellation_request_reason FROM orders WHERE id = ?", orderId);
            assertEquals(Boolean.TRUE, orderRow.get("refund_hold"));
            assertNull(orderRow.get("cancellation_request_reason"));
        } finally {
            adminJdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
}
