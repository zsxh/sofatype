package com.sofatype.ime

internal object SymbolsCellFactory {

    internal fun toggleWidthKey(): Cell = Cell.KeyCell(
        Key(
            id = SymbolsLayout.TOGGLE_WIDTH_ID,
            action = KeyAction.ToggleWidth,
            variant = KeyVariant.FUNCTION,
            label = "全/半",
            textSize = KeyTextSize.TRIPLE,
            contentDescription = "全角半角切换",

            stateOptions = "全" to "半",
        ),
    )

    internal fun backKey(): Cell = Cell.KeyCell(
        Key(
            id = SymbolsLayout.BACK_ID,
            action = KeyAction.BackToLetters,
            variant = KeyVariant.FUNCTION,
            label = "返回",
            textSize = KeyTextSize.SMALL,
            contentDescription = "返回字母键盘",
        ),
    )

    internal fun hideKey(): Cell = KeyboardCellFactory.iconCell("hide", KeyIcon.HIDE, "下屏，收起键盘")

    internal fun deleteKey(): Cell = KeyboardCellFactory.iconCell("delete", KeyIcon.BACKSPACE, "删除")

    internal fun symbolKey(id: String, symbol: String): Key = Key(
        id = id,
        action = KeyAction.Text(symbol),
        label = symbol,
        textSize = if (symbol.length >= 2) KeyTextSize.DENSE else KeyTextSize.NORMAL,
        contentDescription = symbol,
    )

    internal fun symbolCells(keys: List<Key>): List<Cell> = keys.map { Cell.KeyCell(it) }

    internal fun dotComCell(): Cell = Cell.KeyCell(
        Key(
            id = "dot_com",
            action = KeyAction.Text(".com"),
            variant = KeyVariant.FUNCTION,
            label = ".com",
            textSize = KeyTextSize.SMALL,
            contentDescription = ".com",
        ),
    )

    internal fun digitZeroKey(): Key = Key(
        id = "digit_0",
        action = KeyAction.Text("0"),
        label = "0",
        contentDescription = "0"
    )

    internal fun atKey(): Key = Key(id = "at", action = KeyAction.Text("@"), label = "@", contentDescription = "@")
}
