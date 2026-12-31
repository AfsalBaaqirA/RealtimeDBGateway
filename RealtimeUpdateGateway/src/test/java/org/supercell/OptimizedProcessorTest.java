package org.supercell;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class OptimizedProcessorTest {
    @Test
    void processesOutOfOrderDuplicateUpdatesAndFriendChanges() throws Exception {
        Path input = Files.createTempFile("supercell-input", ".jsonl");
        Path output = Files.createTempFile("supercell-output", ".jsonl");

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
}
