# OpenRec SDK v0.2.7

- Check Java, Python and Go clients against shared request and response fixtures for item, user and event operations.
- Reject malformed response envelopes and bound HTTP error details to 1,024 bytes. Preserve the business response on valid HTTP success.
- Build the Java client against rec-proto 0.2.7. Publish the Go module under `go-client/v0.2.7`.

## Upgrade and rollback

Update Java protocol and client dependencies together. Clients expect a
JSON object with an integer `code` and a boolean `status`. Check the HTTP
status and business result separately. Preserve event IDs and timestamps when
retrying feedback.

The server request paths remain compatible. Roll back by restoring the previous
client dependencies. This release provides source archives for local builds.
