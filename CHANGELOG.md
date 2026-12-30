# Changelog

## 0.2.7 — 2026-12-30

- Check Java, Python and Go clients against shared request and response fixtures for item, user and event operations.
- Reject malformed response envelopes and bound HTTP error details to 1,024 bytes. Preserve the business response on valid HTTP success.
- Build the Java client against rec-proto 0.2.7. Publish the Go module under `go-client/v0.2.7`.

## 0.2.6 — 2026-12-29

- Build the Java SDK against rec-proto 0.2.6 and pin its compatibility tests to the matching rec-server revision.
- Keep the recommendation and feedback contracts unchanged. The Go module tag is `go-client/v0.2.6`.

## 0.2.5 — 2026-12-29

- Expose recommendation context and feedback attribution fields in Java, Go and Python. Retain the original one-based item position and request and trace IDs when sending feedback.
- Use rec-proto 0.2.5 for Java. The Go module tag is `go-client/v0.2.5`.

## 0.2.3 — 2026-12-28

- Align the Java protocol dependency and client package versions with OpenRec v0.2.3. The recommendation API and recall diagnostics remain at contract version 1.
- Build Java with JDK 21 and the matching rec-server protocol. The Go client uses the nested module tag `go-client/v0.2.3`.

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
