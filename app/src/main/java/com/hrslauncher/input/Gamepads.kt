package com.hrslauncher.input

import android.view.InputDevice
import android.view.KeyEvent
import com.hrslauncher.data.LauncherSettings

/** Controller brands whose button labels and default layouts HRSLauncher knows. */
enum class PadFamily(val label: String) {
    PLAYSTATION("PlayStation"),
    XBOX("Xbox"),
    NINTENDO("Nintendo Switch"),
    GENERIC("Other Controller"),
}

/**
 * The launcher's logical buttons. The UI only ever reacts to these; each one is assigned a
 * physical controller button (remappable per controller family in Settings > Controller).
 * [canonicalKey] is the key code the UI receives for it.
 */
enum class PadButton(val title: String, val use: String, val canonicalKey: Int) {
    CONFIRM("Confirm", "Select items and press keyboard keys", KeyEvent.KEYCODE_DPAD_CENTER),
    BACK("Back", "Go back, close menus and the keyboard", KeyEvent.KEYCODE_BACK),
    WEST("Backspace", "Delete on the keyboard", KeyEvent.KEYCODE_BUTTON_X),
    NORTH("Search / Space", "Open Search; space on the keyboard", KeyEvent.KEYCODE_BUTTON_Y),
    L1("Previous", "Previous tab; move the cursor left", KeyEvent.KEYCODE_BUTTON_L1),
    R1("Next", "Next tab; move the cursor right", KeyEvent.KEYCODE_BUTTON_R1),
    L2("Shift", "Shift / caps on the keyboard", KeyEvent.KEYCODE_BUTTON_L2),
    R2("Done", "Done on the keyboard", KeyEvent.KEYCODE_BUTTON_R2),
    L3("Symbols", "Switch letters / symbols on the keyboard", KeyEvent.KEYCODE_BUTTON_THUMBL),
    OPTIONS("Options", "Options menu for the focused item", KeyEvent.KEYCODE_BUTTON_START),
    MENU("Control Center", "Open the Control Center", KeyEvent.KEYCODE_BUTTON_SELECT),
}

/** How a physical button is drawn in hints: a PlayStation shape, a lettered face button, or a labelled pill. */
enum class GlyphKind { CROSS, CIRCLE, SQUARE, TRIANGLE, LETTER, PILL, LINES, VIEW, PLUS, MINUS }

data class GlyphSpec(val kind: GlyphKind, val text: String = "", val color: Long? = null)

object Gamepads {
    /** Physical buttons that can be assigned. Android reports face buttons by position: A south, B east, X west, Y north. */
    val physicalButtons = listOf(
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
        KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
        KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
    )

    fun detect(device: InputDevice?): PadFamily {
        if (device == null) return PadFamily.GENERIC
        when (device.vendorId) {
            0x054C -> return PadFamily.PLAYSTATION
            0x045E -> return PadFamily.XBOX
            0x057E -> return PadFamily.NINTENDO
        }
        val name = device.name.lowercase()
        return when {
            listOf("dualsense", "dualshock", "playstation", "ps5", "ps4", "wireless controller").any { it in name } -> PadFamily.PLAYSTATION
            "xbox" in name -> PadFamily.XBOX
            listOf("nintendo", "pro controller", "joy-con", "switch").any { it in name } -> PadFamily.NINTENDO
            else -> PadFamily.GENERIC
        }
    }

    /**
     * Default layouts. PlayStation/Xbox confirm with the bottom button. Nintendo confirms with the
     * right button (labelled A) and goes back with the bottom one (labelled B), like on a Switch.
     */
    fun defaults(family: PadFamily): Map<PadButton, Int> {
        val base = mapOf(
            PadButton.CONFIRM to KeyEvent.KEYCODE_BUTTON_A,
            PadButton.BACK to KeyEvent.KEYCODE_BUTTON_B,
            PadButton.WEST to KeyEvent.KEYCODE_BUTTON_X,
            PadButton.NORTH to KeyEvent.KEYCODE_BUTTON_Y,
            PadButton.L1 to KeyEvent.KEYCODE_BUTTON_L1,
            PadButton.R1 to KeyEvent.KEYCODE_BUTTON_R1,
            PadButton.L2 to KeyEvent.KEYCODE_BUTTON_L2,
            PadButton.R2 to KeyEvent.KEYCODE_BUTTON_R2,
            PadButton.L3 to KeyEvent.KEYCODE_BUTTON_THUMBL,
            PadButton.OPTIONS to KeyEvent.KEYCODE_BUTTON_START,
            PadButton.MENU to KeyEvent.KEYCODE_BUTTON_SELECT,
        )
        return if (family == PadFamily.NINTENDO) {
            base + mapOf(PadButton.CONFIRM to KeyEvent.KEYCODE_BUTTON_B, PadButton.BACK to KeyEvent.KEYCODE_BUTTON_A)
        } else {
            base
        }
    }

    fun mapping(settings: LauncherSettings, family: PadFamily): Map<PadButton, Int> {
        val saved = settings.buttonMaps[family.name].orEmpty()
        return defaults(family) + saved.mapNotNull { (k, v) -> runCatching { PadButton.valueOf(k) to v }.getOrNull() }
    }

    /** Which logical button a physical key code triggers. The guide/PS/Home button always opens the Control Center. */
    fun resolve(mapping: Map<PadButton, Int>, keyCode: Int): PadButton? =
        mapping.entries.firstOrNull { it.value == keyCode }?.key
            ?: if (keyCode == KeyEvent.KEYCODE_BUTTON_MODE) PadButton.MENU else null

