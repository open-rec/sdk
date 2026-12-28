package openrec

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"strings"
	"testing"
)

func TestClientPathsAndPayloads(t *testing.T) {
	var paths []string
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		paths = append(paths, r.URL.Path)
		if got := r.Header.Get("Content-Type"); got != "application/json; charset=utf-8" {
			t.Errorf("Content-Type = %q", got)
		}
		var envelope struct {
			RequestID string          `json:"requestId"`
			Body      json.RawMessage `json:"body"`
		}
		if err := json.NewDecoder(r.Body).Decode(&envelope); err != nil {
			t.Fatal(err)
		}
		if envelope.RequestID == "" {
			t.Error("requestId is empty")
		}
		if strings.HasPrefix(r.URL.Path, "/api/recommend") {
			_, _ = io.WriteString(w, `{"code":200,"status":true,"msg":"","data":{"results":[{"id":"1","score":1.5}],"detailInfos":[{"id":"1"}]}}`)
			return
		}
		var push struct {
			Cmd PushCmd `json:"cmd"`
		}
		if err := json.Unmarshal(envelope.Body, &push); err != nil {
			t.Fatal(err)
		}
		if push.Cmd != PushInsert {
			t.Errorf("default cmd = %q", push.Cmd)
		}
		_, _ = io.WriteString(w, `{"code":200,"status":true,"msg":"","data":"ok"}`)
	}))
	defer server.Close()

	client := NewClient(server.URL + "/")
	ctx := context.Background()
	if _, err := client.PushItems(ctx, ItemRequest{Data: []Item{{ID: "i1"}}}); err != nil {
		t.Fatal(err)
	}
	if _, err := client.PushUsers(ctx, UserRequest{Data: []User{{ID: "u1"}}}); err != nil {
		t.Fatal(err)
	}
	if _, err := client.PushEvents(ctx, EventRequest{Data: []Event{{UserID: "u1", ItemID: "i1"}}}); err != nil {
		t.Fatal(err)
	}
	legacy, err := client.Recommend(ctx, RecommendRequest{Scene: "s", Size: 3})
	if err != nil {
		t.Fatal(err)
	}
	if legacy.Data == nil || len(legacy.Data.Results) != 1 {
		t.Fatalf("legacy response = %#v", legacy)
	}
	items, err := client.RecommendItems(ctx, RecommendRequest{Scene: "s", Debug: true})
	if err != nil {
		t.Fatal(err)
	}
	if items.Data == nil || len(items.Data.DetailInfos) != 1 {
		t.Fatalf("item response = %#v", items)
	}
	users, err := client.RecommendUsers(ctx, RecommendRequest{Scene: "s"})
	if err != nil {
		t.Fatal(err)
	}
	if users.Data == nil || len(users.Data.DetailInfos) != 1 {
		t.Fatalf("user response = %#v", users)
	}

	want := []string{"/api/push/item", "/api/push/user", "/api/push/event", "/api/recommend", "/api/recommend/item", "/api/recommend/user"}
	if strings.Join(paths, ",") != strings.Join(want, ",") {
		t.Fatalf("paths = %v, want %v", paths, want)
	}
}

func TestExplicitRequestID(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		var request JSONRequest[RecommendRequest]
		if err := json.NewDecoder(r.Body).Decode(&request); err != nil {
			t.Fatal(err)
		}
		if request.RequestID != "trace-42" {
			t.Errorf("requestId = %q", request.RequestID)
		}
		if request.Body.TargetType != TargetItem {
			t.Errorf("targetType = %q", request.Body.TargetType)
		}
		_, _ = io.WriteString(w, `{"code":200,"status":true,"msg":"","data":{"results":[],"detailInfos":null}}`)
	}))
	defer server.Close()

	request := JSONRequest[RecommendRequest]{RequestID: "trace-42", Body: RecommendRequest{}}
	if _, err := NewClient(server.URL).RecommendItemsWithRequest(context.Background(), request); err != nil {
		t.Fatal(err)
	}
}

