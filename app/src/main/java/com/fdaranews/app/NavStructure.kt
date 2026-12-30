package com.fdaranews.app

/**
 * Bottom-navigation model (4.3.0).
 *
 * Five first-class tabs: Home, Feed, Change (Change Control Assessment), Guidances, More.
 * Calendar is no longer a bottom tab; the full Calendar screen opens as an overlay from
 * Home's calendar preview ("View calendar") and from More > Tools > Calendar.
 */
enum class Tab(val label: String) {
    Home("Home"),
    Feed("Feed"),
    Change("Change"),
    Guidances("Guidances"),
    Calendar("Calendar"),
    More("More");

    companion object {
        /** Tabs shown in the bottom navigation bar, in order. */
        val bottomTabs: List<Tab> = listOf(Home, Feed, Change, Guidances, More)

        /** Restores a persisted tab name; unknown values fall back to Home. */
        fun fromSaved(name: String?): Tab = entries.firstOrNull { it.name == name } ?: Home

        /** The tab highlighted in the bottom bar for a given current destination. */
        fun highlightedBottomTab(current: Tab): Tab = if (current == Calendar) Home else current

        /** Where Android back goes from a tab (null = let the system exit). */
        fun backTarget(current: Tab): Tab? = when (current) {
            Home -> null
            Calendar -> Home
            else -> Home
        }
    }
}

/** What a regpulse://change deep link should open. */
data class ChangeDeepLinkTarget(
    val tab: Tab,
    /** Assessment to open in the result view, or null for the Saved Assessments hub. */
    val assessmentId: String?,
)

object NavRoutes {
    fun changeDeepLinkTarget(assessmentId: String?): ChangeDeepLinkTarget =
        ChangeDeepLinkTarget(Tab.Change, assessmentId?.takeIf { it.isNotBlank() })
}
