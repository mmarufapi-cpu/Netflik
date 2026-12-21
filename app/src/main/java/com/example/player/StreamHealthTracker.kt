package com.example.player

import android.os.SystemClock

/**
 * Tracks per-stream health metrics in memory so Auto mode always picks
 * the fastest proven-working server and skips recently failed links.
 */
object StreamHealthTracker {
    private const val FAILURE_COOLDOWN_MS = 5 * 60 * 1000L

    private data class StreamStats(
        val successCount: Int = 0,
        val failureCount: Int = 0,
        val lastSuccessAtMs: Long = 0L,
        val lastFailureAtMs: Long = 0L,
        val avgLoadMs: Long = 0L,
    )

    private val statsById = HashMap<String, StreamStats>()

    @Synchronized
    fun recordSuccess(sourceId: String, loadMs: Long) {
        val now = SystemClock.elapsedRealtime()
        val prev = statsById[sourceId] ?: StreamStats()
        val clampedLoad = loadMs.coerceIn(200L, 20_000L)
        val newAvg = if (prev.avgLoadMs <= 0L) {
            clampedLoad
        } else {
            ((prev.avgLoadMs * 0.65) + (clampedLoad * 0.35)).toLong()
        }
        statsById[sourceId] = prev.copy(
            successCount = prev.successCount + 1,
            lastSuccessAtMs = now,
            avgLoadMs = newAvg,
        )
    }

    @Synchronized
    fun recordFailure(sourceId: String) {
        val now = SystemClock.elapsedRealtime()
        val prev = statsById[sourceId] ?: StreamStats()
        statsById[sourceId] = prev.copy(
            failureCount = prev.failureCount + 1,
            lastFailureAtMs = now,
        )
    }

    @Synchronized
    fun isInCooldown(sourceId: String): Boolean {
        val stats = statsById[sourceId] ?: return false
        if (stats.lastFailureAtMs <= 0L) return false
        if (stats.lastSuccessAtMs > stats.lastFailureAtMs) return false
        return (SystemClock.elapsedRealtime() - stats.lastFailureAtMs) < FAILURE_COOLDOWN_MS
    }

    @Synchronized
    fun rankSources(sources: List<PlayerSource>): List<PlayerSource> {
        if (sources.size <= 1) return sources
        val now = SystemClock.elapsedRealtime()
        return sources.withIndex()
            .sortedByDescending { (defaultIndex, src) ->
                val stats = statsById[src.id]
                var score = (sources.size - defaultIndex) * 10
                if (stats != null) {
                    val recentlyFailed = stats.lastFailureAtMs > 0L &&
                        stats.lastFailureAtMs >= stats.lastSuccessAtMs &&
                        (now - stats.lastFailureAtMs) < FAILURE_COOLDOWN_MS
                    if (recentlyFailed) {
                        score -= 500
                    } else if (stats.successCount > 0) {
                        score += 200
                        score += (stats.successCount.coerceAtMost(5) * 15)
                        if (stats.avgLoadMs in 1..4_000L) {
                            score += 40
                        } else if (stats.avgLoadMs in 4_001..8_000L) {
                            score += 20
                        }
                    }
                    // Gentle penalty for flaky streams that failed more than they succeeded
                    val netFailures = (stats.failureCount - stats.successCount).coerceAtLeast(0)
                    score -= netFailures * 25
                }
                score
            }
            .map { it.value }
    }
}
