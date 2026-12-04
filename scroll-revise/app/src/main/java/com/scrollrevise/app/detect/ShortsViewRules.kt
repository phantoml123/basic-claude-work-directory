package com.scrollrevise.app.detect

/**
 * Decides whether a view that just scrolled is the Shorts video pager (count it) or something else
 * (comments, description, a pop-up panel, the home feed... ignore it).
 *
 * Only layout *names* and the view's size are used. Examples seen in the wild:
 * `reel_player_underlay` (YouTube 21.41, Android 16), `reel_recycler` (older versions).
 */
object ShortsViewRules {

    data class Decision(val counts: Boolean, val reason: String)

    /** The pager fills most of the screen; comment sheets and other panels are usually smaller. */
    const val MIN_HEIGHT_PERCENT = 70

    private val SHORTS_WORDS = listOf("reel", "shorts")
    /** Layout names known to be the Shorts pager itself. */
    private val KNOWN_PAGERS = setOf("reel_player_underlay", "reel_recycler")
    /** A scrolling view with one of these in its own name isn't "next video": never count it. */
    private val PANEL_WORDS = listOf(
        "comment", "engagement", "bottom_sheet", "bottomsheet", "sheet", "panel",
        "description", "live_chat", "chat", "reply", "replies", "shelf", "menu", "dialog",
    )
    /** Being inside something with one of these names also rules it out (kept specific, so a
     *  generically named parent of the real pager can't switch counting off). */
    private val PANEL_PARENT_WORDS = listOf(
        "comment", "engagement", "bottom_sheet", "bottomsheet", "description", "live_chat", "replies",
    )

    /**
     * @param ownId the scrolling view's layout name (without the "package:id/" part), if it has one
     * @param ancestorIds layout names of its parents, nearest first (a few levels is enough)
     */
    fun judge(ownId: String?, ancestorIds: List<String>, heightPercent: Int, lenient: Boolean): Decision {
        val own = ownId?.lowercase()
        val ancestors = ancestorIds.map { it.lowercase() }

        if (own != null && PANEL_WORDS.any { it in own }) return Decision(false, "comments or a panel ($own)")

        if (heightPercent < MIN_HEIGHT_PERCENT) return Decision(false, "too small to be the Shorts player")

        if (own in KNOWN_PAGERS) return Decision(true, "")

        val panelParent = ancestors.firstOrNull { id -> PANEL_PARENT_WORDS.any { it in id } }
        if (panelParent != null) return Decision(false, "comments or a panel (inside $panelParent)")

        if (lenient) return Decision(true, "")

        // Judge by the view's own name. Only if it has none (e.g. the list inside a ViewPager2),
        // use its direct parent's name.
        val name = own ?: ancestors.firstOrNull()
        return if (name != null && SHORTS_WORDS.any { it in name }) {
            Decision(true, "")
        } else {
            Decision(false, "not the Shorts player")
        }
    }
}
