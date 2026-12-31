package org.supercell;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Main {
    public static void main(String[] args) throws Exception {
        if (args.length == 2 && "--generate".equals(args[0])) {
            long count = Long.parseLong(args[1]);
            Benchmark.generate(count, Path.of("synthetic-input.jsonl"));
            return;
        }

        if (args.length == 2 && "--benchmark".equals(args[0])) {
            long count = Long.parseLong(args[1]);
            Benchmark.run(count);
            return;
        }

        if (args.length == 2 && "--debug".equals(args[0])) {
            Path input = Path.of(args[1]);
            debugProcess(input, Path.of("debug-output.jsonl"));
            return;
        }

        if (args.length == 3 && "--debug".equals(args[0])) {
            debugProcess(Path.of(args[1]), Path.of(args[2]));
            return;
        }

        if (args.length == 2) {
            process(Path.of(args[0]), Path.of(args[1]), false);
            return;
        }

        System.out.println("Usage:");
        System.out.println("  java -jar optimized-solution.jar input.jsonl output.jsonl");
        System.out.println("  java -jar optimized-solution.jar --generate 1000000");
        System.out.println("  java -jar optimized-solution.jar --benchmark 1000000");
        System.out.println("  java -jar optimized-solution.jar --debug input.jsonl [output.jsonl]");
    }

    public static void debugProcess(Path input, Path output) throws Exception {
        long start = System.nanoTime();
        DebugReport report = new DebugReport();
        long inputBytes = Files.size(input);

        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             OptimizedProcessor processor = new OptimizedProcessor(writer, report)) {
            processor.processFile(input);
        }

        report.setElapsed(System.nanoTime() - start);
        report.print(inputBytes);
        System.out.println("Output: " + output.toAbsolutePath());
    }

    public static Stats process(Path input, Path output, boolean silent) throws Exception {
        long start = System.nanoTime();
        long inputBytes = Files.size(input);
        long lines;

        try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
             OptimizedProcessor processor = new OptimizedProcessor(writer)) {
            processor.processFile(input);
            lines = countLines(input);
        }

        long elapsedNanos = System.nanoTime() - start;
        Stats stats = new Stats(lines, inputBytes, elapsedNanos);
        if (!silent) {
            System.out.println(stats);
        }
        return stats;
    }

    private static long countLines(Path input) throws Exception {
        try (var reader = Files.newBufferedReader(input, StandardCharsets.UTF_8)) {
            long count = 0;
            while (reader.readLine() != null) {
                count++;
            }
            return count;
        }
    }

    public record Stats(long records, long inputBytes, long elapsedNanos) {
        public double seconds() {
            return elapsedNanos / 1_000_000_000d;
        }

        public double throughput() {
            return seconds() == 0 ? 0 : records / seconds();
        }

        public double mbPerSecond() {
            return seconds() == 0 ? 0 : (inputBytes / 1_048_576d) / seconds();
        }

        @Override
        public String toString() {
            return String.format("Processed %,d records in %.3fs (%,.0f records/s, %.1f MB/s)",
                    records, seconds(), throughput(), mbPerSecond());
        }
    }
}
