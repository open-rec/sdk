# Python client

[OpenRec SDK](../README.md)

Install from the SDK checkout:

```shell
python -m pip install ./python-client
```

## Push and recommend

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
        data=[Item(id="item-1", scene="home", status=1)],
    )
)

rec_res = client.recommend_items(
    RecommendRequest(user_id="user-1", scene="home", size=10)
)
if rec_res is not None and rec_res.code == CODE_SUCCESS and rec_res.data is not None:
    print(rec_res.data.results)
```

Use `push_users`, `push_events`, or `recommend_users` for the corresponding types. The Python
runtime has no third-party dependencies; a custom `urllib` opener may be passed to `RecClient`.
