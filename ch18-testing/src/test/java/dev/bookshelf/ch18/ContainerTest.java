package dev.bookshelf.ch18;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Skipped when no Docker is available. */
@SpringBootTest(properties = "spring.cache.type=redis")
@Testcontainers(disabledWithoutDocker = true)
class ContainerTest {

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:8").withExposedPorts(6379);

    @Autowired
    ViewCounter counter;

    @Test
    void countsInARealRedis() {
        assertThat(counter.viewed("978-0001")).isEqualTo(1);
    }
}
