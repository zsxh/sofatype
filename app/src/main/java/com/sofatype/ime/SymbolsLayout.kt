package com.sofatype.ime

enum class SymbolsWidth { FULL_WIDTH, HALF_WIDTH }

object SymbolsLayout {

    const val TOGGLE_WIDTH_ID = "toggle_width"

    const val BACK_ID = "back"

    const val SPACE_ID = "space"

    const val DONE_ID = "done"

    const val VISIBLE_ROWS = 4

    const val MATRIX_ROWS = 5

    const val SYMBOL_COLS = 7

    const val MAX_WINDOW_OFFSET = MATRIX_ROWS - VISIBLE_ROWS

    val spaceKeyCells: List<Pair<Int, Int>> = listOf(3 to 11, 4 to 11)

    val doneKeyCells: List<Pair<Int, Int>> = listOf(3 to 12, 4 to 12)

    fun overlayCells(): Map<String, List<Pair<Int, Int>>> = mapOf(
        SPACE_ID to spaceKeyCells,
        DONE_ID to doneKeyCells,
    )

    fun widthContentDescription(halfWidth: Boolean): String =
        if (halfWidth) "全角半角切换，当前为半角" else "全角半角切换，当前为全角"

    val initialCell: Pair<Int, Int> = 1 to 1

    val spaceKey: Key = Key(
        id = SPACE_ID,
        action = KeyAction.Space,
        label = "空格",
        textSize = KeyTextSize.SMALL,
        contentDescription = "空格",
    )

    val doneKey: Key = Key(
        id = DONE_ID,
        action = KeyAction.Done,
        variant = KeyVariant.ACCENT,
        label = "完成",
        textSize = KeyTextSize.SMALL,
        contentDescription = "完成",
    )

    private val fullWidthSymbols: List<List<String>> = listOf(
        listOf("，", "。", "、", "？", "！", "；", "："),
        listOf("“", "”", "‘", "’", "（", "）", "《"),
        listOf("》", "【", "】", "…", "—", "～", "·"),
        listOf("／", "＿", "｜", "＠", "＃", "％", "＆"),
        listOf("＋", "＝", "＊", "＄", "＾", "｀", "￥"),
    )

    private val halfWidthSymbols: List<List<String>> = listOf(
        listOf(",", ".", "\\", "?", "!", ";", ":"),
        listOf("\"", "\"", "'", "'", "(", ")", "<"),
        listOf(">", "[", "]", "...", "--", "~", "·"),
        listOf("/", "_", "|", "@", "#", "%", "&"),
        listOf("+", "=", "*", "$", "^", "`", "¥"),
    )

    fun matrixKeys(width: SymbolsWidth): List<List<Key>> {
        val symbols = when (width) {
            SymbolsWidth.FULL_WIDTH -> fullWidthSymbols
            SymbolsWidth.HALF_WIDTH -> halfWidthSymbols
        }
        val prefix = if (width == SymbolsWidth.FULL_WIDTH) "fw" else "hw"
        return symbols.mapIndexed { rowIndex, row ->
            row.mapIndexed { colIndex, sym ->
                SymbolsCellFactory.symbolKey("${prefix}_r${rowIndex + 1}c${colIndex + 1}", sym)
            }
        }
    }

    fun rows(width: SymbolsWidth, windowOffset: Int = 0): List<KeyRow> {
        require(windowOffset in 0..MAX_WINDOW_OFFSET) {
            "窗口偏移越界：$windowOffset（允许 0..$MAX_WINDOW_OFFSET）"
        }
        val windowed = matrixKeys(width).drop(windowOffset).take(VISIBLE_ROWS)
        return listOf(

            KeyRow(
                KeyboardCellFactory.digitCells('1', '3') + Cell.Spacer +
                    SymbolsCellFactory.symbolCells(windowed[0]) + Cell.Spacer +
                    listOf(SymbolsCellFactory.toggleWidthKey(), SymbolsCellFactory.hideKey()),
            ),

            KeyRow(
                KeyboardCellFactory.digitCells('4', '6') + Cell.Spacer +
                    SymbolsCellFactory.symbolCells(windowed[1]) + Cell.Spacer +
                    listOf(SymbolsCellFactory.backKey(), SymbolsCellFactory.deleteKey()),
            ),

            KeyRow(
                KeyboardCellFactory.digitCells('7', '9') + Cell.Spacer + SymbolsCellFactory.symbolCells(windowed[2]),
            ),

            KeyRow(
                listOf(
                    SymbolsCellFactory.dotComCell(),
                    Cell.KeyCell(SymbolsCellFactory.digitZeroKey()),
                    Cell.KeyCell(SymbolsCellFactory.atKey()),
                ) + Cell.Spacer + SymbolsCellFactory.symbolCells(windowed[3]),
            ),
        )
    }

    fun allKeys(width: SymbolsWidth, windowOffset: Int = 0): List<Key> =
        rows(width, windowOffset).flatMap { row -> row.cells.filterIsInstance<Cell.KeyCell>().map { it.key } } +
            listOf(spaceKey, doneKey)

    fun allMatrixKeys(width: SymbolsWidth): List<Key> = matrixKeys(width).flatten()

    fun canStepDown(windowOffset: Int): Boolean = windowOffset < MAX_WINDOW_OFFSET

    fun canStepUp(windowOffset: Int): Boolean = windowOffset > 0

    fun windowStep(anchorRow: Int, direction: FocusDirection, windowOffset: Int): Int? = when {
        direction == FocusDirection.DOWN && anchorRow == VISIBLE_ROWS && canStepDown(windowOffset) ->
            windowOffset + 1
        direction == FocusDirection.UP && anchorRow == 1 && canStepUp(windowOffset) ->
            windowOffset - 1
        else -> null
    }

    fun realRowIndex(windowRow: Int, windowOffset: Int): Int = windowRow - 1 + windowOffset
}
