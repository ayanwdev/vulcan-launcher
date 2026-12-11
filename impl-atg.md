# Implement At a Glance on the home grid

You are working in the Vulcan Launcher checkout you were started in. Implement the feature described below, in that
repository, following `AGENTS.md` (read it first, plus `docs/ARCHITECTURE.md` and `docs/SETTINGS-PATTERNS.md`).

Do not ask for a plan: make the change, run the tests, and report what you changed.

---

## What At a Glance is

A built-in home item, like the clock:

- One line showing today's date.
- Always the full width of the home grid, and not horizontally resizable. Vertical resizing is allowed.
- Added automatically when its setting is on, removed when the setting is off.
- Removing it from home turns the setting off; Undo turns it back on and brings it back.
- Two settings only: **Show** (switch) and **Text size** (8–24 sp, default 16 sp), in the existing
  **At a Glance** section of the Home screen settings page.

It is stored as a normal `Item` with `action = "atAGlance"`, so it survives restarts, backups and restore without new
storage.

```mermaid
stateDiagram-v2
    [*] --> Off
    Off --> On: Settings, Show on
    On --> Placed: loadItems places it
    Placed --> Off: Settings, Show off
    Placed --> Removed: long-press, Remove
    Removed --> Off: timeout (kept off)
    Removed --> Placed: Undo (Show back on)
```

## Read the current state before you start

The working tree has a large uncommitted refactor: the Now page, the home search bar and the widget-frame settings
(`widgetRadius`, `widgetPadding`, `widgetOverlap`) are being removed, and `glanceStyle` is gone.

Two consequences:

1. **`home/Glance.kt` is the clock, not this feature.** Its `class Glance` is the clock's status line. Keep that name
   and call this feature "At a Glance" (`isAtAGlance`, `atAGlanceView`, `withAtAGlance`).
2. **`model/Looks.kt` already has the section for it**:

   ```kotlin
   // The At a glance widget's own settings land here. Until they do, the section has nothing to show.
   R.string.sec_at_a_glance to emptyList(),
   ```

   Fill that section; don't add the settings to another one. (`R.string.sec_at_a_glance` is not in `strings.xml` yet —
   add it in step 9.)

Start with a baseline and do not fix unrelated breakage:

```sh
git status
git worktree list
tools/check.sh
```

If the build fails for reasons that are clearly the in-progress refactor (missing `sec_at_a_glance` string, removed
Now-page symbols), say so and stop rather than rewriting someone else's half-finished work.

Use a branch (`feat/at-a-glance`). Stage files explicitly, never `git add -A`. Don't run Maestro flows, don't add CI,
don't add dependencies, and don't copy code from another launcher.

---

## Step 1 — Make it an item kind (`model/Store.kt`)

Add the action next to `WIDGET_SLOT`:

```kotlin
/** [Item.action] of the built-in At a Glance date line. */
const val AT_A_GLANCE = "atAGlance"
```

In `data class Item`, after `isClock`:

```kotlin
    val isAtAGlance
        get() = action == AT_A_GLANCE
```

Then make it a block, and keep it out of the action path:

```kotlin
    val isAction
        get() = action.isNotEmpty() && action != "activity" && !isClock && !isAtAGlance && !isWidgetSlot

    /** Keeps its own size when moved, and never goes in the dock or a folder. */
    val isBlock
        get() = isWidget || isClock || isAtAGlance || isWidgetSlot
```

Update the `Item` KDoc to mention it:

```
 * ..., the clock (action "clock"), At a Glance (action "atAGlance") or a folder (children).
```

Why both flags:

- `isBlock` makes it behave like a widget: keeps its size when moved, never goes in the dock or a folder, and gets the
  **Resize** menu entry instead of **Edit** (`HomeMenus.kt` branches on `isBlock`).
- `isAction = false` stops `Launch.open()` calling `homeMenus.perform("atAGlance")`, and stops `resolve()` drawing a
  bolt icon.

