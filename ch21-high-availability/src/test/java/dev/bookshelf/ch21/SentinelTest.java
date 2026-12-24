package dev.bookshelf.ch21;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import dev.bookshelf.test.RedisServer;
import io.lettuce.core.api.async.RedisAsyncCommands;

/** One master, one replica, three sentinels. Kills the master and measures the gap. */
class SentinelTest {

    @TempDir
    Path dir;

    @Test
    void theApplicationFollowsTheNewMaster() throws Exception {
        List<RedisServer> servers = new ArrayList<>();
        try {
            RedisServer master = RedisServer.start();
            servers.add(master);
            RedisServer replica = RedisServer.start("--replicaof", "127.0.0.1", "" + master.port());
            servers.add(replica);

            List<String> nodes = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                int port = RedisServer.freePort();
                Path config = Files.writeString(dir.resolve("sentinel-" + i + ".conf"), """
                        port %d
                        sentinel monitor bookshelf 127.0.0.1 %d 2
                        sentinel down-after-milliseconds bookshelf 1000
                        sentinel failover-timeout bookshelf 5000
                        """.formatted(port, master.port()));
                servers.add(RedisServer.launch(RedisServer.binary().orElseThrow(), port,
                        List.of(config.toString(), "--sentinel")));
                nodes.add("127.0.0.1:" + port);
            }
            Thread.sleep(3000); // sentinels find each other and the replica

            try (var app = new SpringApplicationBuilder(HighAvailabilityApplication.class).profiles("sentinel")
                    .run("--SENTINEL_NODES=" + String.join(",", nodes))) {
                var redis = app.getBean(StringRedisTemplate.class);
                redis.opsForValue().set("k", "before");
                assertThat(replicasThatHaveTheWrite(redis)).isEqualTo(1);

                long start = System.nanoTime();
                master.close();
                await().atMost(Duration.ofSeconds(40)).pollInterval(Duration.ofMillis(100)).ignoreExceptions()
                        .untilAsserted(() -> redis.opsForValue().set("k2", "after"));
                System.out.printf("writes worked again after %d ms%n", (System.nanoTime() - start) / 1_000_000);
                assertThat(redis.opsForValue().get("k")).isEqualTo("before");
            }
        } finally {
            servers.forEach(RedisServer::close);
        }
    }

    /** WAIT 1 1000: blocks until one replica has everything written so far, for at most a second. */
    @SuppressWarnings("unchecked")
    private static long replicasThatHaveTheWrite(StringRedisTemplate redis) {
        return redis.execute((RedisCallback<Long>) connection -> ((RedisAsyncCommands<byte[], byte[]>) connection
                .getNativeConnection()).waitForReplication(1, 1000).toCompletableFuture().join());
    }
}
