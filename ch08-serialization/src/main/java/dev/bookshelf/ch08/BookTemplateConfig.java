package dev.bookshelf.ch08;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;

import dev.bookshelf.core.Book;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class BookTemplateConfig {

    /** Uses the application's own JsonMapper, so spring.jackson.* settings apply here too. */
    @Bean
    RedisTemplate<String, Book> bookTemplate(RedisConnectionFactory connections, JsonMapper mapper) {
        RedisTemplate<String, Book> template = new RedisTemplate<>();
        template.setConnectionFactory(connections);
        template.setKeySerializer(RedisSerializer.string());
        template.setValueSerializer(new JacksonJsonRedisSerializer<>(mapper, Book.class));
        return template;
    }
}