`wellFormed()` accepts unknown actions, so a restored item keeps its `action` and nothing else is needed for backups.

## Step 2 — Add `home/AtAGlance.kt`

New file. It holds the pure placement function, the view, and the calendar opener that the clock now shares.

```kotlin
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
    if (here != null &&
        here.page in 0 until pages &&
        here.x == 0 &&
        here.w == w &&
        here.y + here.h <= h
    )
        return one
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
```

## Step 3 — Share the date pattern and the calendar opener (`home/Glance.kt`)

- Change `private fun datePattern(skeleton: String)` to `internal fun datePattern(...)`, so the new file can use the
  same locale-aware pattern as the clock.
- In `clockView()`, delete the local `val calendar = { ... }` lambda and replace `setOnClickListener { calendar() }` with
  `setOnClickListener { openCalendar() }`.

Don't change the `Glance` class or the clock's own layout.

## Step 4 — Mount it (`MainActivity.kt`)

Imports:

```kotlin
import dev.vulcanlauncher.home.atAGlanceView
import dev.vulcanlauncher.home.withAtAGlance
```

In `itemView()`, after the clock and before `resolve()`:

```kotlin
        if (item.isClock) return clockView()
        if (item.isAtAGlance) return atAGlanceView()
```

Order matters: after `resolve()`, the item would be treated as an unknown app and dropped.

`mountItem()` already sets the long-click listener on the returned view. **Do not** add
`setOnLongClickListener { performLongClick() }` inside `atAGlanceView()`: it recurses. (The clock's inner
`View.OnLongClickListener { box.performLongClick() }` exists only because its children swallow the outer listener.)

## Step 5 — Place, widen and remove it (`MainActivity.loadItems()`)

`loadItems()` builds `next`, then runs the pre-0.24 clock migration, then calls `editLayout(...)`. Insert one line
between the migration and `editLayout`:

```kotlin
        next =
            next.copy(
                items = withAtAGlance(next.items, next.pages, looks.cols, looks.rows, sub, looks.on("atAGlance")),
            )
```

That one call covers adding on first build, adding when the user turns Show on (a rebuild reruns `loadItems`), removing
when it is turned off, and widening after a grid change. It goes through the existing
`editLayout(redraw = false, automatic = true)`, so it is stored like any other edit — except while home is showing a
stand-in for a layout it couldn't read (`Store.layoutReadable`), where only the user's first edit saves.

Do not put this in `defaultLayout()`: `loadItems()` already passes the fresh layout through the same path.

## Step 6 — Removing it turns the setting off, Undo turns it back on

`MainActivity.removeItem()`:

```kotlin
    fun removeItem(item: Item) {
        if (item !in items) return
        // It comes back on the next build while Show is on, so removing it is the same as turning Show off. Undo turns
        // it back on (Overlays.showUndo).
        if (item.isAtAGlance) looks["atAGlance"] = "off"
        editItems(redraw = false) { it.remove(item) }
        showUndo(item) {
            item.widgetIds.forEach(host::deleteAppWidgetId)
            if (item.isShortcut) syncPins(item.pkg, item.user)
        }
    }
```

`home/Overlays.kt`, inside `showUndo`'s Undo callback, at the top (before the `occupied` check, because the undo path
can also go through `addItem`):

```kotlin
        if (item.isAtAGlance) looks["atAGlance"] = "on"
```

Without the first half, the item reappears immediately after Remove; without the second, Undo restores a dead item that
the next rebuild deletes again.

## Step 7 — Lock the width (`home/WidgetFlow.kt`)

In `resizeWidget()`, let At a Glance in, give it its own minimum width, and keep the clock as it is:

