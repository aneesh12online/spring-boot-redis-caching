package dev.bookshelf.ch03;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class KeyConfig {

    /** firstTitle:Mira Holt instead of just Mira Holt. */
    @Bean
    KeyGenerator methodAwareKeys() {
        return (target, method, params) -> method.getName() + ":"
                + Arrays.stream(params).map(String::valueOf).collect(Collectors.joining(","));
    }
}
