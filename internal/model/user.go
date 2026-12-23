package model

import (
	"errors"
	"fmt"
	"slices"
	"strings"
	"time"

	"go.mongodb.org/mongo-driver/v2/bson"
)

const (
	RoleAdmin = "admin"
	RoleUser  = "user"
	// RoleScoped ("Pengguna – kelola kolom/BIPRA") manages some koloms
	// (User.Koloms: their families, members and every service there) and/or
	// some BIPRA categories (User.BipraIDs: the services whose jenis ibadah is
	// linked to one of them, in every kolom). At least one of either.
	RoleScoped = "scoped"
	// RoleViewer ("Pengunjung terdaftar – hanya lihat") changes no jemaat
	// data. Without koloms or categories they see the private data of the
	// whole congregation; with some (User.Koloms, User.BipraIDs), only of
	// those koloms and of those categories' members.
	RoleViewer = "viewer"
	// RoleTreasurer ("Bendahara") keeps the cash books (kas) of some koloms
	// (User.Koloms) and/or BIPRA categories (User.BipraIDs), at least one in
	// all: adds, changes and removes their cash in and out. They see those
	// koloms' data and those categories' members like a viewer, and change
	// no other jemaat data.
	RoleTreasurer = "treasurer"
	// LegacyRoleKolom and LegacyRoleBipra were the one-kolom and
	// one-category roles (fields "kolom" and "bipraId"); the store moves them
	// to RoleScoped at startup.
	LegacyRoleKolom = "kolom"
	LegacyRoleBipra = "bipra"
)

// ValidRole reports whether role is one of the roles above (not the legacy ones).
func ValidRole(role string) bool {
	return role == RoleAdmin || role == RoleUser || role == RoleScoped || role == RoleViewer || role == RoleTreasurer
}

// HasScope reports whether role keeps a list of koloms and BIPRA categories.
func HasScope(role string) bool {
	return role == RoleScoped || role == RoleViewer || role == RoleTreasurer
}

// Grant is one role with what it is limited to (see the roles above).
type Grant struct {
	Role     string          `bson:"role" json:"role"`
	Koloms   []int           `bson:"koloms,omitempty" json:"koloms,omitempty"`
	BipraIDs []bson.ObjectID `bson:"bipraIds,omitempty" json:"bipraIds,omitempty"`
}

// Equal reports whether both are the same role with the same limits.
func (g Grant) Equal(o Grant) bool {
	return g.Role == o.Role && slices.Equal(g.Koloms, o.Koloms) && slices.Equal(g.BipraIDs, o.BipraIDs)
}

func (g Grant) hasKolom(k int) bool { return k > 0 && slices.Contains(g.Koloms, k) }

func (g Grant) hasBipra(id bson.ObjectID) bool {
	return HasScope(g.Role) && slices.Contains(g.BipraIDs, id)
}

// roleOrder is the order a user's roles are kept in: the first one is
// User.Role (what app versions that know a single role go by).
var roleOrder = []string{RoleAdmin, RoleUser, RoleScoped, RoleTreasurer, RoleViewer}

// SortGrants puts a user's roles in order and checks that they go together:
// each role once, Admin alone, and "Pengguna" (every kolom) not with the
// roles it includes.
func SortGrants(gs []Grant) error {
	has := map[string]bool{}
	for _, g := range gs {
		if has[g.Role] {
			return errors.New("role yang sama dipilih lebih dari sekali")
		}
		has[g.Role] = true
	}
	switch {
	case len(gs) == 0:
		return errors.New("pilih minimal satu role")
	case has[RoleAdmin] && len(gs) > 1:
		return errors.New("role Admin sudah mencakup semua role lain")
	case has[RoleUser] && (has[RoleScoped] || has[RoleViewer]):
		return errors.New("role Pengguna sudah mencakup kelola kolom/BIPRA dan hanya lihat")
	}
	slices.SortFunc(gs, func(a, b Grant) int {
		return slices.Index(roleOrder, a.Role) - slices.Index(roleOrder, b.Role)
	})
	return nil
}

