# Error handling

[OpenRec SDK](../README.md)

All clients report non-2xx HTTP responses as errors and preserve at most 1024 bytes of response detail.

- Java throws `RecClientHttpException`, exposing `getStatusCode()` and at most 1024 bytes from
  `getResponseBody()`. Response bodies are closed on success and failure.
  Transport failures retain their cause in a `RuntimeException`.
- Go returns a nil response and an `*HTTPError` with `StatusCode` and `ResponseBody`.
  Use `errors.As` to inspect it. Transport and JSON failures also return an `error`.
- Python raises `RecClientHttpException` with `status_code` and `response_body`.
  Transport and JSON decoding failures also raise exceptions.

## Protocol responses

On HTTP 2xx, the SDK requires one JSON object with a signed 32-bit integer `code` and a
boolean `status`. Unknown fields are ignored. A malformed envelope raises
`JsonSyntaxException` in Java or `ValueError` in Python. Go returns an error and a nil response.

| Response | Meaning |
|---|---|
| `code == 200` and `status == true` on push | Accepted. `data` can be absent or null. |
| `code == 200` and `status == true` on recommend | `data.results` must be an array. An empty array is a valid list. |
| Other codes or `status == false` | Business failure. The SDK returns the response so the caller can inspect `code`, `status` and `msg`. |

## Readiness and retries

rec-server returns HTTP 503 while the selected recommendation graph is unready. A running process
or successful `/health` response does not imply recommendation availability. Configure
representative warmup samples and wait for `/ready`. Push/query APIs remain usable
while recommendation traffic is gated. See the server's
[readiness guide](https://github.com/open-rec/rec-server#recommendation-readiness).

There is no built-in retry policy. Configure retries and timeouts through the language-specific
HTTP client where available.

Java accepts a public `RecClient(String endpoint, OkHttpClient client)` constructor for custom
HTTP timeouts, interceptors, and transports. All clients normalize trailing slashes in endpoints.

A failed push may already have delivered part of the batch. Keep the original
[event IDs and timestamps](api.md#online-experiments) for any retry.
