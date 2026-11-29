package io.github.totocastaldi.herdrdesktop.panel

/**
 * Size of the side panel (REQ-WS-004): its width in dp and the share of its height given to Spaces, above
 * Agents. Every value is kept within its limits, whatever was asked or saved.
 */
data class PanelLayout(val widthDp: Float = DEFAULT_WIDTH_DP, val split: Float = DEFAULT_SPLIT) {
    /** The layout with the width moved by [deltaDp], within the limits. */
    fun resized(deltaDp: Float): PanelLayout = copy(widthDp = clampWidth(widthDp + deltaDp))

    /** The layout with the Spaces/Agents divider moved by [deltaPx] in a panel [heightPx] high, within the limits. */
    fun divided(deltaPx: Float, heightPx: Float): PanelLayout =
        if (heightPx <= 0f) this else copy(split = clampSplit(split + deltaPx / heightPx))

    /** The same layout with every value within its limits (for example values saved by another version). */
    fun clamped(): PanelLayout = PanelLayout(clampWidth(widthDp), clampSplit(split))

    companion object {
        const val MIN_WIDTH_DP = 200f
        const val MAX_WIDTH_DP = 480f
        const val DEFAULT_WIDTH_DP = 280f
        const val MIN_SPLIT = 0.2f
        const val MAX_SPLIT = 0.8f
        const val DEFAULT_SPLIT = 0.55f

        fun clampWidth(dp: Float): Float = if (dp.isNaN()) DEFAULT_WIDTH_DP else dp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP)

        fun clampSplit(share: Float): Float = if (share.isNaN()) DEFAULT_SPLIT else share.coerceIn(MIN_SPLIT, MAX_SPLIT)
    }
}
