package dev.bookshelf.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** A throwaway redis-server (or valkey-server) process on a random port. */
public final class RedisServer implements AutoCloseable {

    /** Override with -Dredis.server.binary=/path/to/valkey-server. */
    public static final String BINARY_PROPERTY = "redis.server.binary";

    private final Process process;
    private final int port;

    private RedisServer(Process process, int port) {
        this.process = process;
        this.port = port;
    }

    public static Optional<String> binary() {
        String configured = System.getProperty(BINARY_PROPERTY);
        return configured != null ? Optional.of(configured) : findOnPath("redis-server");
    }

    public static Optional<String> findOnPath(String name) {
        return Stream.of(System.getenv("PATH").split(java.io.File.pathSeparator))
                .map(dir -> Path.of(dir, name)).filter(Files::isExecutable).map(Path::toString).findFirst();
    }

    public static RedisServer start(String... extraArgs) {
        return startOn(freePort(), extraArgs);
    }

    /** Starts the server on a fixed port, for tests that stop it and bring it back. */
    public static RedisServer startOn(int port, String... extraArgs) {
        List<String> args = new ArrayList<>(List.of("--port", "" + port));
        args.addAll(List.of(extraArgs));
        return launch(binary().orElseThrow(), port, args);
    }

    public static RedisServer launch(String binary, int port, List<String> args) {
        try {
            Path dir = Files.createTempDirectory("redis-test");
            List<String> command = new ArrayList<>(List.of(binary));
            command.addAll(args);
            command.addAll(List.of("--save", "", "--dir", dir.toString()));
            Process process = new ProcessBuilder(command).redirectErrorStream(true)
                    .redirectOutput(dir.resolve("redis.log").toFile()).start();
            Runtime.getRuntime().addShutdownHook(new Thread(process::destroyForcibly));
            RedisServer server = new RedisServer(process, port);
            server.awaitListening(dir);
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Asks a running server, because an unknown directive on the command line stops it from starting. */
    public static boolean supportsDirective(String name) {
        try (RedisServer probe = start(); Socket socket = new Socket("127.0.0.1", probe.port())) {
            socket.getOutputStream().write(("CONFIG GET " + name + "\r\n").getBytes());
            byte[] reply = new byte[4];
            return socket.getInputStream().read(reply) > 1 && reply[1] != '0'; // *0 = nothing found
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public int port() {
        return port;
    }

    public long pid() {
        return process.pid();
    }

    @Override
    public void close() {
        process.destroyForcibly().onExit().join();
    }

    public static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            int port = socket.getLocalPort();
            // cluster nodes also need port + 10000
            return port < 50000 ? port : 20000 + port % 20000;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void awaitListening(Path dir) throws IOException {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < deadline && process.isAlive()) {
            try (Socket socket = new Socket("127.0.0.1", port)) {
                return;
            } catch (IOException notYet) {
                try {
                    Thread.sleep(20);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
        throw new IllegalStateException("Redis did not start: " + Files.readString(dir.resolve("redis.log")));
    }
}
