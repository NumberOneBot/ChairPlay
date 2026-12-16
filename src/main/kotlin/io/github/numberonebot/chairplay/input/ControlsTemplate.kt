package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.config.ConfigTemplate
import io.github.numberonebot.chairplay.config.SettingBlock

/**
 * input.<name>.properties, an input profile's file: input.properties' actions only, with its help on naming keys (all of
 * its header after the first two lines); every other setting stays input.properties' (owner, 2026-12-11).
 */
internal val PROFILE_TEMPLATE: ConfigTemplate by lazy {
    ConfigTemplate(
        "# ChairPlay key bindings of one input profile, chosen on the Input page. A line that starts with # is the\n" +
            "# default; remove the # and change the value to set your own. Settings other than the keys are in input.properties.\n" +
            CONTROLS_TEMPLATE.header.substringAfter("back.\n"),
        CONTROLS_TEMPLATE.blocks.filter { block -> block.entries.all { (key) -> key.startsWith(ControlsConfig.KEY_PREFIX) } } +
            ControlAction.entries.filter { it.game }.map { SettingBlock(it.description, it.key to it.defaults) },
    )
}

/** input.properties as the app writes it: every action and setting, commented at its default unless changed. */
internal val CONTROLS_TEMPLATE: ConfigTemplate by lazy {
    ConfigTemplate(
        "# ChairPlay key bindings, read at start. A line that starts with # is the default; remove the # and change the\n" +
            "# value to set your own. Delete this file to get every default back.\n" +
            "#\n" +
            "# action=keys, separated by commas; leave it empty to turn the action off.\n" +
            "# Keys: 'A'-'Z', '0'-'9', 'F1'-'F25', 'Left', 'Right', 'Up', 'Down', 'Enter', 'Space', 'Tab', 'Escape',\n" +
            "# 'Backspace', 'Insert', 'Delete', 'Home', 'End', 'PageUp', 'PageDown', 'KP_0'-'KP_9', 'KP_Enter',\n" +
            "# 'KP_Add', 'KP_Subtract', 'Minus', 'Equal', 'Comma', 'Period', 'Slash', ... named after their place on\n" +
            "# a US keyboard, so letters work in any layout. A raw GLFW key code is written '#290'.\n" +
            "# The keyboard's track keys, 'MediaPrevious', 'MediaPlayPause' and 'MediaNext', always do what they say.\n" +
            "# Modifiers: 'Shift+', 'Ctrl+', 'Alt+' (for example 'Ctrl+Shift+S').\n" +
            "#\n" +
            "# Gamepad: 'Pad A', 'Pad B', 'Pad LB', 'Pad LT', 'Pad Left' (the D-pad), ...; 'Pad Back' is the View\n" +
            "# button and 'Pad Start' the Menu button.\n" +
            "# a stick's direction is 'Pad LeftX+' or 'Pad LeftY-', the whole stick 'Pad LeftX'.\n" +
            "# Wheel or other joystick, by its GUID: 'Joy <guid> Button 5', 'Joy <guid> Hat 0 Up',\n" +
            "# 'Joy <guid> Axis 3+ rest -1' (an axis's direction and where it rests: -1 for a pedal, 0 for a wheel).\n" +
            "# A whole axis, without + or -, is for 'key.steering' only. An axis on 'key.throttle' or 'key.brake'\n" +
            "# presses the pedal as far as it is pushed; on any other action it presses past half its travel.\n" +
            "# The Input page in the settings writes these names for you.\n\n",
        ControlAction.entries.filter { !it.game }.map { SettingBlock(it.description, it.key to it.defaults) } + listOf(
            SettingBlock(
                "The input profile in force while no other app holds one: 'Default' binds the keys above, another the\n" +
                    "keys in input.<name>.properties, the Input page's copies.",
                ControlsConfig.PROFILE to InputProfiles.DEFAULT,
            ),
            SettingBlock("A held knob turn, knob tilt, or volume key or button steps on every N-th repeat.", ControlsConfig.REPEAT to "3"),
            SettingBlock("A held AltScreen zoom key or button steps on every N-th repeat; '0' steps once a press.", ControlsConfig.ZOOM_REPEAT to "10"),
            SettingBlock(
                "A held gamepad or wheel input repeats after this many milliseconds, this many times a second; the keyboard\n" +
                    "repeats as Windows' keyboard settings say.",
                ControlsConfig.JOY_DELAY to "500", ControlsConfig.JOY_RATE to "30",
            ),
            SettingBlock("Use the same shortcuts in other apps too; the other app still receives every key.", ControlsConfig.GLOBAL to "false"),
            SettingBlock(
                "Let gamepad and wheel inputs act in other apps too; the other app still receives them.",
                ControlsConfig.GLOBAL_JOYSTICKS to "false",
            ),
            SettingBlock(
                "While another app's profile is in force and the car's screen shows its own picture, only 'key.car.screen'\n" +
                    "and 'key.siri' act, and none while that screen is off; 'false' keeps every key.",
                ControlsConfig.SCREEN_LOCK to "true",
            ),
            SettingBlock("Mouse wheel: 'knob' turns the knob (scrolling down is forward), 'none' ignores the wheel.", ControlsConfig.WHEEL to "knob"),
            SettingBlock("'true' makes scrolling up forward, 'false' keeps down forward.", ControlsConfig.INVERT to "false"),
            SettingBlock("Wheel notches per knob step.", ControlsConfig.NOTCHES to "1"),
        ),
    )
}
