package com.idm.app.util

import kotlin.math.max

/** Kecepatan rata-rata dalam byte/detik pada jendela waktu 4 detik terakhir. */
class SpeedTracker(private val windowMs: Long = 4_000L) {
    private val samples = ArrayDeque<Pair<Long, Long>>()

    @Synchronized
    fun add(bytes: Int) {
        val now = System.currentTimeMillis()
        samples.addLast(now to bytes.toLong())
        trim(now)
    }

    @Synchronized
    fun speed(): Long {
        val now = System.currentTimeMillis()
        trim(now)
        if (samples.isEmpty()) return 0L
        val first = samples.first().first
        val span = max(1L, now - first)
        return samples.sumOf { it.second } * 1000L / span
    }

    @Synchronized
    fun reset() = samples.clear()

    private fun trim(now: Long) {
        while (samples.isNotEmpty() && now - samples.first().first > windowMs) {
            samples.removeFirst()
        }
    }
}
