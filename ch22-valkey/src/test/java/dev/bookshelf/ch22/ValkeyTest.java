package dev.bookshelf.ch22;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import dev.bookshelf.core.BookRepository;
import dev.bookshelf.test.RedisServer;
import io.valkey.springframework.data.valkey.core.StringValkeyTemplate;

/** Needs a valkey-server on the PATH. */
@SpringBootTest
class ValkeyTest {

    static RedisServer server;

    @Autowired
    CatalogService catalog;
    @Autowired
    BookRepository books;
    @Autowired
    StringValkeyTemplate valkey;

    @BeforeAll
    static void start() {
        var binary = RedisServer.findOnPath("valkey-server");
        assumeTrue(binary.isPresent(), "valkey-server not found");
        int port = RedisServer.freePort();
        server = RedisServer.launch(binary.get(), port, List.of("--port", "" + port));
    }

    @AfterAll
    static void stop() {
        if (server != null) {
            server.close();
        }
    }

    @DynamicPropertySource
    static void connection(DynamicPropertyRegistry registry) {
        registry.add("VALKEY_PORT", () -> server.port());
    }

    @Test
    void cachesInValkey() {
        catalog.byIsbn("978-0001");
        assertThat(catalog.byIsbn("978-0001").title()).isEqualTo("The Patient Cache");
        assertThat(books.queryCount()).isEqualTo(1);
        assertThat(valkey.opsForValue().get("books::978-0001")).contains("The Patient Cache");
    }
}