```kotlin
        // The clock, At a Glance and imported widget slots resize directly; a gone widget with no live sibling has
        // nothing to resize.
        if (!item.isClock &&
            !item.isAtAGlance &&
            !item.isWidgetSlot &&
            item.widgetIds.none { a.awm.getAppWidgetInfo(it) != null }
        )
            return
        // As Nova, every widget resizes both ways and down to a single cell, whatever its resizeMode and minResize
        // say (#74, #115): the grid's half cells are finer than a widget declares. At a Glance keeps the grid's full
        // width and only grows downward.
        val minW =
            when {
                item.isAtAGlance -> item.w
                item.isClock -> minOf(2 * a.sub, item.w)
                else -> 1
            }
        val minH =
            when {
                item.isAtAGlance -> a.sub
                item.isClock -> minOf(a.sub, item.h)
                else -> 1
            }
```

`Resize.kt` clamps both edges with `minW`/`minH`, so the side handles can't narrow it, and at full width the right edge
is already at `cell.cols`, so it can't widen either. Only the top and bottom handles do anything. `resizeByList()` uses
the same `minW`/`minH`, so TalkBack's Resize list offers full-width heights only.

## Step 8 — Settings (`model/Looks.kt`)

In `LOOKS`, after the label settings (`labelShadow`):

```kotlin
        onOff(HOME, "atAGlance", R.string.set_atAGlance, true, R.string.set_atAGlance_info),
        Choice(
            HOME,
            "atAGlanceFontSize",
            R.string.set_atAGlanceFontSize,
            "16",
            range(8, 24),
            shown = range(8, 24).map { "$it sp" },
        ),
```

- `true` means Show is on for new installs **and** adds the item to existing layouts on the next build. If the owner
  would rather an upgrade never rearrange home, pass `false`; nothing else changes.
- `range(...)` is the private helper already in this file; `onOff` likewise.
- `Reload.REBUILD` (the default) is correct: the view reads the size and colour while building.

Fill the section that is already scaffolded in `SECTIONS` (`HOME`):

```kotlin
                // The At a glance widget's own settings land here.
                R.string.sec_at_a_glance to listOf("atAGlance", "atAGlanceFontSize"),
```

Both are ordinary rows: the switch row (title, with `info` as its summary) and a "Text size" row that opens the normal
value picker. Nothing needs adding to `SettingsUi.kt` or `settings/HomeSheets.kt`; `settingsCategory` renders unlinked
keys through `row(c)`.

Why here: the section already exists with the comment saying these settings land in it, and it sits between the layout,
pages/scrolling and behaviour sections. Do not also list these keys anywhere else — `LooksTest.sectionsCoverEverySetting`
requires exactly one.

Budget: `SETTINGS_BUDGET` stays `125` (it is a ceiling, not a target); two settings fit.

## Step 9 — Strings (`app/src/main/res/values/strings.xml`)

```xml
<!-- At a Glance -->
<string name="sec_at_a_glance">At a Glance</string>
<string name="set_atAGlance">Show</string>
<string name="set_atAGlance_info">At a Glance: today\'s date on the home screen</string>
<string name="set_atAGlanceFontSize">Text size</string>
```

- `set_atAGlance` is the switch row's title; `set_atAGlance_info` is its summary and is what Settings search matches, so
  keep the words "At a Glance" in it.
- The apostrophe in `today\'s` must stay escaped.
- Other locales may stay untranslated (they fall back to English). If you add translations, the same names must exist in
  `values/strings.xml`, and each locale file is checked by `StringsTest`.

## Step 10 — Fade it under panels (`home/Depth.kt`)

A date line over the wallpaper reads through a translucent panel and doubles with itself, which is why the clock already
fades. In `Depth.set()`:

```kotlin
        // Text over the wallpaper (the clock, At a Glance) would read through a translucent panel.
        (a.clocks + a.atAGlanceViews).forEach { if (it.alpha != 1 - clamped) it.alpha = 1 - clamped }
```

## Step 11 — Keep the backup schema in step (`docs/schema/vulcan-backup-2.json`)

`SchemaTest` holds the schema to `LOOKS` and to `SECTIONS`, so a setting that isn't there fails the unit tests.

