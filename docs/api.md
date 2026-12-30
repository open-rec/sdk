# API mapping

[OpenRec SDK](../README.md)

| Operation | HTTP path | Java | Go | Python |
|---|---|---|---|---|
| Push items | `/api/push/item` | `pushItems` | `PushItems` | `push_items` |
| Push users | `/api/push/user` | `pushUsers` | `PushUsers` | `push_users` |
| Push events | `/api/push/event` | `pushEvents` | `PushEvents` | `push_events` |
| Legacy item recommend | `/api/recommend` | `recommend` | `Recommend` | `recommend` |
| Item recommend | `/api/recommend/item` | `recommendItems` | `RecommendItems` | `recommend_items` |
| User recommend | `/api/recommend/user` | `recommendUsers` | `RecommendUsers` | `recommend_users` |

Use the typed recommendation methods for new integrations. The endpoint determines
`body.targetType` and overrides `params.targetType` when present. The legacy endpoint targets
items. The clients leave the original request, ID and parameter map unchanged.

Push requests default to `INSERT`. Both `INSERT` and `UPDATE` are upserts.
User/item `DELETE` removes entities by ID. Event deletion depends on deployment mode.
Standalone accepts `EventRequest` / `EventReq` with `cmd=DELETE` and removes the specified
item IDs from the user/scene/event-type Redis sorted set. Historical events remain intact.
Cluster rejects event `DELETE` through the public push API. Streaming support for historical
event tombstones does not make that public operation available. The SDK enum can express
`DELETE`. Check the [response](errors.md) for the selected mode.

Every convenience method generates a request ID. Java also accepts `JsonReq<T>` overloads, Go has
`WithRequest` variants, and Python has `_request` variants or a `request_id=` argument for supplying
a request ID explicitly. The service generates the list's `traceId`.

## Online experiments

1. Request items with `params.placement = "guess"` and omit the manual `ab` route.
   The server selects the runtime. The optional `data.context` contains the list identity
   and, for assigned traffic, the experiment's `ab_id`, `revision` and `group_id`.
2. Keep the user, original item IDs, one-based positions and context with each rendered list.
   Use `context.traceId`, `context.requestId` and `context.scene` on each event. The push
   envelope has its own request ID. If context is absent, skip experiment attribution.
3. Emit `expose` when a card becomes visible and `click` when the user clicks it. Each
   action gets its own `eventId` and Unix time in seconds. For a retry, reuse the entire
   event, including its timestamp. A new recommendation must retain its own list identity.

See the [Java](java.md#experiment-feedback), [Go](go.md#experiment-feedback) and
[Python](python.md#experiment-feedback) examples.
