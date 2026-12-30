# OpenRec SDK

[![CI](https://github.com/open-rec/sdk/actions/workflows/ci.yml/badge.svg)](https://github.com/open-rec/sdk/actions/workflows/ci.yml)
![JDK](https://img.shields.io/badge/JDK-21-ED8B00?logo=openjdk&logoColor=white)
![Go](https://img.shields.io/badge/Go-1.20+-00ADD8?logo=go&logoColor=white)
![Python](https://img.shields.io/badge/Python-3.9+-3776AB?logo=python&logoColor=white)

Send batches of users, items and feedback events, then request personalized recommendations
through the [OpenRec HTTP API](https://github.com/open-rec/rec-server#api).
All three clients support typed item and user requests and the legacy item endpoint.
After starting the demo, point your client at `http://127.0.0.1:13579`.

| Client | Runtime | Package |
|---|---|---|
| [java-client](java-client) | JDK 21 | `com.openrec:rec-client:0.2.7` |
| [go-client](go-client) | Go 1.20+ | `github.com/open-rec/sdk/go-client` |
| [python-client](python-client) | Python 3.9+ | distribution `openrec-client`, import `openrec` |

| Guide | What you can do |
|---|---|
| [Java client](docs/java.md) | Install the shared protocol and Maven client, push an item and request a list. |
| [Go client](docs/go.md) | Import the Go module, set deadlines and handle transport errors. |
| [Python client](docs/python.md) | Install the package and call the typed APIs. |
| [API mapping](docs/api.md) | Map operations to HTTP paths and preserve attribution IDs across retries. |
| [Experiment feedback](docs/api.md#online-experiments) | Connect the original recommendation list to exposures and clicks in all three clients. |
| [Error handling](docs/errors.md) | Check protocol and HTTP failures, readiness and retry behavior. |
| [Development](docs/development.md) | Run client tests and formatting checks against shared fixtures. |

## API mapping

See the [method table](docs/api.md) for user, item and event pushes, typed
recommendations and the legacy item endpoint. Keep the original trace, request
and event IDs when [reporting feedback](docs/api.md#online-experiments).

[OpenRec quick start](https://github.com/open-rec/openrec#quick-start) · [Release notes](RELEASE_NOTES.md) · [Changelog](CHANGELOG.md) · [Q&A](https://github.com/open-rec/openrec/discussions/categories/q-a)
