package com.sofatype.ime

// NOTE: 拼音候选查询桥（composer 查询回调）；自 SofatypeImeService 平移，查询路径与上限逐行等价。
class PinyinQueryController(
    private val loader: () -> PinyinEngineLoader?,
) {

    fun query(input: String): List<String> {
        val engine = loader()?.engineForQuery() ?: return emptyList()
        return engine.query(input, CANDIDATE_QUERY_LIMIT).map { it.word }
    }

    private companion object {

        const val CANDIDATE_QUERY_LIMIT = 24
    }
}
