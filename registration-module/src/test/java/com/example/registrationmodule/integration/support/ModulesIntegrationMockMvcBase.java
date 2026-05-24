package com.example.registrationmodule.integration.support;

import com.example.registrationmodule.model.entity.user_management.User;
import com.example.registrationmodule.repository.friends_and_chats.FollowRepository;
import com.example.registrationmodule.repository.friends_and_chats.FriendshipRepository;
import com.example.registrationmodule.repository.user_management.UserRepository;
import com.example.registrationmodule.support.TestContainersConfiguration;
import io.restassured.module.mockmvc.RestAssuredMockMvc;
import io.restassured.module.mockmvc.response.MockMvcResponse;
import io.restassured.module.mockmvc.specification.MockMvcRequestSpecification;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;

import static io.restassured.module.mockmvc.RestAssuredMockMvc.given;

/**
 * Replaces petzania {@code BaseSystemTest}: same helpers against the monolith via {@link RestAssuredMockMvc}.
 */
@SpringBootTest
@ExtendWith(SpringExtension.class)
@AutoConfigureMockMvc
@Import(TestContainersConfiguration.class)
public abstract class ModulesIntegrationMockMvcBase {

    protected static final String PASSWORD = "Password123!";

    @Autowired
    protected WebApplicationContext webApplicationContext;
    @Autowired
    protected UserRepository userRepository;
    @Autowired
    protected FollowRepository followRepository;
    @Autowired
    protected FriendshipRepository friendshipRepository;
    @Autowired
    protected RedisTemplate<String, String> redisTemplate;

    @BeforeEach
    void setupRestAssuredMockMvc() {
        RestAssuredMockMvc.webAppContextSetup(webApplicationContext);
    }

    @AfterEach
    void flushTestRedis() {
        redisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
    }

    protected MockMvcRequestSpecification getAuthenticatedSpec(String token) {
        return given()
                .header("Authorization", "Bearer " + token)
                .contentType("application/json");
    }

    protected String getOtpFromDatabase(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new RuntimeException("OTP not found for email: " + email))
                .getVerificationCode();
    }

    protected MockMvcResponse registerAndLoginUser(String username, String email) throws Exception {
        given()
                .contentType("application/json")
                .body(TestDataBuilder.UserBuilder.createRegisterUserJson(username, email, PASSWORD))
                .when()
                .post("/api/user/auth/signup")
                .then()
                .statusCode(201);

        Thread.sleep(2000);

        String otp = getOtpFromDatabase(email);

        given()
                .contentType("application/json")
                .body(TestDataBuilder.UserBuilder.createOtpValidationJson(email, otp))
                .when()
                .put("/api/user/auth/verify")
                .then()
                .statusCode(200);

        return given()
                .contentType("application/json")
                .body(TestDataBuilder.UserBuilder.createLoginJson(email, PASSWORD))
                .when()
                .post("/api/user/auth/login")
                .then()
                .statusCode(200)
                .extract()
                .response();
    }

    /** Same DB as the monolith — replaces JDBC against a separate {@code adoption_breeding} schema. */
    protected List<UUID> persistedFollowees(UUID followerId) {
        return followRepository.findFollowed_UserIdByFollower_UserId(followerId);
    }

    protected boolean friendshipExists(UUID a, UUID b) {
        User ua = userRepository.findById(a).orElseThrow();
        User ub = userRepository.findById(b).orElseThrow();
        return friendshipRepository.existsByUser1AndUser2(ua, ub)
                || friendshipRepository.existsByUser1AndUser2(ub, ua);
    }
}
