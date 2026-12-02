package org.akira.laptopstore.integration;

import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base class cho integration test chạy trên PostgreSQL thật (Testcontainers).
 *
 * - Một container dùng chung cho cả JVM, khởi động lười (lần đầu context cần datasource).
 *   Container được Ryuk dọn khi JVM thoát.
 * - Image pgvector vì migration V15 bật extension vector.
 * - Tự bỏ qua (skip) khi máy không có Docker, để {@code mvn test} không vỡ.
 * - Không dùng @Transactional ở cấp class: các test IPN/race cần commit thật.
 */
@SpringBootTest(properties = {
        "app.ai.enabled=false",
        "APP_SEED_DEMO_DATA=false"
})
@AutoConfigureMockMvc
@Import(NoOpMailTestConfig.class)
@ExtendWith(DockerAvailableCondition.class)
public abstract class AbstractPostgresIT {

    public static final String VNPAY_TMN_CODE = "TESTTMN";
    public static final String VNPAY_HASH_SECRET = "TEST_HASH_SECRET_FOR_INTEGRATION";

    private static final class Holder {
        static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
                DockerImageName.parse("pgvector/pgvector:pg17")
                        .asCompatibleSubstituteFor("postgres"));

        static {
            POSTGRES.start();
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> Holder.POSTGRES.getJdbcUrl());
        registry.add("spring.datasource.username", () -> Holder.POSTGRES.getUsername());
        registry.add("spring.datasource.password", () -> Holder.POSTGRES.getPassword());
        registry.add("vnpay.tmn-code", () -> VNPAY_TMN_CODE);
        registry.add("vnpay.hash-secret", () -> VNPAY_HASH_SECRET);
    }
}
