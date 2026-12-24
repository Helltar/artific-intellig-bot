package com.helltar.aibot.command

import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** Lets a key through once per [period]. */
class Cooldown<K : Any>(private val period: Duration, private val timeSource: TimeSource = TimeSource.Monotonic) {

    private val passed = mutableMapOf<K, TimeMark>()

    @Synchronized
    fun tryPass(key: K): Boolean {
        passed.values.removeIf { it.elapsedNow() >= period }
        return passed.putIfAbsent(key, timeSource.markNow()) == null
    }
}
