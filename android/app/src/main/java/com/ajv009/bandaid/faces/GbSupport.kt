package com.ajv009.bandaid.faces

/** What the Faces tab needs from Gadgetbridge, and when to say it is missing. */
object GbSupport {
    /** The upstream Gadgetbridge pull request that adds the watchface commands. */
    const val WATCHFACE_PR = "PR #7486"

    /** Where to read about [WATCHFACE_PR]. */
    const val WATCHFACE_SUPPORT_URL = "https://codeberg.org/Freeyourgadget/Gadgetbridge/pulls/7486"

    /**
     * True when the "Gadgetbridge didn't answer" card replaces the empty grid: a face-list request timed out and no faces were ever
     * received. With faces already shown, a later timeout is only a hint above the grid.
     */
    fun showNoAnswerCard(faceCount: Int, link: LinkState): Boolean = faceCount == 0 && link == LinkState.NO_ANSWER
}
