package com.example.fauna.support;

import com.example.fauna.user.service.contract.IEmailService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import java.util.List;
import java.util.Map;

import static com.example.fauna.app.constant.AppConstants.DEFAULT_MAINTENANCE_MESSAGE;
import static com.example.fauna.app.constant.AppConstants.MAINTENANCE_CONFIG_KEY;

/**
 * Base for every {@code @SpringBootTest}-style integration test.
 *
 * <p>Replaces the previous per-class {@code @DirtiesContext(AFTER_EACH_TEST_METHOD)} (which
 * rebuilt the Spring context on every test and would be unbearably slow on real PostgreSQL)
 * with a single shared context plus a fast {@code TRUNCATE ... CASCADE} between tests.
 *
 * <p>Also centralizes the token-acquisition helpers that were copy-pasted across four test
 * classes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestContainersConfiguration.class)
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    protected static final String DEFAULT_PASSWORD = "Password123#";

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;
    @Autowired protected JdbcTemplate jdbcTemplate;
    @Autowired protected RedisTemplate<String, String> redisTemplate;

    /** Prevents integration tests from making real requests to the email provider. */
    @MockitoBean protected IEmailService emailService;

    @BeforeEach
    void resetDatabaseAndRedis() throws Exception {
        truncateAllApplicationTables();
        seedDefaultAppConfig();
        flushTestRedis();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void seedDefaultAppConfig() throws Exception {
        String value = objectMapper.writeValueAsString(Map.of(
                "enabled", false,
                "message", DEFAULT_MAINTENANCE_MESSAGE));
        jdbcTemplate.update(
                "INSERT INTO app_config (config_key, config_value, updated_at) VALUES (?, ?::jsonb, NOW())",
                MAINTENANCE_CONFIG_KEY,
                value);
    }

    private void truncateAllApplicationTables() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables " +
                        "WHERE table_schema = 'public' " +
                        "AND table_type = 'BASE TABLE' " +
                        "AND table_name <> 'flyway_schema_history'",
                String.class);
        if (tables.isEmpty()) {
            return;
        }
        String joined = String.join(", ", tables);
        jdbcTemplate.execute("TRUNCATE TABLE " + joined + " RESTART IDENTITY CASCADE");
    }

    private void flushTestRedis() {
        redisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
    }

    protected String obtainAccessToken(String email, String password) throws Exception {
        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "email", email,
                "password", password
        ));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders
                        .post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();

        JsonNode jsonNode = objectMapper.readTree(result.getResponse().getContentAsString());
        return "Bearer " + jsonNode.get("tokenDTO").get("accessToken").asText();
    }

    protected String obtainAdminToken(String username, String password) throws Exception {
        String loginPayload = objectMapper.writeValueAsString(Map.of(
                "username", username,
                "password", password
        ));

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders
                        .post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andReturn();

        JsonNode jsonNode = objectMapper.readTree(result.getResponse().getContentAsString());
        return "Bearer " + jsonNode.get("tokenDTO").get("accessToken").asText();
    }
}
