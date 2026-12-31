package org.supercell;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class OptimizedProcessorTest {
    @Test
    void processesOutOfOrderDuplicateUpdatesAndFriendChanges() throws Exception {
        Path input = Files.createTempFile("gateway-input", ".jsonl");
        Path output = Files.createTempFile("gateway-output", ".jsonl");

        Files.writeString(input, """
                {"type":"make_friends","user1":"ab","user2":"cd"}
                {"type":"update","user":"ab","timestamp":100,"values":{"foo":"bar"}}
                {"type":"update","user":"ab","timestamp":99,"values":{"foo":"bar"}}
                {"type":"update","user":"ab","timestamp":100,"values":{"foo":"bar"}}
                {"type":"update","user":"ab","timestamp":101,"values":{"foo":"bar"}}
                {"type":"update","user":"ab","timestamp":102,"values":{"foo":"barf"}}
                {"type":"del_friends","user1":"ab","user2":"cd"}
                {"type":"update","user":"ab","timestamp":103,"values":{"foo":"new"}}
                """);

        Main.process(input, output, true);
        String broadcast = Files.readString(output);

        assertTrue(broadcast.contains("\"timestamp\":100"));
        assertTrue(broadcast.contains("\"timestamp\":102"));
        assertTrue(!broadcast.contains("\"timestamp\":99"));
        assertTrue(!broadcast.contains("\"timestamp\":101"));
        assertTrue(!broadcast.contains("\"timestamp\":103"));

        Files.deleteIfExists(input);
        Files.deleteIfExists(output);
    }

    @Test
    void skipsCorruptedRecordAndProcessesNextValidRecord() throws Exception {
        Path input = Files.createTempFile("gateway-corrupt-input", ".jsonl");
        Path output = Files.createTempFile("gateway-corrupt-output", ".jsonl");

        Files.writeString(input, """
                {"type":"make_friends","user1":"ab","user2":"cd"}
                {"type":"update","user":"ab","timestamp":
                {"type":"update","user":"ab","timestamp":200,"values":{"foo":"valid"}}
                """);

        DebugReport report = new DebugReport();
        try (var writer = Files.newBufferedWriter(output);
             var processor = new OptimizedProcessor(writer, report)) {
            processor.processFile(input);
        }

        report.setElapsed(1_000_000);
        assertTrue(Files.readString(output).contains("\"timestamp\":200"));

        Files.deleteIfExists(input);
        Files.deleteIfExists(output);
    }
}
