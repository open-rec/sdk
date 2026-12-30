# Python client

[OpenRec SDK](../README.md)

Install from the SDK checkout:

```shell
python -m pip install ./python-client
```

## Push and recommend

The demo includes `user_0` and `scene_0`. The next list can contain any eligible item in the scene.

```python
from openrec import (
    CODE_SUCCESS,
    Item,
    ItemRequest,
    PushCmd,
    RecClient,
    RecommendRequest,
)

client = RecClient("http://localhost:13579", timeout=5)

push_res = client.push_items(
    ItemRequest(
        cmd=PushCmd.INSERT,
        data=[Item(id="item-1", scene="scene_0", status=1)],
    )
)
if push_res.code != CODE_SUCCESS or not push_res.status:
    raise RuntimeError(push_res.msg)

rec_res = client.recommend_items(
    RecommendRequest(user_id="user_0", scene="scene_0", type="click", size=10)
)
if rec_res.code != CODE_SUCCESS or not rec_res.status:
    raise RuntimeError(rec_res.msg)
print(len(rec_res.data.results))
```

Use `push_users`, `push_events`, or `recommend_users` for the corresponding types. The Python
runtime has no third-party dependencies. You can pass a custom `urllib` opener to `RecClient`.

## Experiment feedback

Keep the returned list with its rendered cards. Call `action` on visibility (`"expose"`)
or a real click (`"click"`), then call `send` with that event. Reuse the same event on
[retry](api.md#online-experiments).

```python
from time import time
from uuid import uuid4

from openrec import (
    CODE_SUCCESS, Event, EventRequest, RecClient, RecommendRequest,
)

client = RecClient("http://localhost:13579", timeout=5)


def feed(user_id):
    res = client.recommend_items(RecommendRequest(
        scene="scene_0", user_id=user_id, size=10, type="click",
        params={"placement": "guess"},
    ))
    if res.code != CODE_SUCCESS or not res.status:
        raise RuntimeError(res.msg)
    return res.data


def action(user_id, page, position, kind):
    ctx = page.context
    if ctx is None or not 1 <= position <= len(page.results):
        raise ValueError("Missing list context or invalid position")
    return Event(
        event_id=str(uuid4()), user_id=user_id, is_login=True,
        item_id=page.results[position - 1].id, position=position,
        scene=ctx.scene, trace_id=ctx.trace_id, request_id=ctx.request_id,
        type=kind, value="1", time=str(int(time())),
    )


def send(event):
    ack = client.push_events(EventRequest(data=[event]))
    if ack.code != CODE_SUCCESS or not ack.status:
        raise RuntimeError(ack.msg)
```
