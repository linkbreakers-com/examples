// Change where a printed dynamic QR code goes, with the Linkbreakers Go SDK.
//
//	go run . create -name "Lunch menu" https://example.com/lunch   # a link, its QR code as SVG
//	go run . change <link-id> https://example.com/dinner          # same printed code, new destination
//	go run . delete <link-id>
package main

import (
	"context"
	"errors"
	"flag"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"os/signal"
	"strings"
	"time"

	"github.com/joho/godotenv"
	linkbreakers "github.com/linkbreakers-com/linkbreakers-go"
)

const usage = `Usage:
  go run . create [-name "Lunch menu"] <destination-url>
  go run . change [-step <redirect-step-id>] <link-id> <new-destination-url>
  go run . delete <link-id>`

// Variables so the tests do not have to wait.
var (
	pollInterval = time.Second
	pollAttempts = 30
)

type client struct {
	links *linkbreakers.LinksAPIService
	steps *linkbreakers.WorkflowStepsAPIService
	http  *http.Client
}

func newClient(serverURL string) client {
	cfg := linkbreakers.NewConfiguration()
	cfg.Servers = linkbreakers.ServerConfigurations{{URL: serverURL}}
	cfg.HTTPClient = &http.Client{Timeout: 60 * time.Second}
	api := linkbreakers.NewAPIClient(cfg)
	return client{links: api.LinksAPI, steps: api.WorkflowStepsAPI, http: cfg.HTTPClient}
}

func checkURL(raw string) error {
	u, err := url.Parse(raw)
	if err != nil || (u.Scheme != "https" && u.Scheme != "http") || u.Host == "" {
		return fmt.Errorf("%q is not an http(s) URL", raw)
	}
	return nil
}

// create makes a link with a QR code and saves the code as <shortlink>.svg.
func (c client) create(ctx context.Context, name, destination string) error {
	req := linkbreakers.NewCreateLinkRequest(destination)
	req.SetName(name)
	req.SetTags([]string{"change-destination-example"})
	res, _, err := c.links.LinksServiceCreate(ctx).CreateLinkRequest(*req).Execute()
	if err != nil {
		return err
	}
	link := res.GetLink()

	// The QR image is drawn in the background right after the call.
	var signed string
	for range pollAttempts {
		got, _, err := c.links.LinksServiceGet(ctx, link.GetId()).Include([]string{"qrcodeSignedUrl"}).Execute()
		if err != nil {
			return err
		}
		l := got.GetLink()
		if signed = l.GetQrcodeSignedUrl(); signed != "" {
			break
		}
		time.Sleep(pollInterval)
	}
	if signed == "" {
		return fmt.Errorf("link %s created, but its QR code was not ready in time; run create again or fetch it later", link.GetId())
	}
	file := link.GetShortlink() + ".svg"
	if err := c.download(ctx, signed, file); err != nil {
		return err
	}

	fmt.Printf("Link id:     %s\nShort link:  %s\nQR code:     %s\nDestination: %s\n\nPrint the code, then send it elsewhere with:\n  go run . change %s <new-destination-url>\n",
		link.GetId(), link.GetEntrypoint(), file, destination, link.GetId())
	return nil
}

func (c client) download(ctx context.Context, from, to string) error {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, from, nil)
	if err != nil {
		return err
	}
	res, err := c.http.Do(req)
	if err != nil {
		return err
	}
	defer res.Body.Close()
	if res.StatusCode != http.StatusOK {
		return fmt.Errorf("downloading the QR code: %s", res.Status)
	}
	f, err := os.Create(to)
	if err != nil {
		return err
	}
	if _, err := io.Copy(f, res.Body); err != nil {
		f.Close()
		return err
	}
	return f.Close()
}

// redirectSteps returns the workflow's redirect steps. A link made with only a
// destination has exactly one; a workflow that routes by country, device or
// language has one per route, and some workflows end on a page instead.
func (c client) redirectSteps(ctx context.Context, linkID string) ([]linkbreakers.WorkflowStep, error) {
	var found []linkbreakers.WorkflowStep
	token := ""
	for {
		req := c.steps.WorkflowStepsServiceList(ctx, linkID).PageSize(100)
		if token != "" {
			req = req.PageToken(token)
		}
		res, _, err := req.Execute()
		if err != nil {
			return nil, err
		}
		for _, s := range res.GetWorkflowSteps() {
			if s.Payload != nil && s.Payload.ClientRedirect != nil {
				found = append(found, s)
			}
		}
		if token = res.GetNextPageToken(); token == "" {
			return found, nil
		}
	}
}

func pickStep(steps []linkbreakers.WorkflowStep, stepID string) (linkbreakers.WorkflowStep, error) {
	if stepID != "" {
		for _, s := range steps {
			if s.GetId() == stepID {
				return s, nil
			}
		}
		return linkbreakers.WorkflowStep{}, fmt.Errorf("step %s is not a redirect step of this link", stepID)
	}
	switch len(steps) {
	case 1:
		return steps[0], nil
	case 0:
		return linkbreakers.WorkflowStep{}, errors.New("this link's workflow has no redirect step: it ends on a page (a form, a contact card, a message), so there is no destination URL to change")
	}
	var b strings.Builder
	fmt.Fprintf(&b, "this link's workflow has %d redirect steps (one per route). Pass -step with the one to change:\n", len(steps))
	for _, s := range steps {
		fmt.Fprintf(&b, "  -step %s   now %s\n", s.GetId(), s.Payload.ClientRedirect.GetDestination())
	}
	return linkbreakers.WorkflowStep{}, errors.New(strings.TrimRight(b.String(), "\n"))
}