In `properties.settings.properties`, add (this is the shape `labels` uses, with your title and summary):

```json
"atAGlance": {
  "default": "on",
  "x-names": { "on": "On", "off": "Off" },
  "anyOf": [{ "enum": ["on", "off"] }, { "type": "boolean" }],
  "description": "Home screen. Values: on (On), off (Off).",
  "title": "Show"
},
"atAGlanceFontSize": {
  "default": "16",
  "x-names": { "8": "8 sp", "9": "9 sp", "10": "10 sp", "11": "11 sp", "12": "12 sp", "13": "13 sp", "14": "14 sp",
               "15": "15 sp", "16": "16 sp", "17": "17 sp", "18": "18 sp", "19": "19 sp", "20": "20 sp",
               "21": "21 sp", "22": "22 sp", "23": "23 sp", "24": "24 sp" },
  "description": "Home screen.",
  "title": "Text size",
  "enum": ["8", "9", "10", "11", "12", "13", "14", "15", "16", "17", "18", "19", "20", "21", "22", "23", "24"]
}
```

Add the two keys to the `Home screen` entry of `x-sections`, as their own section (the schema's section titles are its
own, not `SECTIONS`'):

```json
{ "title": "At a Glance", "keys": ["atAGlance", "atAGlanceFontSize"] }
```

Also update `$defs.item.properties.action.description` ("… or clock for the clock item.") to mention `atAGlance`.

The schema in this tree still lists settings the refactor is removing (`searchBar`, `glanceStyle`, `widgetRadius`, …). Fix
only what your two keys need; if `SchemaTest` still fails on those unrelated keys, say so in your report instead of
rewriting the schema wholesale.

## Step 12 — Tests

New `app/src/test/java/dev/vulcanlauncher/home/AtAGlanceTest.kt`:

```kotlin
package dev.vulcanlauncher.home

import dev.vulcanlauncher.model.AT_A_GLANCE
import dev.vulcanlauncher.model.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AtAGlanceTest {
    private fun place(x: Int, y: Int, w: Int) = Triple(x, y, w)

    @Test
    fun takesTheFirstFreeRowAtTheGridsWidth() {
        val placed = withAtAGlance(emptyList(), pages = 1, cols = 5, rows = 6, sub = 1, on = true)
        assertEquals(1, placed.size)
        assertEquals(AT_A_GLANCE, placed[0].action)
        assertEquals(place(0, 0, 5), place(placed[0].x, placed[0].y, placed[0].w))
    }

    @Test
    fun keepsItsRowWhileItFits() {
        val there = Item(0, 0, 2, 5, 1, action = AT_A_GLANCE)
        assertEquals(listOf(there), withAtAGlance(listOf(there), 1, 5, 6, 1, true))
    }

    @Test
    fun widensToTheGridWhenTheGridGrows() {
        val there = Item(0, 0, 2, 5, 1, action = AT_A_GLANCE)
        val wider = withAtAGlance(listOf(there), 1, 6, 6, 1, true).single()
        assertEquals(6, wider.w)
        assertEquals(0, wider.x)
    }

    @Test
    fun offRemovesItAndNothingElse() {
        val icon = Item(0, 3, 3, pkg = "p")
        val there = Item(0, 0, 2, 5, 1, action = AT_A_GLANCE)
        assertEquals(listOf(icon), withAtAGlance(listOf(there, icon), 1, 5, 6, 1, false))
    }

    @Test
    fun onlyOne() {
        val a = Item(0, 0, 0, 5, 1, action = AT_A_GLANCE)
        val b = Item(0, 0, 1, 5, 1, action = AT_A_GLANCE)
        assertEquals(listOf(a), withAtAGlance(listOf(a, b), 1, 5, 6, 1, true))
    }

    @Test
    fun itIsABlockAndNotAnAction() {
        val i = Item(0, 0, 0, 10, 1, action = AT_A_GLANCE)
        assertTrue(i.isAtAGlance && i.isBlock)
        assertFalse(i.isAction)
    }
}
```

Expect these existing tests to cover the rest (they must pass, unmodified):

- `LooksTest.sectionsCoverEverySetting`, `settingsStayWithinBudget`, `onlyUseTimeSettingsSkipTheRebuild`
- `SettingsTableTest.everySettingHasItsNames`
- `SchemaTest.everySettingIsListedWithItsDefaultValuesAndGroup`, `sectionsMatchTheAppsGroups`
- `StringsTest.translationsMatchEnglish`

## Step 13 — Docs

- `README.md`: add At a Glance to the features it lists for the home screen.
- `docs/GUIDE.md`: one sentence on Settings → Home screen → At a Glance (Show, Text size) and on removing it.
- Nothing in `docs/PERMISSIONS.md`: the feature adds no permission (the calendar is opened by intent, and the clock's
  status line is unchanged).

---

## Verification

```sh
tools/format.sh
./gradlew testDebugUnitTest
tools/check.sh
```

Then on a disposable emulator (`adb devices -l`, export `ANDROID_SERIAL`; never a real phone for a debug build):

1. Fresh setup: At a Glance sits on the first free full-width row.
2. Settings → Home screen → At a Glance: Show off → home rebuilds, the line goes. Show on → it comes back.
3. Text size 8 / 16 / 24 → the date's size changes; the line stays full width.
4. Long-press it → **Resize**: the side handles do nothing, top and bottom change height only. TalkBack's Resize offers
   full-width heights only.
5. Long-press → **Remove** → Undo: the line returns and Show is on. Remove and wait: it stays gone, and reopening
   Settings shows Show off.
6. Restart the launcher twice: exactly one At a Glance exists.
7. Change the system date and time zone: the date updates without a launcher restart.
8. Change Settings → Home screen → Layout: columns 5 → 6 and back; the line stays full width both ways.
9. Open the drawer or a folder: the line fades with the clock instead of reading through the panel.
10. Settings search for "glance" and "text size": both find the row.

Check insets and the bottom sheet on both Android 15 (`vulcan-35-phone`) and Android 17 (`vulcan-37-phone`) if you touch
the sheet or home's padding — this change shouldn't, but confirm the new section's rows render in both.

## Definition of done

- `withAtAGlance` is a top-level tested function; no view logic in tests.
- The item is `isBlock` and not `isAction`; it never enters the dock or a folder, and its menu offers Resize, not Edit.
- The setting appears exactly once in `SECTIONS`, under the existing At a Glance section, and in the schema.
- Turning Show off removes it; removing it turns Show off; Undo restores both.
- Width is the grid's (`cols * sub`) and can't be narrowed; height resizes.
- `tools/check.sh` passes, `tools/format.sh --check` passes, and nothing unrelated is staged.

## Traps

- `isAtAGlance` checked after `resolve()` → the item becomes a bolt icon or disappears.
- `isAction` left true → tapping runs a nonexistent action; the menu shows Edit.
- `isBlock` left false → it can be dropped in the dock or a folder, and Resize is missing.
- No `looks["atAGlance"] = "off"` on Remove → it is back on the next rebuild.
- No `looks["atAGlance"] = "on"` on Undo → Undo restores an item the next rebuild deletes.
- `minW = item.w` forgotten → the side handles narrow it.
- A plain `TextView` with a date formatted once → the date goes stale after midnight or a time-zone change. Use `TextClock`.
- `setOnLongClickListener { performLongClick() }` on the returned view → infinite recursion.
- Reconcile placed in `defaultLayout()` only → existing installs never get the item.
- `firstFreeSpot` called with the item still in the list → it finds its own cells busy and moves every build.
- Section key listed twice (e.g. also in `sec_layout_appearance`) → `LooksTest.sectionsCoverEverySetting` fails.
- New settings with no schema entries → `SchemaTest` fails.
