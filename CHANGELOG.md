# Changelog

## 0.2.2 — 2026-12-27

- Align the Java protocol dependency and Python client package with OpenRec v0.2.2. The public recommendation API and diagnostics schema remain compatible with v0.2.1.
- Use `go get github.com/open-rec/sdk/go-client@v0.2.2` for the Go module. Build the Java client with JDK 21 and the pinned rec-server protocol.

## 0.2.1 — 2026-12-26

- Align the Java client, protocol dependency and Python package with OpenRec v0.2.1. The request and diagnostics schemas are unchanged.
- Use named push commands. Omit cmd for INSERT. Null and numeric commands now return HTTP 400 from the server.
- Install the Go client with `go get github.com/open-rec/sdk/go-client@v0.2.1`. Python 3.9 remains the minimum supported Python version.

## 0.2.0 — 2026-10-18

- Align Go/Python recommendation diagnostics and HTTP errors with Java (HTTP failures now raise/return errors instead of empty responses).
- Tolerate unknown Python response fields; reject null Go response envelopes.
- Expose Java HTTP configuration, normalize endpoint slashes, and update IDE language level to Java 21.
- Enforce Alibaba Java, PEP 8 Python, and gofmt formatting with shared contract fixtures.

## 0.1.0 — 2026-10-05

First coordinated release. See [release notes](https://github.com/open-rec/sdk/blob/v0.1.0/RELEASE_NOTES.md) for features, compatibility and known limitations.
