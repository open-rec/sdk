# Go client

[OpenRec SDK](../README.md)

```shell
go get github.com/open-rec/sdk/go-client
```

## Push and recommend

The demo includes `user_0` and `scene_0`. The next list can contain any eligible item in the scene.

```go
package main

import (
    "context"
    "log"
    "time"

    openrec "github.com/open-rec/sdk/go-client"
)

func main() {
    ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
    defer cancel()
    client := openrec.NewClient("http://localhost:13579")

    pushRes, err := client.PushItems(ctx, openrec.ItemRequest{
        Cmd: openrec.PushInsert,
        Data: []openrec.Item{{ID: "item-1", Scene: "scene_0", Status: 1}},
    })
    if err != nil {
        log.Fatal(err)
    }
    if pushRes.Code != openrec.CodeSuccess || !pushRes.Status {
        log.Fatal(pushRes.Msg)
    }

    recRes, err := client.RecommendItems(ctx, openrec.RecommendRequest{
        UserID: "user_0",
        Scene:  "scene_0",
        Type:   "click",
        Size:   10,
    })
    if err != nil {
        log.Fatal(err)
    }
    if recRes.Code != openrec.CodeSuccess || !recRes.Status {
        log.Fatal(recRes.Msg)
    }
    log.Printf("received %d results", len(recRes.Data.Results))
}
```

`NewClientWithHTTPClient` accepts a custom `http.Client` for timeouts, tracing, transports, and
retry policies. Use `PushUsers`, `PushEvents`, or `RecommendUsers` for the corresponding types.

## Experiment feedback

Keep the page returned by `feed`. Pass a unique action ID to `action` on visibility
(`"expose"`) or a real click (`"click"`). Call `send` with a fresh request context and
reuse the event on [retry](api.md#online-experiments).

```go
package main

import (
    "context"
    "fmt"
    "strconv"
    "time"

    openrec "github.com/open-rec/sdk/go-client"
)

var client = openrec.NewClient("http://localhost:13579")

type Page = openrec.RecommendResponse[openrec.Item]

func feed(ctx context.Context, userID string) (*Page, error) {
    res, err := client.RecommendItems(ctx, openrec.RecommendRequest{
        UserID: userID, Scene: "scene_0", Size: 10, Type: "click",
        Params: map[string]any{"placement": "guess"},
    })
    if err != nil {
        return nil, err
    }
    if res.Code != openrec.CodeSuccess || !res.Status {
        return nil, fmt.Errorf("recommendation rejected: %d %s", res.Code, res.Msg)
    }
    return res.Data, nil
}

func action(userID string, page *Page, position int, kind, eventID string) (openrec.Event, error) {
    c := page.Context
    if c == nil || position < 1 || position > len(page.Results) {
        return openrec.Event{}, fmt.Errorf("missing list context or invalid position")
    }
    return openrec.Event{
        EventID: eventID, UserID: userID, IsLogin: true,
        ItemID: page.Results[position-1].ID, Position: position,
        Scene: c.Scene, TraceID: c.TraceID, RequestID: c.RequestID,
        Type: kind, Value: "1", Time: strconv.FormatInt(time.Now().Unix(), 10),
    }, nil
}

func send(ctx context.Context, event openrec.Event) error {
    ack, err := client.PushEvents(ctx, openrec.EventRequest{Data: []openrec.Event{event}})
    if err != nil {
        return err
    }
    if ack.Code != openrec.CodeSuccess || !ack.Status {
        return fmt.Errorf("event rejected: %d %s", ack.Code, ack.Msg)
    }
    return nil
}
```
