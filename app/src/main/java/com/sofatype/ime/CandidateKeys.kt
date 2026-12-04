package com.sofatype.ime

// NOTE: 候选 chip 键位 id 解析扩展；自 SofatypeImeService 平移，字面等价。
fun String.isCandidateId(): Boolean = startsWith(CandidatesBarController.CANDIDATE_ID_PREFIX)

fun String.candidateIndex(): Int? = removePrefix(CandidatesBarController.CANDIDATE_ID_PREFIX).toIntOrNull()

fun String.isCandidateLayerId(): Boolean = isCandidateId()
