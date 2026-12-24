package dev.bookshelf.ch08;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;

import dev.bookshelf.core.Book;
import dev.bookshelf.test.WithRedis;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

@SpringBootTest
@WithRedis
class SerializersTest {

    record SerializableBook(String isbn, String title, String author, long priceCents, int stock, long version)
            implements Serializable {
    }

    static final Book BOOK = new Book("978-0001", "The Patient Cache", "Mira Holt", 2999, 12, 1);

    @Autowired
    RedisTemplate<String, Book> bookTemplate;
    @Autowired
    StringRedisTemplate strings;
    @Autowired
    JsonMapper mapper;

    @Test
    void typedTemplateStoresPlainJson() {
        bookTemplate.opsForValue().set("book:978-0001", BOOK);
        String json = strings.opsForValue().get("book:978-0001");
        System.out.println(json);
        assertThat(json).startsWith("{\"isbn\":\"978-0001\"").doesNotContain("@class");
        assertThat(bookTemplate.opsForValue().get("book:978-0001")).isEqualTo(BOOK);
    }

    @Test
    void jdkSerializationNeedsSerializable() {
        assertThatThrownBy(() -> RedisSerializer.java().serialize(BOOK)).isInstanceOf(SerializationException.class);
    }

    @Test
    void genericJsonWithoutTypingReturnsAMap() {
        var generic = GenericJacksonJsonRedisSerializer.builder().build();
        assertThat(generic.deserialize(generic.serialize(BOOK))).isInstanceOf(Map.class);
    }

    /** RedisSerializer.json() trusts whatever class name it finds in the value. */
    @Test
    void jsonShortcutInstantiatesAnyClass() {
        RedisSerializer<Object> json = RedisSerializer.json();
        assertThat(json.deserialize(json.serialize(BOOK))).isEqualTo(BOOK);

        byte[] foreign = "{\"@class\":\"org.springframework.mock.env.MockEnvironment\"}".getBytes();
        assertThat(json.deserialize(foreign)).isInstanceOf(org.springframework.mock.env.MockEnvironment.class);
    }

    @Test
    void genericJsonWithSafeTypingKeepsTheType() {
        var onlyOurTypes = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("dev.bookshelf.")
                .allowIfSubType("java.util.")
                .build();
        var generic = GenericJacksonJsonRedisSerializer.builder().enableDefaultTyping(onlyOurTypes).build();
        byte[] bytes = generic.serialize(BOOK);
        System.out.println(new String(bytes));
        assertThat(generic.deserialize(bytes)).isEqualTo(BOOK);

        byte[] foreign = "{\"@class\":\"org.springframework.mock.env.MockEnvironment\"}".getBytes();
        assertThatThrownBy(() -> generic.deserialize(foreign)).isInstanceOf(SerializationException.class)
                .hasMessageContaining("denied resolution");
    }

    @Test
    void sizes() {
        var book = new SerializableBook("978-0001", "The Patient Cache", "Mira Holt", 2999, 12, 1);
        List<SerializableBook> hundred = IntStream.range(0, 100).mapToObj(i -> new SerializableBook("979-" + i,
                "Generated Title " + i, "Author " + i % 10, 1000 + i, i % 20, 1)).toList();
        var typed = new JacksonJsonRedisSerializer<Object>(mapper, Object.class);
        var typing = GenericJacksonJsonRedisSerializer.builder().enableUnsafeDefaultTyping().build();
        var gzip = new GzipRedisSerializer<>(typed, 512);
        for (Object value : List.of(book, new java.util.ArrayList<>(hundred))) {
            System.out.printf("jdk=%d json=%d json+types=%d gzip(json)=%d%n", RedisSerializer.java().serialize(value).length,
                    typed.serialize(value).length, typing.serialize(value).length, gzip.serialize(value).length);
        }
        assertThat(gzip.serialize(hundred).length).isLessThan(typed.serialize(hundred).length / 3);
        assertThat(gzip.serialize(book)[0]).isZero();
        assertThat(gzip.deserialize(gzip.serialize(hundred))).asInstanceOf(
                org.assertj.core.api.InstanceOfAssertFactories.LIST).hasSize(100);
    }

    /** Version 2 of the class: one field more, one field gone. */
    record BookV2(String isbn, String title, String author, long priceCents, String language) {
    }

    @Test
    void addedAndRemovedFieldsAreTolerated() {
        byte[] v1 = new JacksonJsonRedisSerializer<>(mapper, Book.class).serialize(BOOK);
        BookV2 v2 = new JacksonJsonRedisSerializer<>(mapper, BookV2.class).deserialize(v1);
        assertThat(v2).isEqualTo(new BookV2("978-0001", "The Patient Cache", "Mira Holt", 2999, null));
    }

    record BookRenamed(String isbn, long price) {
    }

    record BookRenamedBoxed(String isbn, Long price) {
    }

    /** A renamed primitive fails to read. A renamed object field is worse: it is silently null. */
    @Test
    void renamedFieldsBreakOldEntries() {
        byte[] v1 = new JacksonJsonRedisSerializer<>(mapper, Book.class).serialize(BOOK);
        assertThatThrownBy(() -> new JacksonJsonRedisSerializer<>(mapper, BookRenamed.class).deserialize(v1))
                .isInstanceOf(SerializationException.class).hasMessageContaining("Cannot map `null` into type `long`");
        assertThat(new JacksonJsonRedisSerializer<>(mapper, BookRenamedBoxed.class).deserialize(v1).price()).isNull();
    }
}
