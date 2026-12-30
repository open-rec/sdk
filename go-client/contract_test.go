package openrec

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"os"
	"reflect"
	"strings"
	"testing"
)

func fixture(t *testing.T, name string) string {
	t.Helper()
	payload, err := os.ReadFile("../testdata/" + name + ".json")
	if err != nil {
		t.Fatal(err)
	}
	return string(payload)
}

func responding(body string, inspect func(*http.Request)) *Client {
	transport := roundTripFunc(func(req *http.Request) (*http.Response, error) {
		if inspect != nil {
			inspect(req)
		}
		return &http.Response{StatusCode: 200, Body: io.NopCloser(strings.NewReader(body))}, nil
	})
	return NewClientWithHTTPClient("http://example.test", &http.Client{Transport: transport})
}

func TestInvalidEnvelopes(t *testing.T) {
	var invalid []string
	if err := json.Unmarshal([]byte(fixture(t, "invalid-response")), &invalid); err != nil {
		t.Fatal(err)
	}
	ctx := context.Background()
	for _, body := range invalid {
		c := responding(body, nil)
		if got, err := c.PushItems(ctx, ItemRequest{}); err == nil || got != nil {
			t.Errorf("accepted invalid push response %q", body)
		}
		if got, err := c.RecommendUsers(ctx, RecommendRequest{}); err == nil || got != nil {
			t.Errorf("accepted invalid recommendation response %q", body)
		}
	}
}

func TestRecommendationRequiresResults(t *testing.T) {
	for _, data := range []string{"null", "{}", `{"results":null}`, `{"results":{}}`} {
		c := responding(`{"code":200,"status":true,"data":`+data+"}", nil)
		if got, err := c.Recommend(context.Background(), RecommendRequest{}); err == nil || got != nil {
			t.Errorf("accepted incomplete recommendation data %s", data)
		}
	}
}

func TestBusinessErrors(t *testing.T) {
	for code, payload := range map[int]string{400: fixture(t, "business-error"), 200: `{"code":200,"status":false}`} {
		c := responding(payload, nil)
		got, err := c.RecommendItems(context.Background(), RecommendRequest{})
		if err != nil || got.Code != code || got.Status || got.Data != nil {
			t.Fatalf("response=%#v, error=%v", got, err)
		}
	}
}

func TestPushContracts(t *testing.T) {
	c := responding(`{"code":200,"status":true,"data":null}`, func(r *http.Request) {
		name := "push-" + strings.TrimPrefix(r.URL.Path, "/api/push/")
		var want, got any
		if err := json.Unmarshal([]byte(fixture(t, name)), &want); err != nil {
			t.Fatal(err)
		}
		if err := json.NewDecoder(r.Body).Decode(&got); err != nil {
			t.Fatal(err)
		}
		if !reflect.DeepEqual(want, got) {
			t.Fatalf("%s: got %#v, want %#v", name, got, want)
		}
	})
	check := func(result *JSONResponse[string], err error) {
		t.Helper()
		if err != nil || !result.Status || result.Data != nil {
			t.Fatalf("response=%#v, error=%v", result, err)
		}
	}
	ctx := context.Background()
	item := Item{ID: "i1", Subcategory: "science", Scene: "home", PubTime: "1710000000", Status: 1}
	user := User{ID: "u1", DeviceID: "d1", Age: 23, Tags: []string{"science"}}
	event := Event{
		EventID: "action-1", UserID: "u1", ItemID: "i1", TraceID: "list-42", RequestID: "request-42",
		Position: 1, Scene: "home", Type: "expose", Time: "1710000010", IsLogin: true,
	}
	check(c.PushItemsWithRequest(ctx, JSONRequest[ItemRequest]{
		RequestID: "push-item", Body: ItemRequest{Data: []Item{item}},
	}))
	check(c.PushUsersWithRequest(ctx, JSONRequest[UserRequest]{
		RequestID: "push-user", Body: UserRequest{Data: []User{user}},
	}))
	check(c.PushEventsWithRequest(ctx, JSONRequest[EventRequest]{
		RequestID: "push-event", Body: EventRequest{Data: []Event{event}},
	}))
}

func TestTypedTargetsAndUserDetails(t *testing.T) {
	ctx := context.Background()
	original := JSONRequest[RecommendRequest]{
		RequestID: "stable",
		Body: RecommendRequest{
			TargetType: "conflict",
			Params:     map[string]any{"targetType": "conflict", "placement": "guess"},
		},
	}
	inspect := func(r *http.Request) {
		target := TargetItem
		if r.URL.Path == recommendUserPath {
			target = TargetUser
		}
		var got JSONRequest[RecommendRequest]
		if err := json.NewDecoder(r.Body).Decode(&got); err != nil {
			t.Fatal(err)
		}
		if got.Body.TargetType != target {
			t.Errorf("%s target=%q", r.URL.Path, got.Body.TargetType)
		}
		if got.RequestID != "stable" || got.Body.Params["targetType"] != target || got.Body.Params["placement"] != "guess" {
			t.Errorf("request=%#v", got)
		}
	}
	c := responding(fixture(t, "recommend-user"), inspect)
	items := responding(fixture(t, "recommend-item"), inspect)
	if _, err := c.RecommendUsersWithRequest(ctx, original); err != nil {
		t.Fatal(err)
	}
	if _, err := items.RecommendWithRequest(ctx, original); err != nil {
		t.Fatal(err)
	}
	if _, err := items.RecommendItemsWithRequest(ctx, original); err != nil {
		t.Fatal(err)
	}
	if original.Body.Params["targetType"] != "conflict" || original.Body.TargetType != "conflict" {
		t.Fatal("modified request")
	}
	plain := responding(fixture(t, "recommend-user"), func(r *http.Request) {
		var got JSONRequest[RecommendRequest]
		if err := json.NewDecoder(r.Body).Decode(&got); err != nil || got.Body.TargetType != TargetUser {
			t.Fatalf("default user request=%#v, err=%v", got, err)
		}
	})
	result, err := plain.RecommendUsers(ctx, RecommendRequest{})
	if err != nil {
		t.Fatal(err)
	}
	d := result.Data
	if d.Context.TargetType != "user" || !d.Context.TimedOut || !d.Context.Degraded ||
		d.DetailInfos[0].DeviceID != "d2" || d.Results[0].RecallScore != nil || *d.Results[0].RankScore != 0 {
		t.Fatalf("unexpected user details: %#v", d)
	}
}

func TestContextCancellationAndDeadline(t *testing.T) {
	canceled, cancel := context.WithCancel(context.Background())
	cancel()
	expired, stop := context.WithTimeout(context.Background(), 0)
	defer stop()
	for _, ctx := range []context.Context{canceled, expired} {
		calls := 0
		transport := roundTripFunc(func(r *http.Request) (*http.Response, error) {
			calls++
			return nil, r.Context().Err()
		})
		c := NewClientWithHTTPClient("http://example.test", &http.Client{Transport: transport})
		if _, err := c.PushEvents(ctx, EventRequest{}); !errors.Is(err, ctx.Err()) || calls != 1 {
			t.Fatalf("err=%v attempts=%d", err, calls)
		}
	}
}
