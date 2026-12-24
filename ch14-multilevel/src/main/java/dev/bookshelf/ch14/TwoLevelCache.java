package dev.bookshelf.ch14;

import java.util.concurrent.Callable;
import java.util.function.BiConsumer;

import org.springframework.cache.Cache;

/** Level 1 is local memory, level 2 is Redis. Every write tells the other nodes to drop their copy. */
public class TwoLevelCache implements Cache {

    private final Cache local;
    private final Cache remote;
    private final BiConsumer<String, Object> announce; // (cache name, key), key null = whole cache

    TwoLevelCache(Cache local, Cache remote, BiConsumer<String, Object> announce) {
        this.local = local;
        this.remote = remote;
        this.announce = announce;
    }

    @Override
    public String getName() {
        return remote.getName();
    }

    @Override
    public Object getNativeCache() {
        return this;
    }

    @Override
    public ValueWrapper get(Object key) {
        ValueWrapper hit = local.get(key);
        if (hit == null) {
            hit = remote.get(key);
            if (hit != null) {
                local.put(key, hit.get());
            }
        }
        return hit;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Class<T> type) {
        ValueWrapper hit = get(key);
        return hit == null ? null : (T) hit.get();
    }

    @Override
    public <T> T get(Object key, Callable<T> loader) {
        return local.get(key, () -> remote.get(key, loader)); // one load per node and key
    }

    @Override
    public void put(Object key, Object value) {
        remote.put(key, value);
        local.put(key, value);
        announce.accept(getName(), key);
    }

    @Override
    public void evict(Object key) {
        remote.evict(key); // remote first: otherwise a concurrent read could refill level 1 from the old level 2
        local.evict(key);
        announce.accept(getName(), key);
    }

    @Override
    public void clear() {
        remote.clear();
        local.clear();
        announce.accept(getName(), null);
    }

    void dropLocal(String key) {
        if (key == null) {
            local.clear();
        } else {
            local.evict(key);
        }
    }
}
