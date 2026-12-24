package dev.bookshelf.patterns;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.scheduling.annotation.EnableScheduling;

import dev.bookshelf.core.Book;
import tools.jackson.databind.json.JsonMapper;

@SpringBootApplication
@EnableScheduling
public class PatternsApplication {

    @Bean
    RedisTemplate<String, Book> bookTemplate(RedisConnectionFactory connections, JsonMapper mapper) {
        RedisTemplate<String, Book> template = new RedisTemplate<>();
        template.setConnectionFactory(connections);
        template.setKeySerializer(RedisSerializer.string());
        template.setValueSerializer(new JacksonJsonRedisSerializer<>(mapper, Book.class));
        return template;
    }
}
