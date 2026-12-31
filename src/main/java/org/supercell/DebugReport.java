package org.supercell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class DebugReport {
    private final List<String> decisions = new ArrayList<>();
    private long records;
    private long broadcasts;
    private long ignoredOutdated;
    private long ignoredDuplicate;
    private long elapsedNanos;
    private long corruptedRecords;

    public void recordProcessed() {
        records++;
    }

    public void broadcast(long timestamp, String user, int changedKeys) {
        broadcasts++;
        decisions.add(String.format("BROADCAST user=%s timestamp=%d changedKeys=%d", user, timestamp, changedKeys));
    }

    public void ignoreOutdated(long timestamp, String user, String key) {
        ignoredOutdated++;
        decisions.add(String.format("IGNORE outdated user=%s timestamp=%d key=%s", user, timestamp, key));
    }

    public void ignoreDuplicate(long timestamp, String user, String key) {
        ignoredDuplicate++;
        decisions.add(String.format("IGNORE duplicate user=%s timestamp=%d key=%s", user, timestamp, key));
    }

    public void ignoreNoFriends(long timestamp, String user) {
        decisions.add(String.format("IGNORE no-friends user=%s timestamp=%d", user, timestamp));
    }

    public void recordCorrupted(long lineNumber, Exception exception) {
        corruptedRecords++;
        decisions.add(String.format("SKIP corrupted line=%,d reason=%s",
                lineNumber, exception.getMessage()));
    }

    public void setElapsed(long elapsedNanos) {
        this.elapsedNanos = elapsedNanos;
    }

    public long getRecords() {
        return records;
    }

    public long getBroadcasts() {
        return broadcasts;
    }

    public void print(long inputBytes) {
        double seconds = elapsedNanos / 1_000_000_000d;
        double throughput = seconds == 0 ? 0 : records / seconds;
        double mbps = seconds == 0 ? 0 : (inputBytes / 1_048_576d) / seconds;

        System.out.println("=== Supercell Debug Report ===");
        System.out.printf("Records processed: %,d%n", records);
        System.out.printf("Broadcasts emitted: %,d%n", broadcasts);
        System.out.printf("Outdated updates ignored: %,d%n", ignoredOutdated);
        System.out.printf("Duplicate values ignored: %,d%n", ignoredDuplicate);
        System.out.printf("Corrupted records skipped: %,d%n", corruptedRecords);
        System.out.printf("Runtime: %.3f seconds%n", seconds);
        System.out.printf("Throughput: %,.0f records/second%n", throughput);
        System.out.printf("Input throughput: %.1f MB/second%n", mbps);
        System.out.printf("Input bytes: %,d%n", inputBytes);

        System.out.println("\nDecisions:");
        if (decisions.isEmpty()) {
            System.out.println("  (none)");
        } else {
            int limit = Math.min(decisions.size(), 100);
            for (int i = 0; i < limit; i++) {
                System.out.println("  " + decisions.get(i));
            }
            if (decisions.size() > limit) {
                System.out.printf("  ... and %,d more decisions%n", decisions.size() - limit);
            }
        }
    }
}
