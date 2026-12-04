package com.sofatype.ime

internal object KeyboardCellFactory {

    internal fun row1TailCells(language: LanguageMode): List<Cell> = listOf(
        when (language) {
            LanguageMode.CHINESE -> Cell.KeyCell(KeyboardLayout.segmentKey)
            LanguageMode.ENGLISH -> iconCell("shift", KeyIcon.SHIFT, "上档切换")
        },
        iconCell("hide", KeyIcon.HIDE, "下屏，收起键盘"),
    )

    internal fun charCell(id: String, label: String, description: String = label): Cell =
        Cell.KeyCell(Key(id = id, action = KeyAction.Text(label), label = label, contentDescription = description))

    internal fun digitCells(from: Char, to: Char): List<Cell> = (from..to).map { charCell("digit_$it", it.toString()) }

    internal fun letterCells(from: Char, to: Char): List<Cell> = (from..to).map {
        charCell(
            it.toString(),
            it.toString()
        )
    }

    internal fun fnCell(
        id: String,
        label: String,
        action: KeyAction,
        description: String,
        textSize: KeyTextSize = KeyTextSize.SMALL,
    ): Cell = Cell.KeyCell(
        Key(
            id = id,
            action = action,
            variant = KeyVariant.FUNCTION,
            label = label,
            textSize = textSize,
            contentDescription = description,
        ),
    )

    internal fun iconCell(id: String, icon: KeyIcon, description: String): Cell = Cell.KeyCell(
        Key(
            id = id,
            action = actionOfIcon(icon),
            variant = KeyVariant.FUNCTION,
            icon = icon,
            textSize = KeyTextSize.SMALL,
            contentDescription = description,
        ),
    )

    private fun actionOfIcon(icon: KeyIcon): KeyAction = when (icon) {
        KeyIcon.SHIFT -> KeyAction.ToggleCase
        KeyIcon.HIDE -> KeyAction.HideSelf
        KeyIcon.BACKSPACE -> KeyAction.Delete
        KeyIcon.CURSOR_LEFT -> KeyAction.CursorLeft
        KeyIcon.CURSOR_RIGHT -> KeyAction.CursorRight
    }
}
