package dev.bookshelf.ch16;

import java.util.List;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.RedisSerializer;

import dev.bookshelf.core.Book;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class ReactiveConfig {

    @Bean
    RedisCacheManagerBuilderCustomizer caches(JsonMapper mapper) {
        var listType = mapper.getTypeFactory().constructCollectionType(List.class, Book.class);
        return builder -> builder
                .withCacheConfiguration("books", builder.cacheDefaults().serializeValuesWith(
                        SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(mapper, Book.class))))
                .withCacheConfiguration("bookLists", builder.cacheDefaults().serializeValuesWith(
                        SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(mapper, listType))));
    }

    @Bean
    ReactiveRedisTemplate<String, Book> reactiveBookTemplate(ReactiveRedisConnectionFactory connections,
            JsonMapper mapper) {
        return new ReactiveRedisTemplate<>(connections, RedisSerializationContext
                .<String, Book>newSerializationContext(RedisSerializer.string())
                .value(new JacksonJsonRedisSerializer<>(mapper, Book.class)).build());
    }
}
