package dev.bookshelf.ch18;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import dev.bookshelf.core.Book;
import tools.jackson.databind.json.JsonMapper;

/** Kept out of the application class so that test slices can leave it out. */
@Configuration
@EnableCaching
public class CachingConfig {

    @Bean
    RedisCacheManagerBuilderCustomizer books(JsonMapper mapper) {
        return builder -> builder.withCacheConfiguration("books", builder.cacheDefaults().serializeValuesWith(
                SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(mapper, Book.class))));
    }
}
