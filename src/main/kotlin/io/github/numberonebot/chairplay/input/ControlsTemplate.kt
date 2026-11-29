package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.config.ConfigTemplate
import io.github.numberonebot.chairplay.config.SettingBlock

/** input.properties as the app writes it: every action and setting, commented at its default unless changed. */
internal val CONTROLS_TEMPLATE: ConfigTemplate by lazy {
    ConfigTemplate(
        "# ChairPlay key bindings, read at start. A line that starts with # is the default; remove the # and change the\n" +
            "# value to set your own. Delete this file to get every default back.\n" +
            "#\n" +
            "# action=keys, separated by commas; leave it empty to turn the action off.\n" +
            "# Keys: 'A'-'Z', '0'-'9', 'F1'-'F25', 'Left', 'Right', 'Up', 'Down', 'Enter', 'Space', 'Tab', 'Escape',\n" +
            "# 'Backspace', 'Insert', 'Delete', 'Home', 'End', 'PageUp', 'PageDown', 'KP_0'-'KP_9' (Num Enter is Enter),\n" +
            "# 'KP_Add', 'KP_Subtract', 'Minus', 'Equal', 'Comma', 'Period', 'Slash', ... named after their place on\n" +
            "# a US keyboard, so letters work in any layout. A raw GLFW key code is written '#290'.\n" +
            "# The keyboard's track keys, 'MediaPrevious', 'MediaPlayPause' and 'MediaNext', always do what they say.\n" +
            "# Modifiers: 'Shift+', 'Ctrl+', 'Alt+' (for example 'Ctrl+Shift+S').\n\n",
        ControlAction.entries.map { SettingBlock(it.description, it.key to it.defaults) } + listOf(
            SettingBlock("A held key-bound knob turn steps on every N-th key repeat.", ControlsConfig.REPEAT to "3"),
            SettingBlock("A held AltScreen zoom key steps on every N-th key repeat; '0' steps once a press.", ControlsConfig.ZOOM_REPEAT to "10"),
            SettingBlock("Use the same shortcuts in other apps too; the other app still receives every key.", ControlsConfig.GLOBAL to "false"),
            SettingBlock("Mouse wheel: 'knob' turns the knob (scrolling down is forward), 'none' ignores the wheel.", ControlsConfig.WHEEL to "knob"),
            SettingBlock("'true' makes scrolling up forward, 'false' keeps down forward.", ControlsConfig.INVERT to "false"),
            SettingBlock("Wheel notches per knob step.", ControlsConfig.NOTCHES to "1"),
        ),
    )
}
