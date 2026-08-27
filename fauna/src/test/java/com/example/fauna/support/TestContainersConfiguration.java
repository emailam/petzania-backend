package com.example.fauna.support;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.GeneratePresignedUrlRequest;
import com.redis.testcontainers.RedisContainer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.containers.PostgreSQLContainer;

import java.net.URI;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Shared PostgreSQL and Redis containers for every {@code @SpringBootTest}.
 *
 * <p>Both containers are static and reused across the JVM so tests stay fast. Spring Boot
 * auto-wires connection details via {@code @ServiceConnection} — no hardcoded host/port in
 * test {@code application.yml}.
 *
 * <p>AmazonS3 is a primary mock so CloudService never hits AWS in integration tests.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestContainersConfiguration {

    @Bean
    @Primary
    AmazonS3 testAmazonS3() {
        AmazonS3 amazonS3 = mock(AmazonS3.class);
        when(amazonS3.generatePresignedUrl(any(GeneratePresignedUrlRequest.class)))
                .thenAnswer(invocation -> {
                    GeneratePresignedUrlRequest request = invocation.getArgument(0);
                    return URI.create("https://signed.test/" + request.getKey() + "?signature=test").toURL();
                });
        return amazonS3;
    }

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgresContainer() {
        return SHARED_POSTGRES;
    }

    @Bean
    @ServiceConnection
    RedisContainer redisContainer() {
        return SHARED_REDIS;
    }

    @SuppressWarnings("resource")
    private static final PostgreSQLContainer<?> SHARED_POSTGRES = new PostgreSQLContainer<>("postgres:14-alpine")
            .withDatabaseName("fauna_test")
            .withUsername("test")
            .withPassword("test")
            .withReuse(true);

    @SuppressWarnings("resource")
    private static final RedisContainer SHARED_REDIS = new RedisContainer("redis:8-alpine")
            .withReuse(true);

    static {
        SHARED_POSTGRES.start();
        SHARED_REDIS.start();
    }
}
