package dev.bookshelf.app;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import dev.bookshelf.core.Book;
import io.lettuce.core.ClientOptions.DisconnectedBehavior;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@Profile("redis")
class RedisCachingConfig {

    /** Without a connection, fail at once instead of waiting for the timeout. See Chapter 20. */
    @Bean
    LettuceClientOptionsBuilderCustomizer rejectWhileDisconnected() {
        return options -> options.disconnectedBehavior(DisconnectedBehavior.REJECT_COMMANDS);
    }

    @Bean
    RedisCacheManagerBuilderCustomizer bookshelfCaches(RedisConnectionFactory connections, JsonMapper mapper) {
        var book = new JacksonJsonRedisSerializer<>(mapper, Book.class);
        var bookList = new JacksonJsonRedisSerializer<Object>(mapper,
                mapper.getTypeFactory().constructCollectionType(List.class, Book.class));
        return builder -> {
            RedisCacheConfiguration defaults = builder.cacheDefaults().entryTtl(Duration.ofMinutes(10));
            // Wait for Redis on every write. Chapter 9 shows what happens without this line.
            builder.cacheWriter(RedisCacheWriter.create(connections,
                    writer -> writer.immediateWrites().collectStatistics()));
            builder.withCacheConfiguration("books", defaults
                    .serializeValuesWith(SerializationPair.fromSerializer(book)).disableCachingNullValues());
            builder.withCacheConfiguration("bookLists", defaults.entryTtl(Duration.ofMinutes(1))
                    .serializeValuesWith(SerializationPair.fromSerializer(bookList)).disableCachingNullValues());
        };
    }
}
