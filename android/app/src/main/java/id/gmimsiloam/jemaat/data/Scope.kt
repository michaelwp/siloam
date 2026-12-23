package id.gmimsiloam.jemaat.data

/** One of a user's roles, with the koloms and BIPRA categories it is limited to. */
data class Grant(val role: String, val koloms: List<Int>, val bipraIds: List<String>) {
    /** admins, regular users, and viewers with no choices */
    val seesAll get() = role !in setOf("scoped", "viewer", "treasurer") ||
        (role == "viewer" && koloms.isEmpty() && bipraIds.isEmpty())

    /** "Admin", "Pengguna", "Kelola Kolom 3, 5 · BIPRA (2)", "Hanya lihat", "Bendahara Kolom 3", as on the web (category names are not known yet). */
    val label: String get() {
        val parts = listOfNotNull(
            koloms.takeIf { it.isNotEmpty() }?.let { "Kolom " + it.joinToString(", ") },
            bipraIds.size.takeIf { it > 0 }?.let { "BIPRA ($it)" },
        ).joinToString(" · ")
        return when (role) {
            "admin" -> "Admin"
            "user" -> "Pengguna"
            "viewer" -> if (parts.isEmpty()) "Hanya lihat" else "Lihat $parts"
            "treasurer" -> "Bendahara $parts".trim()
            else -> "Kelola $parts".trim()
        }
    }

    companion object {
        /** Every role in a user's JSON: role/koloms/bipraIds, then moreRoles. */
        fun allOf(user: org.json.JSONObject): List<Grant> {
            val more = user.optJSONArray("moreRoles")
            return listOf(of(user)) + (0 until (more?.length() ?: 0)).mapNotNull { more?.optJSONObject(it)?.let(::of) }
        }

        private fun of(o: org.json.JSONObject): Grant {
            val ks = o.optJSONArray("koloms")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList()
            val bs = o.optJSONArray("bipraIds")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
            return Grant(o.optString("role"), ks.filter { it > 0 }, bs.filter { it.isNotEmpty() })
        }
    }
}

/**
 * What a signed-in user may see, as on the web: admins and regular users (and
 * a viewer with no choices) everything; a user limited to some koloms and/or
 * BIPRA categories ("kelola kolom/BIPRA", or a viewer with choices) their
 * koloms' families, members and services (and the whole congregation's
 * services), plus their categories' members (and the families they are in)
 * and services in every kolom. The server redacts the rest; the app does not
 * show it at all.
 */
data class Scope(val koloms: List<Int> = emptyList(), val bipraIds: List<String> = emptyList()) {
    companion object {
        val none = Scope()

        /**
         * From the signed-in user's JSON: the koloms and categories of all of
         * their roles together, unless one of the roles sees everything.
         */
        fun of(user: org.json.JSONObject): Scope {
            val grants = Grant.allOf(user)
            if (grants.any { it.seesAll }) return none
            return Scope(grants.flatMap { it.koloms }.distinct().sorted(), grants.flatMap { it.bipraIds }.distinct())
        }

        /** As stored in [Prefs] ("3,5|id1,id2"). */
        fun decode(s: String): Scope {
            if (s.isEmpty()) return none
            val (k, b) = (s.split('|') + "").take(2)
            return Scope(k.split(',').mapNotNull { it.toIntOrNull() }, b.split(',').filter { it.isNotEmpty() })
        }
    }

    fun encode() = if (!limited) "" else koloms.joinToString(",") + "|" + bipraIds.joinToString(",")

    /** limited to some koloms and/or categories */
    val limited get() = koloms.isNotEmpty() || bipraIds.isNotEmpty()

    /** only categories, no kolom: no family pages (no BIPRA tab, no wedding anniversaries) */
    val bipraOnly get() = koloms.isEmpty() && bipraIds.isNotEmpty()

    /** a single kolom and no categories: no "all" choice in the kolom filter */
    val singleKolom get() = koloms.singleOrNull()?.takeIf { bipraIds.isEmpty() }

    /** The user's own categories, in order. */
    fun ownCategories(data: Snapshot) = data.categories.filter { it.id in bipraIds }

    /**
     * The BIPRA filter's choices for the viewed [kolom]: every category in one of
     * their own koloms (or for an unlimited user), elsewhere (and over all of
     * their data) only their own categories.
     */
    fun bipraChoices(data: Snapshot, kolom: Int?): List<Category> =
        if (bipraIds.isEmpty() || (kolom != null && kolom in koloms)) data.categories else ownCategories(data)

    /** [data] narrowed to what this user may see (unchanged for an unlimited user). */
    fun apply(data: Snapshot): Snapshot {
        if (!limited) return data
        val cats = ownCategories(data)
        val members = data.members.filter { m -> m.kolom in koloms || cats.any { inCategory(m, it) } }
        val familyIds = members.map { it.familyId }.toSet()
        val linked = data.types.filter { it.bipraId.isNotEmpty() && it.bipraId in bipraIds }.map { it.id }.toSet()
        return data.copy(
            // with categories, their members are in every kolom
            koloms = if (bipraIds.isEmpty()) data.koloms.filter { it.number in koloms } else data.koloms,
            families = data.families.filter { it.kolom in koloms || it.id in familyIds },
            members = members,
            services = data.services.filter { s ->
                s.kolom in koloms || (koloms.isNotEmpty() && s.kolom == 0) || s.typeId in linked
            },
            scope = this,
        )
    }
}
