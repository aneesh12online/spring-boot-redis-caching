package dev.bookshelf.ch19;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import dev.bookshelf.test.RedisServer;

/** Needs a local redis-server built with TLS, and openssl. */
@SpringBootTest
@ActiveProfiles("secure")
@DisabledOnOs(OS.WINDOWS)
class SecureRedisTest {

    @TempDir
    static Path certs;
    static RedisServer server;

    @Autowired
    StringRedisTemplate redis;

    @BeforeAll
    static void startSecureRedis() throws Exception {
        assertThat(new ProcessBuilder("./make-certs.sh", certs.toString()).inheritIO().start().waitFor()).isZero();
        int port = RedisServer.freePort();
        server = RedisServer.launch(RedisServer.binary().orElseThrow(), port, List.of(
                "--port", "0", "--tls-port", "" + port,
                "--tls-cert-file", certs + "/server.crt", "--tls-key-file", certs + "/server.key",
                "--tls-ca-cert-file", certs + "/ca.crt", "--tls-auth-clients", "yes",
                "--aclfile", Path.of("src/main/resources/users.acl").toAbsolutePath().toString()));
    }

    @AfterAll
    static void stop() {
        server.close();
    }

    @DynamicPropertySource
    static void connection(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.port", () -> server.port());
        registry.add("REDIS_PASSWORD", () -> "change-me-app");
        registry.add("REDIS_CA_FILE", () -> "file:" + certs + "/ca.crt");
        registry.add("REDIS_CLIENT_CERT", () -> "file:" + certs + "/client.crt");
        registry.add("REDIS_CLIENT_KEY", () -> "file:" + certs + "/client.key");
    }

    @Test
    void theAppCanUseItsOwnKeysOverTls() {
        redis.opsForValue().set("bookshelf:greeting", "hello");
        assertThat(redis.opsForValue().get("bookshelf:greeting")).isEqualTo("hello");
    }

    @Test
    void otherKeysAndDangerousCommandsAreRefused() {
        assertThatThrownBy(() -> redis.opsForValue().get("payments:1")).rootCause().hasMessageContaining("NOPERM");
        assertThatThrownBy(() -> redis.keys("*")).rootCause().hasMessageContaining("NOPERM");
        assertThatThrownBy(() -> redis.execute((RedisCallback<Void>) c -> {
            c.serverCommands().flushAll();
            return null;
        })).rootCause().hasMessageContaining("NOPERM");
    }

    /** The health check of Actuator sends INFO, which belongs to the dangerous commands. */
    @Test
    void infoAndTheOwnChannelsAreAllowed() {
        assertThat(redis.execute((RedisCallback<Properties>) c -> c.serverCommands().info("server")))
                .containsKey("redis_version");
        redis.convertAndSend("bookshelf:cache-invalidation", "978-0001");
        assertThatThrownBy(() -> redis.convertAndSend("payments:events", "x"))
                .rootCause().hasMessageContaining("NOPERM");
    }
}
