package dev.bookshelf.ch14;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.cache.Cache;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import com.github.benmanes.caffeine.cache.Caffeine;

import dev.bookshelf.core.Book;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class TwoLevelConfig {

    static final String CHANNEL = "cache-invalidation";

    /** Lets a node ignore its own messages. */
    record NodeId(String value) {
    }

    @Bean
    NodeId nodeId() {
        return new NodeId(UUID.randomUUID().toString());
    }

    @Bean
    SimpleCacheManager cacheManager(RedisConnectionFactory connections, StringRedisTemplate redis, JsonMapper mapper,
            NodeId node) {
        // Not a bean: Spring must see only one CacheManager.
        RedisCacheManager remote = RedisCacheManager
                .builder(RedisCacheWriter.create(connections, writer -> writer.immediateWrites()))
                .cacheDefaults(RedisCacheConfiguration.defaultCacheConfig()
                        .entryTtl(Duration.ofMinutes(10))
                        .serializeValuesWith(SerializationPair
                                .fromSerializer(new JacksonJsonRedisSerializer<>(mapper, Book.class))))
                .build();

        List<Cache> caches = Stream.of("books").<Cache>map(name -> new TwoLevelCache(
                new CaffeineCache(name, Caffeine.newBuilder()
                        .maximumSize(1_000)
                        .expireAfterWrite(Duration.ofSeconds(30)) // upper bound for staleness if a message is lost
                        .build()),
                remote.getCache(name),
                (cache, key) -> redis.convertAndSend(CHANNEL,
                        node.value() + "|" + cache + "|" + (key == null ? "" : key)))).toList();

        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(caches);
        return manager;
    }
}