// User is an account that can sign in to the app.
type User struct {
	ID                 bson.ObjectID   `bson:"_id,omitempty" json:"id"`
	Username           string          `bson:"username" json:"username"`
	PasswordHash       string          `bson:"passwordHash" json:"-"`
	Role               string          `bson:"role" json:"role"`
	Koloms             []int           `bson:"koloms,omitempty" json:"koloms,omitempty"`       // RoleScoped: the koloms they manage; RoleViewer: see; RoleTreasurer: keep the kas of
	BipraIDs           []bson.ObjectID `bson:"bipraIds,omitempty" json:"bipraIds,omitempty"`   // likewise, BIPRA categories
	MoreRoles          []Grant         `bson:"moreRoles,omitempty" json:"moreRoles,omitempty"` // roles besides Role, each with its own limits (see SortGrants)
	MustChangePassword bool            `bson:"mustChangePassword" json:"mustChangePassword"`
	FailedLogins       int             `bson:"failedLogins" json:"failedLogins"` // consecutive wrong passwords
	LockedAt           *time.Time      `bson:"lockedAt" json:"lockedAt"`         // when the current/last lock started
	LockedUntil        *time.Time      `bson:"lockedUntil" json:"lockedUntil"`   // lock expiry; admin reset clears it
	WebAuthnID         []byte          `bson:"webauthnId" json:"-"`              // random user handle for passkeys
	CalendarToken      string          `bson:"calendarToken,omitempty" json:"-"` // secret of their calendar feed link
	Passkeys           []Passkey       `bson:"passkeys" json:"passkeys"`
	LastLoginAt        *time.Time      `bson:"lastLoginAt" json:"lastLoginAt"`
	LastLoginSource    string          `bson:"lastLoginSource,omitempty" json:"lastLoginSource,omitempty"` // LoginWeb or LoginAndroid
	CreatedAt          time.Time       `bson:"createdAt" json:"createdAt"`
	UpdatedAt          time.Time       `bson:"updatedAt" json:"updatedAt"`
}

// Grants is all of the user's roles. They add up, but each keeps its own
// limits: a manager of kolom 3 who is also the treasurer of kolom 5 changes
// the families of 3 and the kas of 5, and sees the data of both.
func (u *User) Grants() []Grant {
	return append([]Grant{{Role: u.Role, Koloms: u.Koloms, BipraIDs: u.BipraIDs}}, u.MoreRoles...)
}

// SetGrants gives the user these roles (at least one, see SortGrants).
func (u *User) SetGrants(gs []Grant) {
	u.Role, u.Koloms, u.BipraIDs, u.MoreRoles = gs[0].Role, gs[0].Koloms, gs[0].BipraIDs, gs[1:]
}

func (u *User) anyGrant(ok func(Grant) bool) bool { return slices.ContainsFunc(u.Grants(), ok) }

func (u *User) hasRole(role string) bool {
	return u.anyGrant(func(g Grant) bool { return g.Role == role })
}

func (u *User) IsAdmin() bool { return u.hasRole(RoleAdmin) }

// ManagesAll reports whether the user may change data of every kolom (and
// the koloms and jenis ibadah themselves): admins and regular users.
func (u *User) ManagesAll() bool { return u.IsAdmin() || u.hasRole(RoleUser) }

// The koloms and BIPRA categories of a role add up: their koloms' whole data
// (every service there, also BIPRA ones), and their categories' members and
// services in every kolom.

// ManagesKolom reports whether the user may change the data of kolom k
// (families, members, every service there) and see its private data:
// admins, regular users, and scoped users whose koloms include it.
func (u *User) ManagesKolom(k int) bool {
	return u.ManagesAll() || u.anyGrant(func(g Grant) bool { return g.Role == RoleScoped && g.hasKolom(k) })
}

// ChangesData reports whether the user may change some jemaat data (not
// counting the kas): not who is only a viewer and/or treasurer.
func (u *User) ChangesData() bool { return u.ManagesAll() || u.hasRole(RoleScoped) }

// IsTreasurer reports whether the user keeps the kas of some koloms or categories.
func (u *User) IsTreasurer() bool { return u.hasRole(RoleTreasurer) }

// seesAll reports whether the user sees the private data of the whole
// congregation: who manages all of it, and a viewer with no koloms or categories.
func (u *User) seesAll() bool {
	return u.ManagesAll() || u.anyGrant(func(g Grant) bool {
		return g.Role == RoleViewer && len(g.Koloms) == 0 && len(g.BipraIDs) == 0
	})
}

// SeesKolom reports whether the user sees the private data of all of kolom
// k: who sees everything, or has it in one of their roles.
func (u *User) SeesKolom(k int) bool {
	return u.seesAll() || u.anyGrant(func(g Grant) bool { return HasScope(g.Role) && g.hasKolom(k) })
}

// ManagesKas reports whether the user may add, change and remove the cash
// in and out of kolom k: admins, and the treasurers of that kolom.
func (u *User) ManagesKas(k int) bool {
	return u.IsAdmin() || u.anyGrant(func(g Grant) bool { return g.Role == RoleTreasurer && g.hasKolom(k) })
}

// SeesKas reports whether the user may read the cash book of kolom k: who
// keeps it, and who sees all of that kolom's data (its managers and viewers).
func (u *User) SeesKas(k int) bool { return u.ManagesKas(k) || u.SeesKolom(k) }

// ManagesBipraKas reports whether the user may add, change and remove the
// cash in and out of BIPRA category id: admins, and that category's treasurers.
func (u *User) ManagesBipraKas(id bson.ObjectID) bool {
	return u.IsAdmin() || u.anyGrant(func(g Grant) bool { return g.Role == RoleTreasurer && g.hasBipra(id) })
}

// SeesBipraKas reports whether the user may read the cash book of BIPRA
// category id: who sees the whole congregation's data (regular users,
// viewers without choices), and who has the category in one of their roles.
func (u *User) SeesBipraKas(id bson.ObjectID) bool { return u.seesAll() || u.SeesBipra(id) }

