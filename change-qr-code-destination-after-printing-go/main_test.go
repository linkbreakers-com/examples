package main

import (
	"context"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync"
	"testing"
	"time"

	linkbreakers "github.com/linkbreakers-com/linkbreakers-go"
)

func redirectStep(id, destination string) linkbreakers.WorkflowStep {
	r := linkbreakers.NewClientRedirectPayload()
	r.SetDestination(destination)
	p := linkbreakers.NewWorkflowStepPayload()
	p.SetClientRedirect(*r)
	s := linkbreakers.WorkflowStep{}
	s.SetId(id)
	s.SetPayload(*p)
	return s
}

func TestPickStep(t *testing.T) {
	one := []linkbreakers.WorkflowStep{redirectStep("a", "https://example.com/a")}
	two := append(one, redirectStep("b", "https://example.com/b"))

	if s, err := pickStep(one, ""); err != nil || s.GetId() != "a" {
		t.Fatalf("one step: got %q, %v", s.GetId(), err)
	}
	if _, err := pickStep(nil, ""); err == nil || !strings.Contains(err.Error(), "no redirect step") {
		t.Fatalf("no step: got %v", err)
	}
	if _, err := pickStep(two, ""); err == nil || !strings.Contains(err.Error(), "-step b") {
		t.Fatalf("two steps without -step: want both listed, got %v", err)
	}
	if s, err := pickStep(two, "b"); err != nil || s.GetId() != "b" {
		t.Fatalf("-step b: got %q, %v", s.GetId(), err)
	}
	if _, err := pickStep(two, "c"); err == nil {
		t.Fatal("-step c: want an error")
	}
}

func TestCheckURL(t *testing.T) {
	for _, bad := range []string{"not-a-url", "ftp://example.com", "https://"} {
		if checkURL(bad) == nil {
			t.Errorf("%q: want an error", bad)
		}
	}
	if err := checkURL("https://example.com/menu/dinner"); err != nil {
		t.Error(err)
	}
}

// Runs change against a mocked API, with the real SDK on top: the redirect
// step is found among the workflow's steps, updated with its conversion
// tracking kept, and the short link is checked until it serves the new URL.
func TestChange(t *testing.T) {
	pollInterval = time.Millisecond
	var (
		mu      sync.Mutex
		current = "https://example.com/menu/lunch"
		patched map[string]any
		stale   = 2 // the short link serves the old URL twice, like a cache catching up
	)
	mux := http.NewServeMux()
	var server *httptest.Server
	mux.HandleFunc("GET /v1/links/L1/workflow-steps", func(w http.ResponseWriter, r *http.Request) {
		json.NewEncoder(w).Encode(map[string]any{"workflowSteps": []any{
			map[string]any{"id": "entry", "kind": "KIND_ENTRY", "payload": map[string]any{"linkVisit": map[string]any{}}},
			map[string]any{"id": "S1", "kind": "KIND_EXIT", "payload": map[string]any{"clientRedirect": map[string]any{"destination": current, "conversionTracking": true}}},
		}})
	})
	mux.HandleFunc("PATCH /v1/links/L1/workflow-steps/S1", func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		json.Unmarshal(body, &patched)
		mu.Lock()
		current = patched["payload"].(map[string]any)["clientRedirect"].(map[string]any)["destination"].(string)
		mu.Unlock()
		w.Write([]byte(`{"workflowStep":{"id":"S1"}}`))
	})
	mux.HandleFunc("GET /v1/links/L1", func(w http.ResponseWriter, r *http.Request) {
		json.NewEncoder(w).Encode(map[string]any{"link": map[string]any{"id": "L1", "entrypoint": server.URL + "/abc"}})
	})
	mux.HandleFunc("GET /abc", func(w http.ResponseWriter, r *http.Request) {
		mu.Lock()
		defer mu.Unlock()
		to := current
		if stale > 0 {
			stale--
			to = "https://example.com/menu/lunch"
		}
		http.Redirect(w, r, to+"?lbsrc=qrcode", http.StatusSeeOther)
	})
	server = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		mux.ServeHTTP(w, r)
	}))
	defer server.Close()

	ctx := context.WithValue(context.Background(), linkbreakers.ContextAccessToken, "test")
	if err := newClient(server.URL).change(ctx, "L1", "", "https://example.com/menu/dinner"); err != nil {
		t.Fatal(err)
	}
	redirect := patched["payload"].(map[string]any)["clientRedirect"].(map[string]any)
	if redirect["destination"] != "https://example.com/menu/dinner" || redirect["conversionTracking"] != true {
		t.Fatalf("PATCH body: got %v", redirect)
	}
	if stale != 0 {
		t.Fatalf("verify stopped before the short link served the new URL")
	}
}