func TestContentAndEventIdentityContract(t *testing.T) {
	itemJSON, err := json.Marshal(Item{ID: "i1", Subcategory: "science"})
	if err != nil {
		t.Fatal(err)
	}
	var fields map[string]any
	if err := json.Unmarshal(itemJSON, &fields); err != nil {
		t.Fatal(err)
	}
	if fields["subcategory"] != "science" {
		t.Fatalf("item fields = %v", fields)
	}
	var item Item
	if err := json.Unmarshal([]byte(`{"id":"i2","subcategory":"science"}`), &item); err != nil {
		t.Fatal(err)
	}
	if item.Subcategory != "science" {
		t.Fatalf("decoded item = %#v", item)
	}
	eventJSON, err := json.Marshal(Event{EventID: "action-1", TraceID: "trace-1",
		SessionID: "session-1", RequestID: "request-1", Role: "candidate",
		Position: 3, Content: "search text"})
	if err != nil {
		t.Fatal(err)
	}
	fields = nil
	if err := json.Unmarshal(eventJSON, &fields); err != nil {
		t.Fatal(err)
	}
	if fields["eventId"] != "action-1" || fields["traceId"] != "trace-1" ||
		fields["sessionId"] != "session-1" || fields["requestId"] != "request-1" ||
		fields["role"] != "candidate" || fields["position"] != float64(3) ||
		fields["content"] != "search text" {
		t.Fatalf("event fields = %v", fields)
	}
	var event Event
	if err := json.Unmarshal(eventJSON, &event); err != nil {
		t.Fatal(err)
	}
	if event.EventID != "action-1" {
		t.Fatalf("decoded event = %#v", event)
	}
	legacyJSON, err := json.Marshal(Event{UserID: "u1"})
	if err != nil {
		t.Fatal(err)
	}
	if strings.Contains(string(legacyJSON), "eventId") {
		t.Fatalf("legacy event unexpectedly includes eventId: %s", legacyJSON)
	}
}

func TestHTTPError(t *testing.T) {
	for _, status := range []int{400, 429, 503} {
		server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			w.WriteHeader(status)
			_, _ = io.WriteString(w, strings.Repeat("x", 4096))
		}))
		response, err := NewClient(server.URL).PushItems(context.Background(), ItemRequest{})
		server.Close()
		var httpError *HTTPError
		if response != nil || !errors.As(err, &httpError) || httpError.StatusCode != status || len(httpError.ResponseBody) != 1024 {
			t.Fatalf("response = %#v, error = %v", response, err)
		}
	}
}

func TestSharedRecommendContract(t *testing.T) {
	payload, err := os.ReadFile("../testdata/recommend.json")
	if err != nil {
		t.Fatal(err)
	}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { _, _ = w.Write(payload) }))
	defer server.Close()
	client := NewClient(server.URL)
	response, err := client.RecommendItems(context.Background(), RecommendRequest{Debug: true})
	if err != nil {
		t.Fatal(err)
	}
	data := response.Data
	if data.Context == nil || data.Context.TraceID != "list-42" || data.Context.ABID != "0a1b2c3d" ||
		data.Context.GroupID != "B" || data.Context.Revision != 2 {
		t.Fatalf("context = %#v", data.Context)
	}
	if data.RecallDiagnostics[0].CandidateCount != 12 || *data.Results[0].RecallFusionScore != 0.9 || data.Results[0].RankScore != nil || data.DetailInfos[0].ID != "i1" {
		t.Fatalf("data = %#v", data)
	}
	users, err := client.RecommendUsers(context.Background(), RecommendRequest{Debug: true})
	if err != nil || users.Data.RecallDiagnostics[0].CandidateCount != 12 {
		t.Fatalf("users = %#v, error = %v", users, err)
	}
}

func TestDecodeAndTransportErrors(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { _, _ = io.WriteString(w, "not-json") }))
	defer server.Close()
	if _, err := NewClient(server.URL).PushItems(context.Background(), ItemRequest{}); err == nil || !strings.Contains(err.Error(), "decode response") {
		t.Fatalf("error = %v", err)
	}

	client := NewClientWithHTTPClient("http://openrec.test", &http.Client{Transport: roundTripFunc(func(*http.Request) (*http.Response, error) {
		return nil, errors.New("offline")
	})})
	if _, err := client.PushItems(context.Background(), ItemRequest{}); err == nil || !strings.Contains(err.Error(), "send request") {
		t.Fatalf("error = %v", err)
	}
}

type roundTripFunc func(*http.Request) (*http.Response, error)

func (f roundTripFunc) RoundTrip(request *http.Request) (*http.Response, error) { return f(request) }

func TestNullResponseAndBusinessErrors(t *testing.T) {
	for _, payload := range []string{"null", `{"code":400,"status":false,"msg":"bad","data":null}`} {
		client := NewClientWithHTTPClient("http://openrec.test", &http.Client{Transport: roundTripFunc(func(*http.Request) (*http.Response, error) {
			return &http.Response{StatusCode: 200, Body: io.NopCloser(strings.NewReader(payload))}, nil
		})})
		response, err := client.RecommendItems(context.Background(), RecommendRequest{})
		if payload == "null" {
			if err == nil || response != nil {
				t.Fatal("null response must fail")
			}
		} else if err != nil || response.Code != 400 || response.Status || response.Data != nil {
			t.Fatalf("response = %#v, error = %v", response, err)
		}
	}
}
