package dev.bookshelf.ch15;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpSession;

@RestController
class ShopController {

    private final StringRedisTemplate redis;

    ShopController(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @GetMapping("/search")
    String search(@RequestParam String q) {
        return "results for " + q;
    }

    /** The session lives in Redis, so any node can serve the next request. */
    @PostMapping("/wishlist")
    @SuppressWarnings("unchecked")
    List<String> wish(@RequestParam String isbn, HttpSession session) {
        List<String> wishes = new ArrayList<>(
                (List<String>) java.util.Objects.requireNonNullElse(session.getAttribute("wishes"), List.of()));
        wishes.add(isbn);
        session.setAttribute("wishes", wishes); // must be set again, or the change is not saved
        return wishes;
    }

    /** A retry with the same key gets the first answer and does not create a second order. */
    @PostMapping("/orders")
    ResponseEntity<String> order(@RequestHeader("Idempotency-Key") String key) {
        String redisKey = "idempotency:" + key;
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(redisKey, "in-progress", Duration.ofMinutes(1)))) {
            String previous = redis.opsForValue().get(redisKey);
            return "in-progress".equals(previous) ? ResponseEntity.status(HttpStatus.CONFLICT).build()
                    : ResponseEntity.ok(previous);
        }
        String orderId = UUID.randomUUID().toString(); // place the real order here
        redis.opsForValue().set(redisKey, orderId, Duration.ofHours(24));
        return ResponseEntity.status(HttpStatus.CREATED).body(orderId);
    }
}
