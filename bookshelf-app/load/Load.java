import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** java Load.java [baseUrl] [requests] [concurrency]: skewed reads over 1,000 books. */
public class Load {

    public static void main(String[] args) throws Exception {
        String base = args.length > 0 ? args[0] : "http://localhost:8080";
        int requests = args.length > 1 ? Integer.parseInt(args[1]) : 5_000;
        int concurrency = args.length > 2 ? Integer.parseInt(args[2]) : 20;
        long[] micros = new long[requests];
        AtomicInteger next = new AtomicInteger();
        AtomicInteger errors = new AtomicInteger();
        Random random = new Random(42);
        int[] books = random.doubles(requests).mapToInt(d -> 1 + (int) (1000 * Math.pow(d, 4))).toArray();

        long start = System.nanoTime();
        try (HttpClient client = HttpClient.newHttpClient(); var pool = Executors.newFixedThreadPool(concurrency)) {
            for (int t = 0; t < concurrency; t++) {
                pool.submit(() -> {
                    for (int i; (i = next.getAndIncrement()) < requests;) {
                        var uri = URI.create(base + "/books/979-%04d".formatted(Math.min(books[i], 1000)));
                        long begin = System.nanoTime();
                        try {
                            var response = client.send(HttpRequest.newBuilder(uri).build(), BodyHandlers.ofString());
                            if (response.statusCode() != 200) errors.incrementAndGet();
                        } catch (Exception e) {
                            errors.incrementAndGet();
                        }
                        micros[i] = (System.nanoTime() - begin) / 1000;
                    }
                });
            }
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        Arrays.sort(micros);
        System.out.printf("requests=%d errors=%d throughput=%.0f/s p50=%.1fms p95=%.1fms p99=%.1fms%n", requests,
                errors.get(), requests / seconds, micros[requests / 2] / 1e3, micros[(int) (requests * .95)] / 1e3,
                micros[(int) (requests * .99)] / 1e3);
    }
}
