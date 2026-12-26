# sdk v0.2.1

Source release candidate for OpenRec, prepared 2026-12-26.

- Align the Java client, protocol dependency and Python package with OpenRec v0.2.1. The request and diagnostics schemas are unchanged.
- Use named push commands. Omit cmd for INSERT. Null and numeric commands now return HTTP 400 from the server.

Use the matching commits in the OpenRec distribution manifest. For rollback restore the
compatible v0.2.0 component set and its saved state. See [earlier changes](CHANGELOG.md).
