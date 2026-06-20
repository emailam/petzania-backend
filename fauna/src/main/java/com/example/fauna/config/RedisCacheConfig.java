package com.example.fauna.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.impl.LaissezFaireSubTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.time.Duration;

import static com.example.fauna.constant.Constants.APP_CONFIG_CACHE_NAME;
import static com.example.fauna.constant.Constants.APP_CONFIG_CACHE_TTL_SECONDS;
import static com.example.fauna.constant.Constants.PET_POSTS_CACHE_NAME;
import static com.example.fauna.constant.Constants.PET_POSTS_CACHE_TTL_SECONDS;
import static com.example.fauna.constant.Constants.PETS_CACHE_NAME;
import static com.example.fauna.constant.Constants.PETS_CACHE_TTL_SECONDS;
import static com.example.fauna.constant.Constants.REVOKED_TOKENS_CACHE_NAME;
import static com.example.fauna.constant.Constants.REVOKED_TOKENS_CACHE_TTL_DAYS;
import static com.example.fauna.constant.Constants.USER_CORE_CACHE_NAME;
import static com.example.fauna.constant.Constants.USER_CORE_CACHE_TTL_SECONDS;

@Configuration
@EnableCaching
public class RedisCacheConfig {
    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory redisConnectionFactory) {

        RedisCacheConfiguration refreshTokenConfig = cacheConfig(Duration.ofDays(REVOKED_TOKENS_CACHE_TTL_DAYS));
        RedisCacheConfiguration appConfigCacheConfig = cacheConfig(Duration.ofSeconds(APP_CONFIG_CACHE_TTL_SECONDS));
        RedisCacheConfiguration petPostsConfig = cacheConfig(Duration.ofSeconds(PET_POSTS_CACHE_TTL_SECONDS));
        RedisCacheConfiguration petsConfig = cacheConfig(Duration.ofSeconds(PETS_CACHE_TTL_SECONDS));
        RedisCacheConfiguration userCoreConfig = cacheConfig(Duration.ofSeconds(USER_CORE_CACHE_TTL_SECONDS));

        return RedisCacheManager.builder(redisConnectionFactory)
                .withCacheConfiguration(REVOKED_TOKENS_CACHE_NAME, refreshTokenConfig)
                .withCacheConfiguration(APP_CONFIG_CACHE_NAME, appConfigCacheConfig)
                .withCacheConfiguration(PET_POSTS_CACHE_NAME, petPostsConfig)
                .withCacheConfiguration(PETS_CACHE_NAME, petsConfig)
                .withCacheConfiguration(USER_CORE_CACHE_NAME, userCoreConfig)
                .build();
    }

    private static RedisCacheConfiguration cacheConfig(Duration ttl) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(redisSerializer()))
                .disableCachingNullValues()
                .disableKeyPrefix();
    }

    private static GenericJackson2JsonRedisSerializer redisSerializer() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.activateDefaultTyping(
                LaissezFaireSubTypeValidator.instance,
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY
        );
        return new GenericJackson2JsonRedisSerializer(mapper);
    }
}
