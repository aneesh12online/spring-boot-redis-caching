package dev.bookshelf.ch22;

import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.valkey.springframework.data.valkey.cache.ValkeyCacheConfiguration;
import io.valkey.springframework.data.valkey.cache.ValkeyCacheManager;
import io.valkey.springframework.data.valkey.cache.ValkeyCacheWriter;
import io.valkey.springframework.data.valkey.connection.ValkeyConnectionFactory;
import io.valkey.springframework.data.valkey.serializer.JacksonJsonValkeySerializer;
import io.valkey.springframework.data.valkey.serializer.ValkeySerializationContext.SerializationPair;

import dev.bookshelf.core.Book;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class ValkeyCacheConfig {

    @Bean
    ValkeyCacheManager cacheManager(ValkeyConnectionFactory connections, JsonMapper mapper) {
        return ValkeyCacheManager
                .builder(ValkeyCacheWriter.create(connections, writer -> writer.immediateWrites()))
                .cacheDefaults(ValkeyCacheConfiguration.defaultCacheConfig()
                        .entryTtl(Duration.ofMinutes(10))
                        .serializeValuesWith(SerializationPair
                                .fromSerializer(new JacksonJsonValkeySerializer<>(mapper, Book.class))))
                .build();
    }
}
