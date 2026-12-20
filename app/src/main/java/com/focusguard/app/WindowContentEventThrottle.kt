package com.focusguard.app

internal class WindowContentEventThrottle(
    private val minimumIntervalMs: Long
) {
    private var lastPackageName: String? = null
    private var lastEventElapsedMs = 0L

    init {
        require(minimumIntervalMs > 0L)
    }

    fun shouldProcess(packageName: String, nowElapsedMs: Long): Boolean {
        val elapsedSinceLastEvent = nowElapsedMs - lastEventElapsedMs
        if (lastPackageName == packageName &&
            nowElapsedMs >= lastEventElapsedMs &&
            elapsedSinceLastEvent < minimumIntervalMs
        ) {
            return false
        }

        lastPackageName = packageName
        lastEventElapsedMs = nowElapsedMs
        return true
    }

    fun reset() {
        lastPackageName = null
    }
}
