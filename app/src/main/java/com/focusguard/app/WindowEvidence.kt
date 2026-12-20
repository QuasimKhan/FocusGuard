package com.focusguard.app

internal object WindowEvidence {
    private val youtubeShortIds = listOf(
        "com.google.android.youtube:id/reel_watch_fragment_root",
        "com.google.android.youtube:id/shorts_player_container",
        "com.google.android.youtube:id/reel_recycler"
    )

    private val instagramReelIds = listOf(
        "com.instagram.android:id/clips_viewer_view_pager",
        "com.instagram.android:id/clips_video_container"
    )

    private val facebookPackages = setOf("com.facebook.katana", "com.facebook.lite")


    fun matches(pkg: String, actual: String?, expectedWindow: Int, actualWindow: Int): Boolean =
        pkg == actual && expectedWindow == actualWindow && !ProtectedApps.contains(pkg)

    fun feed(pkg: String, visible: (String) -> Boolean, selectedReels: () -> Boolean): Boolean {
        val ids = when (pkg) {
            "com.google.android.youtube" -> youtubeShortIds
            "com.instagram.android" -> instagramReelIds
            in facebookPackages -> listOf("$pkg:id/reels_viewer", "$pkg:id/reel_viewer_container")
            else -> return false
        }
        return ids.any(visible) || pkg in facebookPackages && selectedReels()
    }

    fun verifiedExit(previous: Pair<String,Long>?, pkg: String, tick: Long) =
        previous?.first == pkg && tick - previous.second in 1..2500
}

internal inline fun <T,R> ownedResults(
    items: List<T>, recycle: Boolean, release: (T) -> Unit, read: (List<T>) -> R
): R {
    try {
        return read(items)
    } finally {
        if (recycle) items.forEach { item -> runCatching { release(item) } }
    }
}
