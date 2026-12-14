package com.vladpen

import android.os.SystemClock
import android.util.Log
import org.videolan.libvlc.MediaPlayer

/**
 * Keeps a live stream close to real time.
 *
 * For a live camera, the stream time VLC reports (MediaPlayer.time) should advance at the
 * same rate as the wall clock. When playback falls behind (a network backlog, or a moment
 * where the tablet decodes too slowly), stream time advances more slowly than the wall clock,
 * and the difference is the delay that has built up. VLC cannot skip ahead in an RTSP stream,
 * so once that delay passes [maxLagMs], the caller reconnects to jump back to the live edge.
 */
class LatencyGuard(
    private val maxLagMs: Long = 1000,
    private val minResyncIntervalMs: Long = 10000,
) {
    // Smallest (wall clock - stream time) seen since the last reset: the moment we were
    // closest to live. Any growth above it is delay that has built up since then.
    private var minOffset = Long.MAX_VALUE
    private var lastTime = -1L
    private var lateChecks = 0
    private var lastResync = 0L

    fun reset() {
        minOffset = Long.MAX_VALUE
        lastTime = -1L
        lateChecks = 0
    }

    /** Returns true when the player is too far behind live and should reconnect. */
    fun isBehind(player: MediaPlayer): Boolean {
        if (!player.isPlaying) {
            reset()
            return false
        }
        val time = player.time
        if (time <= 0)
            return false  // not started, or the stream gives no usable time
        if (time < lastTime) {
            reset()  // the stream restarted (watchdog, channel switch)
        }
        if (time == lastTime)
            return false  // stalled; the watchdog handles streams that stop entirely
        lastTime = time

        val now = SystemClock.elapsedRealtime()
        val offset = now - time
        if (offset < minOffset)
            minOffset = offset

        val lag = offset - minOffset
        // Require two checks in a row so one late network packet doesn't cause a reconnect.
        lateChecks = if (lag > maxLagMs) lateChecks + 1 else 0
        if (lateChecks < 2 || now - lastResync < minResyncIntervalMs)
            return false

        Log.i("LatencyGuard", "Live stream is $lag ms behind, reconnecting")
        lastResync = now
        reset()
        return true
    }
}
