package dev.bookshelf.ch08;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;

/** Compresses values above a threshold. The first byte says whether the rest is compressed. */
public class GzipRedisSerializer<T> implements RedisSerializer<T> {

    private static final byte PLAIN = 0;
    private static final byte GZIP = 1;

    private final RedisSerializer<T> delegate;
    private final int threshold;

    public GzipRedisSerializer(RedisSerializer<T> delegate, int threshold) {
        this.delegate = delegate;
        this.threshold = threshold;
    }

    @Override
    public byte[] serialize(T value) {
        byte[] raw = delegate.serialize(value);
        boolean compress = raw.length >= threshold;
        ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length + 1);
        out.write(compress ? GZIP : PLAIN);
        try (var target = compress ? new GZIPOutputStream(out) : out) {
            target.write(raw);
        } catch (IOException e) {
            throw new SerializationException("Could not compress value", e);
        }
        return out.toByteArray();
    }

    @Override
    public T deserialize(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        var body = new ByteArrayInputStream(bytes, 1, bytes.length - 1);
        try (var source = bytes[0] == GZIP ? new GZIPInputStream(body) : body) {
            return delegate.deserialize(source.readAllBytes());
        } catch (IOException e) {
            throw new SerializationException("Could not decompress value", e);
        }
    }
}
