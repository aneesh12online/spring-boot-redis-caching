package dev.bookshelf.ch20;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

import dev.bookshelf.core.BookRepository;
import dev.bookshelf.test.RedisServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;

/** Freezes and kills Redis under a running application. */
@ExtendWith(OutputCaptureExtension.class)
class RedisOutageTest {

    RedisServer server;
    ConfigurableApplicationContext app;
    GuardedCatalog catalog;
    BookRepository books;

    @BeforeEach
    void start() {
        server = RedisServer.start();
        app = new SpringApplicationBuilder(ResilienceApplication.class).web(WebApplicationType.NONE)
                .run("--spring.data.redis.port=" + server.port());
        catalog = app.getBean(GuardedCatalog.class);
        books = app.getBean(BookRepository.class);
    }

    @AfterEach
    void stop() {
        app.close();
        server.close();
    }

    long millisFor(Runnable call) {
        long start = System.nanoTime();
        call.run();
        return (System.nanoTime() - start) / 1_000_000;
    }

    @Test
    void annotatedMethodSurvivesARedisCrash(CapturedOutput log) {
        catalog.title("978-0001");
        server.close();
        long first = millisFor(() -> assertThat(catalog.title("978-0001")).isEqualTo("The Patient Cache"));
        long second = millisFor(() -> assertThat(catalog.title("978-0001")).isEqualTo("The Patient Cache"));
        catalog.forget("978-0001");
        System.out.printf("after crash: %d ms, then %d ms%n", first, second);
        assertThat(second).isLessThan(1000);
        assertThat(log).contains("titles read failed", "titles write failed", "titles evict failed");

        server = RedisServer.startOn(server.port());
        books.resetQueryCount();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            books.resetQueryCount();
            catalog.title("978-0001");
            catalog.title("978-0001");
            assertThat(books.queryCount()).isZero();
        });
    }

    /** SIGSTOP: the connection stays open but Redis never answers. This is the case that needs timeouts. */
    @Test
    void breakerStopsWaitingForAFrozenRedis() throws Exception {
        catalog.titleWithBreaker("978-0001");
        signal("STOP");
        long total = 0;
        for (int i = 1; i <= 10; i++) {
            long millis = millisFor(() -> catalog.titleWithBreaker("978-0001"));
            total += millis;
            System.out.println("frozen, call " + i + ": " + millis + " ms, breaker " + app.getBean(CircuitBreaker.class).getState());
        }
        assertThat(app.getBean(CircuitBreaker.class).getState()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(millisFor(() -> catalog.titleWithBreaker("978-0001"))).isLessThan(100);

        signal("CONT");
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(200)).untilAsserted(() -> {
            catalog.titleWithBreaker("978-0001");
            assertThat(app.getBean(CircuitBreaker.class).getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        });
    }

    private void signal(String name) throws Exception {
        new ProcessBuilder("kill", "-" + name, "" + server.pid()).start().waitFor();
    }
}
