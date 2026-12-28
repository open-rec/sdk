# Error handling

[OpenRec SDK](../README.md)

All clients report non-2xx HTTP responses as errors and preserve at most 1024 bytes of response detail:

- Java throws `RecClientHttpException`, exposing `getStatusCode()` and at most 1024 bytes from
  `getResponseBody()`. Response bodies are closed on success and failure; HTTP errors do not
  return `null`. Transport failures retain their cause in a `RuntimeException`.
- Go returns a nil response and an `*HTTPError` with `StatusCode` and `ResponseBody`;
  use `errors.As` to inspect it. Transport and JSON failures also return an `error`.
- Python raises `RecClientHttpException` with `status_code` and `response_body`.
  Transport and JSON decoding failures also raise exceptions.

For successful HTTP responses, check the protocol `code` and `status` before reading `data`.
rec-server returns HTTP 503 while the selected recommendation graph is unready. A running process
or successful `/health` response does not imply recommendation availability: deployment automation
must configure representative warmup samples and wait for `/ready`. Push/query APIs remain usable
while recommendation traffic is gated. See the server's
[readiness guide](https://github.com/open-rec/rec-server#recommendation-readiness).

There is no built-in retry policy. Configure retries and timeouts through the language-specific
HTTP client where available.

Java accepts a public `RecClient(String endpoint, OkHttpClient client)` constructor for custom
HTTP timeouts, interceptors, and transports. All clients normalize trailing slashes in endpoints.

**Migration:** Go callers that previously checked only for a nil response must now handle the
returned HTTP error. Python callers that previously checked for `None` must catch
`RecClientHttpException`. Business failures inside HTTP 2xx responses still use `code`/`status`.

Push retries require care: a failed batch may already have delivered some messages.
