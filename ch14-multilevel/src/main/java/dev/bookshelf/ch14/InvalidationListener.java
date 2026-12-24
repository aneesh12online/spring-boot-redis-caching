package dev.bookshelf.ch14;

import java.util.concurrent.CountDownLatch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.annotation.RedisListener;
import org.springframework.data.redis.connection.SubscriptionListener;
import org.springframework.stereotype.Component;

import dev.bookshelf.ch14.TwoLevelConfig.NodeId;

@Component
class InvalidationListener implements SubscriptionListener {

    private static final Logger log = LoggerFactory.getLogger(InvalidationListener.class);

    private final CacheManager caches;
    private final NodeId node;
    final CountDownLatch subscribed = new CountDownLatch(1);

    InvalidationListener(CacheManager caches, NodeId node) {
        this.caches = caches;
        this.node = node;
    }

    @RedisListener(TwoLevelConfig.CHANNEL)
    void invalidate(String message) {
        String[] parts = message.split("\\|", 3); // node | cache | key
        if (!parts[0].equals(node.value()) && caches.getCache(parts[1]) instanceof TwoLevelCache cache) {
            cache.dropLocal(parts[2].isEmpty() ? null : parts[2]);
        }
    }

    /** Called on every (re)connect. Messages sent while we were away are gone, so drop everything local. */
    @Override
    public void onChannelSubscribed(byte[] channel, long count) {
        log.info("Subscribed to {}, clearing local caches", new String(channel));
        for (String name : caches.getCacheNames()) {
            if (caches.getCache(name) instanceof TwoLevelCache cache) {
                cache.dropLocal(null);
            }
        }
        subscribed.countDown();
    }
}
