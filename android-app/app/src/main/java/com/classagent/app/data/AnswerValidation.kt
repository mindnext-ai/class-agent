package com.classagent.app.data

internal fun isGradable(keys: List<String>, answer: String): Boolean =
    keys.size in 2..4 && keys.distinct().size == keys.size &&
        keys.all { it.length == 1 && it[0] in 'A'..'D' } && answer in keys
