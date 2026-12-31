package org.supercell;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class OptimizedProcessor implements AutoCloseable {
    private final Map<String, Map<String, String>> friendships = new HashMap<>();
    private final Map<String, UserState> users = new HashMap<>();
    private final BufferedWriter output;
    private final JsonFactory jsonFactory = new JsonFactory();
    private final DebugReport debugReport;

    public OptimizedProcessor(BufferedWriter output) {
        this(output, null);
    }

    public OptimizedProcessor(BufferedWriter output, DebugReport debugReport) {
        this.output = output;
        this.debugReport = debugReport;
    }

    public static OptimizedProcessor open(Path outputPath) throws IOException {
        return new OptimizedProcessor(Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8));
    }

    public void processFile(Path inputPath) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(inputPath, StandardCharsets.UTF_8)) {
            String line;
            long lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }

                try {
                    processLine(line);
                    if (debugReport != null) {
                        debugReport.recordProcessed();
                    }
                } catch (Exception exception) {
                    if (debugReport != null) {
                        debugReport.recordCorrupted(lineNumber, exception);
                    } else {
                        System.err.printf("Skipping corrupted record at line %,d: %s%n",
                                lineNumber, exception.getMessage());
                    }
                }
            }
        }
        output.flush();
    }

    public void processLine(String line) throws IOException {
        try (JsonParser parser = jsonFactory.createParser(line)) {
            String type = null;
            String user1 = null;
            String user2 = null;
            String user = null;
            long timestamp = Long.MIN_VALUE;
            Map<String, String> values = null;

            while (parser.nextToken() != null) {
                if (parser.currentToken() == JsonToken.FIELD_NAME) {
                    String field = parser.currentName();
                    parser.nextToken();
                    switch (field) {
                        case "type" -> type = parser.getValueAsString();
                        case "user1" -> user1 = parser.getValueAsString();
                        case "user2" -> user2 = parser.getValueAsString();
                        case "user" -> user = parser.getValueAsString();
                        case "timestamp" -> timestamp = parser.getLongValue();
                        case "values" -> values = readStringMap(parser);
                        default -> parser.skipChildren();
                    }
                }
            }

            if (type == null) {
                return;
            }

            switch (type) {
                case "make_friends" -> makeFriends(user1, user2);
                case "del_friends" -> removeFriends(user1, user2);
                case "update" -> {
                    if (user != null && values != null) {
                        processUpdate(user, timestamp, values);
                    }
                }
                default -> { }
            }
        }
    }

    private Map<String, String> readStringMap(JsonParser parser) throws IOException {
        Map<String, String> result = new LinkedHashMap<>();
        if (parser.currentToken() != JsonToken.START_OBJECT) {
            parser.skipChildren();
            return result;
        }

        while (parser.nextToken() != JsonToken.END_OBJECT) {
            if (parser.currentToken() == JsonToken.FIELD_NAME) {
                String key = parser.currentName();
                parser.nextToken();
                result.put(key, parser.getValueAsString());
            }
        }
        return result;
    }

    private void makeFriends(String user1, String user2) {
        if (user1 == null || user2 == null) {
            return;
        }
        addFriend(user1, user2);
        addFriend(user2, user1);
    }

    private void addFriend(String user, String friend) {
        friendships.computeIfAbsent(user, ignored -> new HashMap<>()).put(friend, friend);
    }

    private void removeFriends(String user1, String user2) {
        if (user1 == null || user2 == null) {
            return;
        }
        Map<String, String> first = friendships.get(user1);
        if (first != null) {
            first.remove(user2);
        }
        Map<String, String> second = friendships.get(user2);
        if (second != null) {
            second.remove(user1);
        }
    }

    private void processUpdate(String user, long timestamp, Map<String, String> values) throws IOException {
        UserState state = users.computeIfAbsent(user, ignored -> new UserState());
        Map<String, String> changed = new LinkedHashMap<>();

        for (Map.Entry<String, String> entry : values.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            KeyState existing = state.values.get(key);

            if (existing == null) {
                state.values.put(key, new KeyState(timestamp, value));
                changed.put(key, value);
            } else if (timestamp < existing.timestamp) {
                if (debugReport != null) {
                    debugReport.ignoreOutdated(timestamp, user, key);
                }
            } else if (timestamp == existing.timestamp) {
                if (existing.value.equals(value)) {
                    if (debugReport != null) {
                        debugReport.ignoreDuplicate(timestamp, user, key);
                    }
                } else {
                    existing.value = value;
                    changed.put(key, value);
                }
            } else if (existing.value.equals(value)) {
                existing.timestamp = timestamp;
                if (debugReport != null) {
                    debugReport.ignoreDuplicate(timestamp, user, key);
                }
            } else {
                existing.timestamp = timestamp;
                existing.value = value;
                changed.put(key, value);
            }
        }

        if (changed.isEmpty()) {
            return;
        }

        Map<String, String> friends = friendships.get(user);
        if (friends == null || friends.isEmpty()) {
            if (debugReport != null) {
                debugReport.ignoreNoFriends(timestamp, user);
            }
            return;
        }

        if (debugReport != null) {
            debugReport.broadcast(timestamp, user, changed.size());
        }
        writeBroadcast(user, timestamp, changed, friends.keySet());
    }

    private void writeBroadcast(String user, long timestamp, Map<String, String> changed,
                                Iterable<String> friends) throws IOException {
        output.write('{');
        output.write("\"broadcast\":[");
        boolean firstFriend = true;
        for (String friend : friends) {
            if (!firstFriend) {
                output.write(',');
            }
            writeJsonString(friend);
            firstFriend = false;
        }
        output.write("],\"user\":");
        writeJsonString(user);
        output.write(",\"timestamp\":");
        output.write(Long.toString(timestamp));
        output.write(",\"values\":{");

        boolean firstValue = true;
        for (Map.Entry<String, String> entry : changed.entrySet()) {
            if (!firstValue) {
                output.write(',');
            }
            writeJsonString(entry.getKey());
            output.write(':');
            writeJsonString(entry.getValue());
            firstValue = false;
        }
        output.write("}}\n");
    }

    private void writeJsonString(String value) throws IOException {
        output.write('"');
        if (value != null) {
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                switch (c) {
                    case '"' -> output.write("\\\"");
                    case '\\' -> output.write("\\\\");
                    case '\n' -> output.write("\\n");
                    case '\r' -> output.write("\\r");
                    case '\t' -> output.write("\\t");
                    default -> {
                        if (c < 0x20) {
                            output.write(String.format("\\u%04x", (int) c));
                        } else {
                            output.write(c);
                        }
                    }
                }
            }
        }
        output.write('"');
    }

    public Map<String, Map<String, String>> getFriendships() {
        return friendships;
    }

    @Override
    public void close() throws IOException {
        output.close();
    }

    private static final class UserState {
        private final Map<String, KeyState> values = new HashMap<>();
    }

    private static final class KeyState {
        private long timestamp;
        private String value;

        private KeyState(long timestamp, String value) {
            this.timestamp = timestamp;
            this.value = value;
        }
    }
}
