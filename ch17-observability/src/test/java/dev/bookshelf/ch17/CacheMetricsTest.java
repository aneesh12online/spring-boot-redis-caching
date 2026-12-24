package dev.bookshelf.ch17;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.StringRedisTemplate;

import dev.bookshelf.test.WithRedis;
import io.micrometer.core.instrument.MeterRegistry;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMetrics
@WithRedis
class CacheMetricsTest {

    @LocalServerPort
    int port;
    @Autowired
    MeterRegistry metrics;
    @Autowired
    StringRedisTemplate redis;

    String get(String path) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                    BodyHandlers.ofString()).body();
        }
    }

    @Test
    void hitsMissesAndRedisLatencyAreMeasured() throws Exception {
        get("/titles/978-0001");
        await().until(() -> redis.hasKey("titles::978-0001")); // cache writes are asynchronous by default
        for (int i = 0; i < 9; i++) {
            get("/titles/978-0001");
        }
        assertThat(count("hit")).isEqualTo(9);
        assertThat(count("miss")).isEqualTo(1);

        String scrape = get("/actuator/prometheus");
        scrape.lines().filter(l -> !l.startsWith("#")).filter(l -> l.startsWith("cache_") || l.contains("lettuce"))
                .limit(30).forEach(System.out::println);
        assertThat(scrape).contains("cache_gets_total{application=\"bookshelf\",cache=\"titles\"");
        System.out.println(get("/actuator/caches"));
        System.out.println(get("/actuator/health"));
    }

    private double count(String result) {
        return metrics.get("cache.gets").tags("cache", "titles", "result", result).functionCounter().count();
    }
}
