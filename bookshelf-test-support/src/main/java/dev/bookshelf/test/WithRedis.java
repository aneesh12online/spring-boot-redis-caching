package dev.bookshelf.test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.context.ContextConfiguration;

/** Points spring.data.redis.* at a throwaway Redis and empties it before each test. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ContextConfiguration(initializers = SharedRedis.class)
@ExtendWith(SharedRedis.FlushBeforeEach.class)
public @interface WithRedis {
}
