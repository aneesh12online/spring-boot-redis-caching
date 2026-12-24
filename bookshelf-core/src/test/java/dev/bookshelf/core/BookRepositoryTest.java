package dev.bookshelf.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class BookRepositoryTest {

    @SpringBootApplication
    static class TestApp {
    }

    @Autowired
    BookRepository books;

    @Test
    void readsAndUpdates() {
        assertThat(books.findByIsbn("978-0001")).get().extracting(Book::title).isEqualTo("The Patient Cache");
        assertThat(books.findByIsbn("missing")).isEmpty();
        assertThat(books.findByAuthor("Mira Holt")).hasSize(2);
        assertThat(books.findCheapest(3)).hasSize(3);

        Book updated = books.updatePrice("978-0001", 1000);
        assertThat(updated.version()).isEqualTo(2);
        assertThatThrownBy(() -> books.updatePrice("missing", 1)).isInstanceOf(BookNotFoundException.class);
    }
}
