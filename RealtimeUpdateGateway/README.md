# Realtime Update Gateway

A high-throughput Java gateway for streaming friendship and timestamped user-update events.

Designed for line-delimited JSON workloads up to and beyond one million records.

## Highlights

- Jackson streaming parser instead of loading or creating a large object graph
- `HashMap` friendship lookups
- O(1) latest state lookup per user/key
- Timestamp and duplicate-value filtering
- Buffered output for fewer file writes
- Synthetic benchmark generator
- Single-pass processing
- Optional `--debug` correctness and runtime report

## Build

```bash
mvn clean package
```

## Process a file

```bash
java -jar target/realtime-update-gateway-1.0-SNAPSHOT.jar input.jsonl output.jsonl
```

## Generate synthetic records

```bash
java -jar target/realtime-update-gateway-1.0-SNAPSHOT.jar --generate 1000000
```

This creates `synthetic-input.jsonl`.

## Run an end-to-end benchmark

```bash
java -jar target/realtime-update-gateway-1.0-SNAPSHOT.jar --benchmark 1000000
```

This creates `benchmark-input.jsonl` and `benchmark-output.jsonl`, then processes the complete file.

## Debug correctness and runtime

```bash
java -jar target/realtime-update-gateway-1.0-SNAPSHOT.jar --debug input.jsonl [output.jsonl]
```

If the output path is omitted, it is written to `debug-output.jsonl`.

The debug report prints:

- number of records processed
- broadcasts emitted
- outdated updates ignored
- duplicate values ignored
- runtime and records/second
- input MB/second
- representative update decisions

One-million-record benchmark result on the supplied test machine:

- 910,000 processed records
- 90,000 broadcasts emitted
- 800,000 duplicate values ignored
- 1.923 seconds in normal mode
- 473,201 records/second
- 44.0 MB/second
