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

New integrations should use the typed item or user recommendation methods. The legacy endpoint is
kept for compatibility. Push requests default to `INSERT`; `INSERT` and `UPDATE` are upserts.
User/item `DELETE` removes entities by ID. Event deletion differs by deployment mode:
standalone accepts `EventRequest` / `EventReq` with `cmd=DELETE` and removes the specified
item IDs from the user/scene/event-type Redis sorted set. This is serving-state cleanup, not
deleting individual historical events by event ID, and it does not clear an entire event set.
Cluster rejects event `DELETE` through the public push API. Streaming support for historical
event tombstones does not make that public operation available. The SDK enum can express
`DELETE`; callers must respect the selected mode and check the response.

Every convenience method generates a request ID. Java also accepts `JsonReq<T>` overloads, Go has
`WithRequest` variants, and Python has `_request` variants or a `request_id=` argument for supplying
a trace ID explicitly.

## Online experiments

For online experiments, set `params.placement` to `guess` on item requests and omit the manual
`ab` route. Java, Go and Python decode the optional recommendation `context`. Keep its `traceId`
and `requestId` with each rendered card. Pass both IDs, the original one-based `position` and an
independent `eventId` on each exposure and click. Retry an action with the same event ID.
