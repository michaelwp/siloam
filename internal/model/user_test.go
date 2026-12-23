package model

import (
	"slices"
	"strings"
	"testing"

	"go.mongodb.org/mongo-driver/v2/bson"
)

// Rights of several roles add up, but each role keeps its own limits.
func TestSeveralRoles(t *testing.T) {
	pemuda, remaja := bson.NewObjectID(), bson.NewObjectID()
	pemudaType, plainType := WorshipType{BipraID: &pemuda}, WorshipType{}
	u := &User{Role: RoleScoped, Koloms: []int{3}, MoreRoles: []Grant{
		{Role: RoleTreasurer, Koloms: []int{5}, BipraIDs: []bson.ObjectID{pemuda}},
	}}
	both := &User{Role: RoleUser, MoreRoles: []Grant{{Role: RoleTreasurer, Koloms: []int{5}}}}
	wide := &User{Role: RoleScoped, Koloms: []int{3}, MoreRoles: []Grant{{Role: RoleViewer}}}
	for _, c := range []struct {
		what      string
		got, want bool
	}{
		{"manages its kolom", u.ManagesKolom(3), true},
		{"does not manage the kolom whose kas it keeps", u.ManagesKolom(5), false},
		{"keeps the kas of 5", u.ManagesKas(5), true},
		{"does not keep the kas of the kolom it manages", u.ManagesKas(3), false},
		{"reads the kas of 3", u.SeesKas(3), true},
		{"sees 5", u.SeesKolom(5), true},
		{"does not see 4", u.SeesKolom(4), false},
		{"keeps the kas of its category", u.ManagesBipraKas(pemuda), true},
		{"not of another", u.ManagesBipraKas(remaja), false},
		{"does not manage that category's services", u.ManagesService(5, pemudaType), false},
		{"but sees them everywhere", u.SeesService(9, pemudaType), true},
		{"does not see other services of 9", u.SeesService(9, plainType), false},
		{"is no admin", u.IsAdmin() || u.ManagesAll(), false},
		{"user + treasurer manages all", both.ManagesAll() && both.ManagesKolom(9), true},
		{"and keeps only the kas of 5", both.ManagesKas(5) && !both.ManagesKas(3), true},
		{"scoped + viewer sees all", wide.SeesKolom(9) && wide.SeesService(9, plainType) && wide.SeesBipraKas(remaja), true},
		{"and manages only 3", wide.ManagesKolom(3) && !wide.ManagesKolom(9), true},
	} {
		if c.got != c.want {
			t.Errorf("%s: %v", c.what, c.got)
		}
	}
	if s := u.Scope(); !strings.Contains(s, "data Kolom 3") || !strings.Contains(s, "kas Kolom 5") {
		t.Errorf("scope: %s", s)
	}
}

func TestSortGrants(t *testing.T) {
	gs := []Grant{{Role: RoleViewer}, {Role: RoleTreasurer}, {Role: RoleScoped}}
	if err := SortGrants(gs); err != nil {
		t.Fatal(err)
	}
	if got := []string{gs[0].Role, gs[1].Role, gs[2].Role}; !slices.Equal(got, []string{RoleScoped, RoleTreasurer, RoleViewer}) {
		t.Errorf("order: %v", got)
	}
	for _, bad := range [][]Grant{
		{},
		{{Role: RoleScoped}, {Role: RoleScoped}},
		{{Role: RoleTreasurer}, {Role: RoleAdmin}},
		{{Role: RoleUser}, {Role: RoleScoped}},
		{{Role: RoleViewer}, {Role: RoleUser}},
	} {
		if SortGrants(bad) == nil {
			t.Errorf("accepted: %+v", bad)
		}
	}
	if err := SortGrants([]Grant{{Role: RoleTreasurer}, {Role: RoleUser}}); err != nil {
		t.Errorf("user + treasurer: %v", err)
	}
}
