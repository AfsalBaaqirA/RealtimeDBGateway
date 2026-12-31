package org.supercell;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Benchmark {
    private Benchmark() { }

    public static void generate(long count, Path output) throws Exception {
        long start = System.nanoTime();
        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
            for (long i = 0; i < count; i++) {
                long user = i % 100_000;

                if (i < 100_000) {
                    if (i % 10 == 0) {
                        writer.write("{\"type\":\"make_friends\",\"user1\":\"user-");
                        writer.write(Long.toString(user));
                        writer.write("\",\"user2\":\"friend-");
                        writer.write(Long.toString((user + 1) % 100_000));
                        writer.write("\"}\n");
                    }
                    continue;
                }

                writer.write("{\"type\":\"update\",\"user\":\"user-");
                writer.write(Long.toString(user));
                writer.write("\",\"timestamp\":");
                writer.write(Long.toString(i));
                writer.write(",\"values\":{\"score\":\"");
                writer.write(Long.toString((i % 7) + 1));
                writer.write("\",\"status\":\"online\"}}\n");
            }
        }

        double seconds = (System.nanoTime() - start) / 1_000_000_000d;
        System.out.printf("Generated %,d synthetic records in %.3fs -> %s%n", count, seconds, output);
    }

    public static void run(long count) throws Exception {
        Path input = Path.of("benchmark-input.jsonl");
        Path output = Path.of("benchmark-output.jsonl");
        generate(count, input);
        Main.process(input, output, false);
    }
}