    /** Assigns [keyCode] to [button]; whichever button had it takes over [button]'s old key (a swap). */
    fun assign(mapping: Map<PadButton, Int>, button: PadButton, keyCode: Int): Map<PadButton, Int> {
        val old = mapping[button] ?: return mapping + (button to keyCode)
        val other = mapping.entries.firstOrNull { it.value == keyCode && it.key != button }?.key
        val updated = mapping.toMutableMap()
        updated[button] = keyCode
        if (other != null) updated[other] = old
        return updated
    }

    /** The name printed on a physical button for each brand. */
    fun buttonName(family: PadFamily, keyCode: Int): String = when (family) {
        PadFamily.PLAYSTATION -> when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "Cross"
            KeyEvent.KEYCODE_BUTTON_B -> "Circle"
            KeyEvent.KEYCODE_BUTTON_X -> "Square"
            KeyEvent.KEYCODE_BUTTON_Y -> "Triangle"
            KeyEvent.KEYCODE_BUTTON_START -> "Options"
            KeyEvent.KEYCODE_BUTTON_SELECT -> "Create"
            KeyEvent.KEYCODE_BUTTON_MODE -> "PS"
            else -> shoulder(keyCode, "L1", "R1", "L2", "R2", "L3", "R3")
        }
        PadFamily.XBOX -> when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "A"
            KeyEvent.KEYCODE_BUTTON_B -> "B"
            KeyEvent.KEYCODE_BUTTON_X -> "X"
            KeyEvent.KEYCODE_BUTTON_Y -> "Y"
            KeyEvent.KEYCODE_BUTTON_START -> "Menu"
            KeyEvent.KEYCODE_BUTTON_SELECT -> "View"
            KeyEvent.KEYCODE_BUTTON_MODE -> "Xbox"
            else -> shoulder(keyCode, "LB", "RB", "LT", "RT", "LS", "RS")
        }
        PadFamily.NINTENDO -> when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "B"
            KeyEvent.KEYCODE_BUTTON_B -> "A"
            KeyEvent.KEYCODE_BUTTON_X -> "Y"
            KeyEvent.KEYCODE_BUTTON_Y -> "X"
            KeyEvent.KEYCODE_BUTTON_START -> "+"
            KeyEvent.KEYCODE_BUTTON_SELECT -> "−"
            KeyEvent.KEYCODE_BUTTON_MODE -> "Home"
            else -> shoulder(keyCode, "L", "R", "ZL", "ZR", "LS", "RS")
        }
        PadFamily.GENERIC -> when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> "A"
            KeyEvent.KEYCODE_BUTTON_B -> "B"
            KeyEvent.KEYCODE_BUTTON_X -> "X"
            KeyEvent.KEYCODE_BUTTON_Y -> "Y"
            KeyEvent.KEYCODE_BUTTON_START -> "Start"
            KeyEvent.KEYCODE_BUTTON_SELECT -> "Select"
            KeyEvent.KEYCODE_BUTTON_MODE -> "Home"
            else -> shoulder(keyCode, "L1", "R1", "L2", "R2", "L3", "R3")
        }
    }

    private fun shoulder(keyCode: Int, l1: String, r1: String, l2: String, r2: String, l3: String, r3: String) = when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_L1 -> l1
        KeyEvent.KEYCODE_BUTTON_R1 -> r1
        KeyEvent.KEYCODE_BUTTON_L2 -> l2
        KeyEvent.KEYCODE_BUTTON_R2 -> r2
        KeyEvent.KEYCODE_BUTTON_THUMBL -> l3
        KeyEvent.KEYCODE_BUTTON_THUMBR -> r3
        else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
    }

    /** How to draw a physical button in on-screen hints. */
    fun glyph(family: PadFamily, keyCode: Int): GlyphSpec {
        val face = keyCode in listOf(
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
        )
        return when {
            family == PadFamily.PLAYSTATION && face -> GlyphSpec(
                when (keyCode) {
                    KeyEvent.KEYCODE_BUTTON_A -> GlyphKind.CROSS
                    KeyEvent.KEYCODE_BUTTON_B -> GlyphKind.CIRCLE
                    KeyEvent.KEYCODE_BUTTON_X -> GlyphKind.SQUARE
                    else -> GlyphKind.TRIANGLE
                }
            )
            family == PadFamily.XBOX && face -> GlyphSpec(
                GlyphKind.LETTER,
                buttonName(family, keyCode),
                when (keyCode) {
                    KeyEvent.KEYCODE_BUTTON_A -> 0xFF5DC21E
                    KeyEvent.KEYCODE_BUTTON_B -> 0xFFE8483F
                    KeyEvent.KEYCODE_BUTTON_X -> 0xFF2D8CEB
                    else -> 0xFFF2C21B
                },
            )
            face -> GlyphSpec(GlyphKind.LETTER, buttonName(family, keyCode))
            keyCode == KeyEvent.KEYCODE_BUTTON_START -> when (family) {
                PadFamily.NINTENDO -> GlyphSpec(GlyphKind.PLUS)
                PadFamily.GENERIC -> GlyphSpec(GlyphKind.PILL, "Start")
                else -> GlyphSpec(GlyphKind.LINES)
            }
            keyCode == KeyEvent.KEYCODE_BUTTON_SELECT -> when (family) {
                PadFamily.NINTENDO -> GlyphSpec(GlyphKind.MINUS)
                PadFamily.XBOX -> GlyphSpec(GlyphKind.VIEW)
                PadFamily.PLAYSTATION -> GlyphSpec(GlyphKind.PILL, "Create")
                PadFamily.GENERIC -> GlyphSpec(GlyphKind.PILL, "Select")
            }
            else -> GlyphSpec(GlyphKind.PILL, buttonName(family, keyCode))
        }
    }
}
