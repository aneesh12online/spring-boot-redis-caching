package dev.bookshelf.ch03;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.cache.interceptor.SimpleKey;

import dev.bookshelf.ch03.SearchService.Query;
import dev.bookshelf.core.BookRepository;

@SpringBootTest
class KeysTest {

    @Autowired
    SearchService search;
    @Autowired
    BookRepository books;
    @Autowired
    CacheManager caches;

    @BeforeEach
    void reset() {
        caches.resetCaches();
        books.resetQueryCount();
    }

    @SuppressWarnings("unchecked")
    private Map<Object, Object> entries(String cache) {
        return (Map<Object, Object>) caches.getCache(cache).getNativeCache();
    }

    @Test
    void defaultKeys() {
        search.search("Mira Holt", 1);
        assertThat(entries("search")).containsOnlyKeys(new SimpleKey("Mira Holt", 1));
        assertThat(entries("search").keySet().iterator().next()).hasToString("SimpleKey [Mira Holt, 1]");

        search.search(new Query("Mira Holt", 1));
        search.search(new Query("Mira Holt", 1));
        assertThat(entries("searchByQuery")).containsOnlyKeys(new Query("Mira Holt", 1));
        assertThat(books.queryCount()).isEqualTo(2);
    }

    @Test
    void normalisedKeysShareAnEntry() {
        search.searchNormalised("Mira Holt");
        search.searchNormalised("  mira holt ");
        assertThat(entries("normalised")).containsOnlyKeys("mira holt");
        assertThat(books.queryCount()).isEqualTo(1);
    }

    @Test
    void conditionAndUnless() {
        search.cheapest(100);
        assertThat(entries("conditional")).isEmpty();
        search.cheapest(0);
        assertThat(entries("conditional")).isEmpty();
        search.cheapest(5);
        assertThat(entries("conditional")).containsOnlyKeys(5);
    }

    @Test
    void methodAwareKeysPreventCollisions() {
        assertThat(search.describe("Mira Holt")).isEqualTo("Mira Holt wrote 2 books");
        assertThat(search.firstTitle("Mira Holt")).isEqualTo("Notes on Latency");
        assertThat(entries("shared")).containsOnlyKeys("describe:Mira Holt", "firstTitle:Mira Holt");
    }
}
