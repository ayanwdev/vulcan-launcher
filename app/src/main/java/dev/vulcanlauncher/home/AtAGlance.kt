package dev.vulcanlauncher.home

import android.content.Intent
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.TextClock
import dev.vulcanlauncher.MainActivity
import dev.vulcanlauncher.model.AT_A_GLANCE
import dev.vulcanlauncher.model.Item
import dev.vulcanlauncher.model.isDock

// At a Glance: one line with today's date on the home grid, full width and as tall as the user makes it.

/**
 * [items] with At a Glance in place: on the first free row of the grid's full width when [on] and it has no place that
 * fits, moved there when its row can't hold it any more (the grid got narrower or wider), and gone when [on] is false.
 * One only: a hand-edited backup may hold more. A block, so never the dock (see [Item.isBlock]).
 */
fun withAtAGlance(items: List<Item>, pages: Int, cols: Int, rows: Int, sub: Int, on: Boolean): List<Item> {
    val at = items.indexOfFirst { it.isAtAGlance }
    val one = items.filterIndexed { i, item -> !item.isAtAGlance || i == at }
    if (!on) return one.filterNot { it.isAtAGlance }
    val w = cols * sub
    val h = rows * sub
    val here = one.getOrNull(at)
    // At the grid's width it starts at 0 and fits its page: nothing to do.
    if (here != null && here.page in 0 until pages && here.x == 0 && here.w == w && here.y + here.h <= h) return one
    // No whole row free: it keeps its cells, as any item with no room does, and widens on a later build.
    val spot = firstFreeSpot(one.filter { !it.isAtAGlance && !isDock(it.page) }, pages, w, h, w, sub) ?: return one
    val fresh = spot.copy(action = AT_A_GLANCE)
    return if (here == null) one + fresh else one.toMutableList().apply { set(at, fresh) }
}

/**
 * At a Glance's view: today's date, sized by the Text size setting, in the label colour and with the label shadow. A
 * [TextClock], so the date is right after midnight and in a new time zone. Tapping opens the calendar; a long press is
 * the item's own (move, resize, remove), which [MainActivity.mountItem] sets on the view this returns.
 */
fun MainActivity.atAGlanceView(): View =
    TextClock(this).apply {
        format12Hour = datePattern("EEEEdMMMM")
        format24Hour = format12Hour
        textSize = looks.int("atAGlanceFontSize").toFloat()
        setTextColor(looks.color("labelColor"))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER_VERTICAL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding((16 * dp).toInt(), 0, (16 * dp).toInt(), 0)
        if (looks.on("labelShadow")) setShadowLayer(4 * dp, 0f, dp, 0x66000000)
        setOnClickListener { openCalendar() }
    }

/** The At a Glance views on home, from [MainActivity.views]. */
val MainActivity.atAGlanceViews
    get() = views.filterKeys { it.isAtAGlance }.values

/** Opens the calendar app, from the clock's date or At a Glance. */
internal fun MainActivity.openCalendar() {
    runCatching {
        startActivity(
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
