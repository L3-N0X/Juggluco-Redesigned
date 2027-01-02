package tk.glucodata.messages

/** Vertical space taken by something the user can touch, in window pixels. */
data class TouchBand(val top: Int, val bottom: Int)

/**
 * Where the message goes in a window whose layout cannot make room for it: [barTop] is the upper
 * edge of the message, and the content is drawn at [contentScale] of its size, kept at [contentTop].
 */
data class MessagePlacement(val barTop: Int, val contentTop: Int = 0, val contentScale: Float = 1f)

/**
 * Finds a place for a message of [barHeight] between [top] and [bottom] (the part free of system
 * bars and keyboard) that covers none of [touchable]: the lower edge, else the upper edge, else the
 * content is made small enough to leave the lower edge free.
 */
fun placeMessage(top: Int, bottom: Int, barHeight: Int, touchable: List<TouchBand>): MessagePlacement {
    fun isFree(from: Int, to: Int) = touchable.none { it.top < to && it.bottom > from }
    val lower = bottom - barHeight
    if (isFree(lower, bottom)) return MessagePlacement(lower)
    if (isFree(top, top + barHeight)) return MessagePlacement(top)
    val available = (bottom - top).coerceAtLeast(1)
    val scale = ((available - barHeight).toFloat() / available).coerceIn(0.1f, 1f)
    return MessagePlacement(lower, contentTop = top, contentScale = scale)
}
