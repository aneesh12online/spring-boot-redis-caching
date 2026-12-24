package dev.bookshelf.core;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;

@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration")
public class BookshelfAutoConfiguration {

    @Bean
    BookRepository bookRepository(JdbcClient jdbcClient, @Value("${bookshelf.db.latency:0ms}") Duration latency) {
        return new BookRepository(jdbcClient, latency);
    }
}
