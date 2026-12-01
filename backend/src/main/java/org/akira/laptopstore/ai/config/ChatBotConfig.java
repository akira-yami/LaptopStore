package org.akira.laptopstore.ai.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
public class ChatBotConfig {

    @Bean(defaultCandidate = false)
    public ThreadPoolTaskScheduler laduxEmbeddingScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("ladux-embedding-");
        return scheduler;
    }

    @Bean
    @ConditionalOnBean({JdbcTemplate.class, EmbeddingModel.class})
    public VectorStore vectorStore(
            JdbcTemplate jdbcTemplate,
            EmbeddingModel embeddingModel,
            @Value("${spring.ai.vectorstore.pgvector.initialize-schema:false}") boolean initializeSchema
    ) {
        return PgVectorStore.builder(jdbcTemplate, embeddingModel)
                .dimensions(3072)
                .indexType(PgVectorStore.PgIndexType.NONE)
                .initializeSchema(initializeSchema)
                .build();
    }
}
