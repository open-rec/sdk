# sdk v0.2.1

Released on 2026-12-26 as part of the OpenRec v0.2.1 source distribution.

- Align the Java client, protocol dependency and Python package with OpenRec v0.2.1. The request and diagnostics schemas are unchanged.
- Use named push commands. Omit cmd for INSERT. Null and numeric commands now return HTTP 400 from the server.
- Install the Go client with `go get github.com/open-rec/sdk/go-client@v0.2.1`. Python 3.9 remains the minimum supported Python version.

Use the commits in the [OpenRec v0.2.1 manifest](https://github.com/open-rec/openrec/blob/v0.2.1/release/openrec.json).
To roll back, restore the compatible v0.2.0 component set and its saved state.
See the [changelog](https://github.com/open-rec/sdk/blob/v0.2.1/CHANGELOG.md).
