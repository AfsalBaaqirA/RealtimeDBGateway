# Realtime Update Gateway

A streaming Java service for processing high-volume friendship and timestamped user-update events.

The gateway reads newline-delimited JSON (JSONL), maintains the latest value for each user property, and emits broadcasts when a valid change affects a user's friends.

## What it does

Each input record has an event type:

```json
{"type":"make_friends","user1":"ab","user2":"cd"}
```

```json
{"type":"del_friends","user1":"ab","user2":"cd"}
```

```json
{"type":"update","user":"ab","timestamp":100,"values":{"foo":"bar"}}
```

### Supported cases

- Create or remove a friendship between two users.
- Update one or multiple key/value properties for a user.
- Ignore updates with timestamps older than the latest stored timestamp.
- Ignore duplicate updates that contain the same value.
- Broadcast changed values only to the user's current friends.
- Update state without broadcasting when the user has no friends.
- Skip one corrupted or malformed JSON record and continue processing later records.

### Broadcast format

```json
{"broadcast":["cd"],"user":"ab","timestamp":100,"values":{"foo":"bar"}}
```

## How it works

1. The gateway opens the input file and reads it line-by-line.
2. Jackson Streaming API parses only the current JSON record.
3. Friendships are stored in `HashMap<String, HashMap<String,String>>`.
4. Latest user values are stored per key with their timestamp.
5. An update is accepted only when it is newer than or changes the latest value.
6. A JSON broadcast is written directly to a buffered output stream.
7. Invalid records are skipped with an error report instead of stopping the entire run.

This uses a one-pass design: the gateway does not load the full input file or full result set into memory.

## Handling large datasets

The implementation is designed to scale to **10 million or more records** when the process has enough heap and disk throughput:

- Input and output are streamed.
- Parsing is incremental.
- Friendship and latest-value lookups are average O(1).
- No second pass through the input is required for normal processing.
- Output uses a buffered writer.
- State size depends on active users and properties, not total input record count.

For a JVM heap estimate, start with at least 1–2 GB for 10 million records and increase it if the unique friendship/user/key state is large:

```bash
java -Xms1g -Xmx4g -jar target/realtime-update-gateway-1.0-SNAPSHOT.jar input.jsonl output.jsonl
```

### Recommended deployment configuration

- Use an SSD for input and output files.
- Keep input and output on separate disks when possible.
- Disable debug mode for maximum throughput.
- Use a generated or prevalidated JSONL input for batch workloads.
- Monitor heap usage if the number of unique users or properties is very large.

If physical memory is exhausted, this implementation can move to bounded external sorting or partitioned processing in a future version. It is not intended to keep every historical update in memory.

## Corrupted-record behavior

A single bad record does not stop processing.

Examples of recoverable errors:

- malformed JSON syntax
- missing `type`, `user`, or timestamp fields
- invalid timestamp type
- missing or invalid `values` object
- empty input fields

Normal mode prints an error for each skipped record and continues:

```text
Skipping corrupted record at line 421: Unexpected end-of-input
```

Debug mode keeps the line number and reason in the report:

```text
Corrupted records skipped: 1
SKIP corrupted line=421 reason=Unexpected end-of-input
```

Valid records before and after the corrupted record continue to affect state normally.

## Requirements

- Java 19 or newer
- Maven 3.9+

## Build

```bash
cd RealtimeUpdateGateway
mvn clean package
```

The executable JAR is created at:

```text
target/realtime-update-gateway-1.0-SNAPSHOT.jar
```

## Run

Process an input file and write broadcasts:

```bash
java -jar target/realtime-update-gateway-1.0-SNAPSHOT.jar input.jsonl output.jsonl
```

## Generate synthetic data

```bash
java -jar target/realtime-update-gateway-1.0-SNAPSHOT.jar --generate 10000000
```

This creates `synthetic-input.jsonl`.

## Benchmark

```bash
java -Xms1g -Xmx4g -jar target/realtime-update-gateway-1.0-SNAPSHOT.jar --benchmark 10000000
```

This creates `benchmark-input.jsonl` and `benchmark-output.jsonl`, then processes the complete file.

## Debug report

```bash
java -jar target/realtime-update-gateway-1.0-SNAPSHOT.jar --debug input.jsonl [output.jsonl]
```

If the output path is omitted, it writes to `debug-output.jsonl`.

The report includes:

- records processed
- broadcasts emitted
- outdated updates ignored
- duplicate values ignored
- corrupted records skipped
- runtime and throughput
- input MB/second
- representative update decisions

## Benchmark reference

A one-million synthetic benchmark previously measured:

- 910,000 records processed
- 90,000 broadcasts emitted
- 800,000 duplicate values ignored
- 1.923 seconds in normal mode
- approximately 473,000 records/second
- approximately 44 MB/second

Actual 10-million-record performance depends on machine CPU, disk speed, unique user counts, friendship density, and JVM heap configuration.

## Tests

```bash
mvn test
```

The integration test verifies friendship updates, outdated timestamps, duplicates, and removal of friendships.