// change points the link's redirect step at a new URL, then opens the short
// link the way a phone does until it redirects there.
func (c client) change(ctx context.Context, linkID, stepID, destination string) error {
	steps, err := c.redirectSteps(ctx, linkID)
	if err != nil {
		return err
	}
	step, err := pickStep(steps, stepID)
	if err != nil {
		return err
	}
	old := step.Payload.ClientRedirect

	redirect := linkbreakers.NewClientRedirectPayload()
	redirect.SetDestination(destination)
	// The payload is replaced as a whole, so keep the step's other setting.
	redirect.SetConversionTracking(old.GetConversionTracking())
	payload := linkbreakers.NewWorkflowStepPayload()
	payload.SetClientRedirect(*redirect)
	body := linkbreakers.NewWorkflowStepsServiceUpdateBody()
	body.SetPayload(*payload)
	if _, _, err := c.steps.WorkflowStepsServiceUpdate(ctx, linkID, step.GetId()).WorkflowStepsServiceUpdateBody(*body).Execute(); err != nil {
		return err
	}
	fmt.Printf("Redirect step %s\n  was  %s\n  now  %s\n", step.GetId(), old.GetDestination(), destination)

	got, _, err := c.links.LinksServiceGet(ctx, linkID).Execute()
	if err != nil {
		return err
	}
	link := got.GetLink()
	return c.verify(ctx, link.GetEntrypoint(), destination)
}

// verify requests the short link without following the redirect, as a scan
// would, until the Location header is the new destination. The update reaches
// every server within seconds. Each request is recorded as a visit.
func (c client) verify(ctx context.Context, shortLink, destination string) error {
	noFollow := &http.Client{
		Timeout:       15 * time.Second,
		CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse },
	}
	start := time.Now()
	var last string
	for range pollAttempts {
		req, err := http.NewRequestWithContext(ctx, http.MethodGet, shortLink, nil)
		if err != nil {
			return err
		}
		req.Header.Set("User-Agent", "linkbreakers-examples/change-qr-code-destination-after-printing-go")
		res, err := noFollow.Do(req)
		if err != nil {
			return err
		}
		res.Body.Close()
		last = res.Header.Get("Location")
		if strings.HasPrefix(last, destination) {
			fmt.Printf("Checked: %s now redirects to %s (%s after the update)\n", shortLink, last, time.Since(start).Round(100*time.Millisecond))
			return nil
		}
		time.Sleep(pollInterval)
	}
	return fmt.Errorf("the step was updated, but %s still redirects to %q after %d tries", shortLink, last, pollAttempts)
}

func run(ctx context.Context, args []string) error {
	if len(args) == 0 {
		return errors.New(usage)
	}
	_ = godotenv.Load()
	token := os.Getenv("LINKBREAKERS_TOKEN")
	if token == "" {
		return errors.New("LINKBREAKERS_TOKEN is not set. Copy .env.example to .env and add your workspace token.")
	}
	ctx = context.WithValue(ctx, linkbreakers.ContextAccessToken, token)
	c := newClient("https://api.linkbreakers.com")

	fs := flag.NewFlagSet(args[0], flag.ContinueOnError)
	switch args[0] {
	case "create":
		name := fs.String("name", "Dynamic QR code", "name shown in the dashboard")
		if err := fs.Parse(args[1:]); err != nil {
			return err
		}
		if fs.NArg() != 1 {
			return errors.New(usage)
		}
		if err := checkURL(fs.Arg(0)); err != nil {
			return err
		}
		return c.create(ctx, *name, fs.Arg(0))
	case "change":
		step := fs.String("step", "", "redirect step to change, when the workflow has several")
		if err := fs.Parse(args[1:]); err != nil {
			return err
		}
		if fs.NArg() != 2 {
			return errors.New(usage)
		}
		if err := checkURL(fs.Arg(1)); err != nil {
			return err
		}
		return c.change(ctx, fs.Arg(0), *step, fs.Arg(1))
	case "delete":
		if len(args) != 2 {
			return errors.New(usage)
		}
		if _, _, err := c.links.LinksServiceDelete(ctx, args[1]).Execute(); err != nil {
			return err
		}
		fmt.Println("Deleted", args[1])
		return nil
	}
	return errors.New(usage)
}

func main() {
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt)
	defer stop()
	if err := run(ctx, os.Args[1:]); err != nil {
		var apiErr *linkbreakers.GenericOpenAPIError
		if errors.As(err, &apiErr) {
			fmt.Fprintf(os.Stderr, "%v: %s\n", err, apiErr.Body())
		} else {
			fmt.Fprintln(os.Stderr, err)
		}
		os.Exit(1)
	}
}
