package dev.bookshelf.ch18;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.redis.test.autoconfigure.DataRedisTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;

import dev.bookshelf.test.WithRedis;

/** The slice starts Redis support only. Your own components must be imported. */
@DataRedisTest
@Import(ViewCounter.class)
@WithRedis
class ViewCounterSliceTest {

    @Autowired
    ViewCounter counter;
    @Autowired
    ApplicationContext context;

    @Test
    void counts() {
        counter.viewed("978-0001");
        assertThat(counter.viewed("978-0001")).isEqualTo(2);
        assertThat(context.getBeanNamesForType(CatalogService.class)).isEmpty();
    }
}
