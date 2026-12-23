package auth

import (
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"siloam/internal/model"
	"siloam/internal/store"
)

// An admin gives a user several roles; the middleware lets each one through
// and a kolom in any of them cannot be deleted.
func TestUserWithSeveralRoles(t *testing.T) {
	svc, st := testService(t)
	ctx := context.Background()
	for _, k := range []int{3, 5} {
		if err := st.CreateKolomIfMissing(ctx, k); err != nil {
			t.Fatal(err)
		}
	}
	mux := http.NewServeMux()
	svc.Register(mux)
	ok := func(w http.ResponseWriter, _ *http.Request) { w.WriteHeader(http.StatusNoContent) }
	mux.HandleFunc("POST /api/families", ok)
	mux.HandleFunc("POST /api/kas", ok)
	h := svc.Middleware(mux)
	admin := &model.User{Username: "admin", Role: model.RoleAdmin, WebAuthnID: []byte("admin")}
	budi := &model.User{Username: "budi", Role: model.RoleViewer, WebAuthnID: []byte("budi")}
	now := time.Now().UTC()
	for _, u := range []*model.User{admin, budi} {
		if err := st.CreateUser(ctx, u); err != nil {
			t.Fatal(err)
		}
		if err := st.CreateSession(ctx, model.Session{ID: hashToken(u.Username), UserID: u.ID, CreatedAt: now, ExpiresAt: now.Add(time.Hour)}); err != nil {
			t.Fatal(err)
		}
	}
	call := func(as, method, path, body string) *httptest.ResponseRecorder {
		r := httptest.NewRequest(method, path, strings.NewReader(body))
		r.AddCookie(&http.Cookie{Name: sessionCookie, Value: as})
		rec := httptest.NewRecorder()
		h.ServeHTTP(rec, r)
		return rec
	}
	path := "/api/users/" + budi.ID.Hex()
	if c := call("budi", "POST", "/api/kas", "{}").Code; c != http.StatusForbidden {
		t.Errorf("viewer writes kas: %d", c)
	}
	for _, bad := range []string{
		`{"role":"admin","moreRoles":[{"role":"viewer"}]}`,
		`{"role":"scoped","koloms":[3],"moreRoles":[{"role":"treasurer"}]}`,
		`{"role":"scoped","koloms":[3],"moreRoles":[{"role":"scoped","koloms":[5]}]}`,
		`{"role":"viewer","moreRoles":[{"role":"boss"}]}`,
	} {
		if c := call("admin", "PUT", path, bad).Code; c != http.StatusBadRequest {
			t.Errorf("%s: %d", bad, c)
		}
	}
	rec := call("admin", "PUT", path, `{"role":"treasurer","koloms":[5],"moreRoles":[{"role":"scoped","koloms":[3]}]}`)
	var got model.User
	if err := json.Unmarshal(rec.Body.Bytes(), &got); err != nil || rec.Code != http.StatusOK {
		t.Fatalf("two roles: %d %s", rec.Code, rec.Body)
	}
	if got.Role != model.RoleScoped || len(got.MoreRoles) != 1 || got.MoreRoles[0].Role != model.RoleTreasurer {
		t.Fatalf("roles: %s", rec.Body)
	}
	for _, p := range []string{"/api/families", "/api/kas"} {
		if c := call("budi", "POST", p, "{}").Code; c != http.StatusNoContent {
			t.Errorf("both roles, %s: %d", p, c)
		}
	}
	ks, err := st.ListKoloms(ctx)
	if err != nil {
		t.Fatal(err)
	}
	for _, k := range ks {
		if k.Number == 5 { // only in the second role
			if err := st.DeleteKolom(ctx, k.ID); !errors.Is(err, store.ErrKolomHasUsers) {
				t.Errorf("delete kolom 5: %v", err)
			}
		}
	}
	if rec = call("admin", "PUT", path, `{"role":"viewer"}`); strings.Contains(rec.Body.String(), "moreRoles") || rec.Code != http.StatusOK {
		t.Errorf("back to one role: %d %s", rec.Code, rec.Body)
	}
	if c := call("budi", "POST", "/api/kas", "{}").Code; c != http.StatusForbidden {
		t.Errorf("viewer again writes kas: %d", c)
	}
}
