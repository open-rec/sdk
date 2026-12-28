# Development

[OpenRec SDK](../README.md)

Java is the reference SDK contract. All three clients consume `testdata/recommend.json` in their
tests to verify diagnostics, nullable scores, typed details, and tolerance of unknown fields.

Formatting is enforced in CI: Java uses Spotless with the Alibaba Eclipse profile; Python uses
Ruff with PEP 8 E/W checks, four-space indentation and a 79-character line limit; Go uses standard
`gofmt` and `go vet`. `.editorconfig` supplies matching editor defaults. With Java 21, Maven,
Go and Ruff on PATH, `make format`, `make format-check`, and `make test` run the common tasks.

Start in the SDK root and run the following sequence.

```shell
# Java: Alibaba-style Eclipse formatter through Spotless on JDK 21
cd java-client
mvn spotless:apply
mvn spotless:check
mvn test

# Go: standard Go formatting, analysis, and tests
cd ../go-client
gofmt -w .
go vet ./...
go test ./...

# Python: PEP 8 linting/formatting and standard-library tests
cd ../python-client
python -m pip install -e ".[dev]"
ruff check .
ruff format .
python -m unittest discover -s tests -v
```

CI checks formatting and runs tests without requiring a live rec-server. For an end-to-end check,
start the standalone example and point a client at `http://localhost:13579`.
