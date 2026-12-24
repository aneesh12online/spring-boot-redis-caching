package dev.bookshelf.ch14;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;

import dev.bookshelf.core.BookRepository;
import dev.bookshelf.test.RedisServer;

/** Starts the application twice, like two pods behind a load balancer. */
class TwoNodesTest {

    static final String ISBN = "978-0001";

    RedisServer server;
    ConfigurableApplicationContext nodeA;
    ConfigurableApplicationContext nodeB;

    @BeforeEach
    void startNodes() throws Exception {
        server = RedisServer.start();
        nodeA = start("always");
        nodeB = start("never");
        for (var node : new ConfigurableApplicationContext[] { nodeA, nodeB }) {
            assertThat(node.getBean(InvalidationListener.class).subscribed.await(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    private ConfigurableApplicationContext start(String initSql) {
        return new SpringApplicationBuilder(MultiLevelApplication.class).web(WebApplicationType.NONE)
                .run("--spring.data.redis.port=" + server.port(), "--spring.sql.init.mode=" + initSql);
    }

    @AfterEach
    void stopNodes() {
        nodeA.getBean(org.springframework.jdbc.core.simple.JdbcClient.class).sql("drop table book").update();
        nodeA.close();
        nodeB.close();
        server.close();
    }

    @Test
    void levelTwoIsSharedAndEvictionReachesTheOtherNode() {
        CatalogService a = nodeA.getBean(CatalogService.class);
        CatalogService b = nodeB.getBean(CatalogService.class);

        a.byIsbn(ISBN); // loads from the database, fills level 2 and A's level 1
        b.byIsbn(ISBN); // served by level 2
        assertThat(nodeB.getBean(BookRepository.class).queryCount()).isZero();

        a.changePrice(ISBN, 555);
        await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> assertThat(b.byIsbn(ISBN).priceCents()).isEqualTo(555));
    }

    @Test
    void levelOneKeepsWorkingWithoutRedisAndIsClearedAfterReconnect() {
        CatalogService b = nodeB.getBean(CatalogService.class);
        long before = b.byIsbn(ISBN).priceCents();

        server.close();
        assertThat(b.byIsbn(ISBN).priceCents()).isEqualTo(before); // level 1 hit, Redis is down

        // Someone changes the price while the invalidation channel is dead.
        nodeA.getBean(BookRepository.class).updatePrice(ISBN, 666);
        server = RedisServer.startOn(server.port());
        await().atMost(Duration.ofSeconds(15)).ignoreExceptions()
                .untilAsserted(() -> assertThat(b.byIsbn(ISBN).priceCents()).isEqualTo(666));
        assertThat(nodeB.getBean(StringRedisTemplate.class).hasKey("books::" + ISBN)).isTrue();
    }
}
