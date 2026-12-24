package dev.bookshelf.ch21;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import dev.bookshelf.test.RedisServer;
import io.lettuce.core.RedisClient;

/** Three masters and three replicas on this machine. Needs redis-cli next to redis-server. */
@SpringBootTest
@ActiveProfiles("cluster")
class ClusterTest {

    static final List<RedisServer> nodes = new ArrayList<>();

    @Autowired
    StringRedisTemplate redis;

    @BeforeAll
    static void startCluster() throws Exception {
        List<String> args = new ArrayList<>(
                List.of("--bind", "127.0.0.1", "--cluster-enabled", "yes", "--cluster-node-timeout", "2000",
                        "--repl-diskless-sync-delay", "0"));
        if (RedisServer.supportsDirective("cluster-bus-port-protected-mode")) {
            args.addAll(List.of("--cluster-bus-port-protected-mode", "no")); // fine here: loopback only
        }
        for (int i = 0; i < 6; i++) {
            nodes.add(RedisServer.start(args.toArray(String[]::new)));
        }
        List<String> command = new ArrayList<>(
                List.of(RedisServer.binary().orElseThrow().replace("-server", "-cli"), "--cluster", "create"));
        nodes.forEach(node -> command.add("127.0.0.1:" + node.port()));
        command.addAll(List.of("--cluster-replicas", "1", "--cluster-yes"));
        assertThat(new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor()).isZero();
        await().atMost(Duration.ofSeconds(20)).until(() -> nodes.stream().allMatch(ClusterTest::readyForFailover));
    }

    /** A replica that has not finished its first copy cannot take over. */
    private static boolean readyForFailover(RedisServer node) {
        try (var client = RedisClient.create("redis://127.0.0.1:" + node.port()); var connection = client.connect()) {
            String replication = connection.sync().info("replication");
            return connection.sync().clusterInfo().contains("cluster_state:ok")
                    && (replication.contains("role:master") || replication.contains("master_link_status:up"));
        }
    }

    @AfterAll
    static void stop() {
        nodes.forEach(RedisServer::close);
    }

    @DynamicPropertySource
    static void connection(DynamicPropertyRegistry registry) {
        registry.add("CLUSTER_NODES",
                () -> nodes.stream().map(n -> "127.0.0.1:" + n.port()).collect(Collectors.joining(",")));
    }

    @Test
    void keysSpreadOverTheNodesAndHashTagsKeepThemTogether() {
        IntStream.range(0, 300).forEach(i -> redis.opsForValue().set("book:" + i, "" + i));
        // Lettuce splits MGET by slot, so this works although the keys live on different nodes.
        assertThat(redis.opsForValue().multiGet(List.of("book:1", "book:2", "book:3"))).containsExactly("1", "2", "3");

        var move = RedisScript.of("""
                redis.call('DECR', KEYS[1])
                return redis.call('INCR', KEYS[2])""", Long.class);
        assertThatThrownBy(() -> redis.execute(move, List.of("stock:berlin", "stock:hamburg")))
                .rootCause().hasMessageContaining("CROSSSLOT");
        assertThat(redis.execute(move, List.of("{stock}:berlin", "{stock}:hamburg"))).isEqualTo(1);
    }

    @Test
    void aReplicaTakesOverWhenAMasterDies() {
        long start = System.nanoTime();
        nodes.getFirst().close();
        await().atMost(Duration.ofSeconds(40)).pollInterval(Duration.ofMillis(200)).ignoreExceptions().untilAsserted(
                () -> IntStream.range(0, 100).forEach(i -> redis.opsForValue().set("after:" + i, "" + i)));
        System.out.printf("cluster fully writable again after %d ms%n", (System.nanoTime() - start) / 1_000_000);
    }
}