// SeesBipra reports whether the user sees the private data of the members of
// BIPRA category id (in every kolom) because it is one of theirs.
func (u *User) SeesBipra(id bson.ObjectID) bool {
	return u.anyGrant(func(g Grant) bool { return g.hasBipra(id) })
}

// ManagesService reports whether the user may change a service of jenis t in
// kolom k (0: the whole congregation): who manages kolom k (any jenis), or a
// scoped user whose categories include the one t is linked to (any kolom).
func (u *User) ManagesService(k int, t WorshipType) bool {
	return u.ManagesKolom(k) || (t.BipraID != nil && u.anyGrant(func(g Grant) bool {
		return g.Role == RoleScoped && g.hasBipra(*t.BipraID)
	}))
}

// SeesService reports whether service of jenis t in kolom k (0: the whole
// congregation) is in the user's data: everything, or for a user limited to
// some koloms and/or categories, their koloms' services (and the whole
// congregation's) plus their categories' services in every kolom.
func (u *User) SeesService(k int, t WorshipType) bool {
	return u.seesAll() || u.anyGrant(func(g Grant) bool {
		if len(g.Koloms) == 0 && len(g.BipraIDs) == 0 {
			return true
		}
		if len(g.Koloms) > 0 && (k == 0 || g.hasKolom(k)) {
			return true
		}
		return t.BipraID != nil && g.hasBipra(*t.BipraID)
	})
}

// Scope says what the user may change, for refusals.
func (u *User) Scope() string {
	var parts []string
	for _, g := range u.Grants() {
		var kolom, bipra string
		switch g.Role {
		case RoleUser:
			if len(u.MoreRoles) > 0 {
				parts = append(parts, "data jemaat")
			}
			continue
		case RoleScoped:
			kolom, bipra = "data Kolom ", "jadwal ibadah kategori BIPRA Anda"
		case RoleTreasurer:
			kolom, bipra = "kas Kolom ", "kas kategori BIPRA Anda"
		default:
			continue
		}
		if len(g.Koloms) > 0 {
			ks := make([]string, len(g.Koloms))
			for i, k := range g.Koloms {
				ks[i] = fmt.Sprint(k)
			}
			parts = append(parts, kolom+strings.Join(ks, ", "))
		}
		if len(g.BipraIDs) > 0 {
			parts = append(parts, bipra)
		}
	}
	switch {
	case len(parts) > 0:
		return "Anda hanya dapat mengelola " + strings.Join(parts, " dan ")
	case u.Role == RoleViewer:
		return "Akun Anda hanya dapat melihat data"
	default:
		return "Anda tidak dapat mengubah data ini"
	}
}

// IsLockedAt reports whether a temporary lock is in force at the given time.
func (u *User) IsLockedAt(now time.Time) bool {
	return u.LockedUntil != nil && now.Before(*u.LockedUntil)
}

// Where a sign-in came from: the web app, or the Android app (which sends
// the header X-Client: android).
const (
	LoginWeb     = "web"
	LoginAndroid = "android"
)

// Login is one successful sign-in, for the admins' user statistics (kept; times in UTC).
type Login struct {
	ID        bson.ObjectID   `bson:"_id,omitempty" json:"id"`
	UserID    bson.ObjectID   `bson:"userId" json:"userId"`
	Username  string          `bson:"username" json:"username"`
	Role      string          `bson:"role" json:"role"`
	Koloms    []int           `bson:"koloms,omitempty" json:"koloms,omitempty"`
	BipraIDs  []bson.ObjectID `bson:"bipraIds,omitempty" json:"bipraIds,omitempty"`
	MoreRoles []Grant         `bson:"moreRoles,omitempty" json:"moreRoles,omitempty"`
	Source    string          `bson:"source" json:"source"`
	At        time.Time       `bson:"at" json:"at"`
}

// Passkey is a registered WebAuthn credential. Credential holds the
// JSON-encoded webauthn.Credential so the library type can evolve freely.
type Passkey struct {
	ID         string     `bson:"id" json:"id"` // base64url credential ID
	Name       string     `bson:"name" json:"name"`
	Credential []byte     `bson:"credential" json:"-"`
	CreatedAt  time.Time  `bson:"createdAt" json:"createdAt"`
	LastUsedAt *time.Time `bson:"lastUsedAt" json:"lastUsedAt"`
}

// Session is a signed-in browser. ID is the SHA-256 of the cookie token, so a
// database leak does not leak usable tokens.
type Session struct {
	ID        string        `bson:"_id"`
	UserID    bson.ObjectID `bson:"userId"`
	UserAgent string        `bson:"userAgent"`
	Source    string        `bson:"source,omitempty"` // LoginWeb or LoginAndroid
	CreatedAt time.Time     `bson:"createdAt"`
	ExpiresAt time.Time     `bson:"expiresAt"`
}
