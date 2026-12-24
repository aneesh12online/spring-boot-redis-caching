package dev.bookshelf.test;

import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.GenericContainer;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;

/**
 * One Redis per test JVM. Uses, in this order: the BOOKSHELF_REDIS environment variable (host:port),
 * a redis-server binary, or a redis:8 container.
 */
public class SharedRedis implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static String host;
    private static int port;

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        start();
        TestPropertyValues.of("spring.data.redis.host=" + host, "spring.data.redis.port=" + port).applyTo(context);
    }

    public static synchronized int port() {
        start();
        return port;
    }

    private static synchronized void start() {
        if (host != null) {
            return;
        }
        String external = System.getenv("BOOKSHELF_REDIS");
        if (external != null) {
            host = external.split(":")[0];
            port = Integer.parseInt(external.split(":")[1]);
        } else if (RedisServer.binary().isPresent()) {
            port = RedisServer.start().port();
            host = "127.0.0.1";
        } else {
            GenericContainer<?> container = new GenericContainer<>("redis:8").withExposedPorts(6379);
            container.start();
            port = container.getMappedPort(6379);
            host = container.getHost();
        }
    }

    static class FlushBeforeEach implements BeforeEachCallback {

        @Override
        public void beforeEach(ExtensionContext context) {
            start();
            try (RedisClient client = RedisClient.create(RedisURI.create(host, port)); var connection = client.connect()) {
                connection.sync().flushall();
            }
        }
    }
}
