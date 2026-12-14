package com.vladpen

import android.content.Context
import android.net.Uri
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.IOException

interface Player {
    var libVlc: LibVLC
    var mediaPlayer: MediaPlayer
    var volume: Int

    fun initPlayer(context: Context, view: VLCVideoLayout, tcp: Boolean = true) {
        val options = arrayListOf(
            "--file-caching=300",
            "--live-caching=0",
            "--network-caching=0",
            // Low-latency live view: when data arrives late, VLC by default grows its
            // buffer by up to 5 s and never shrinks it again. With a jitter limit of 0
            // it resets the clock instead, so the delay stays at the caching above.
            // Do NOT add "--clock-synchro=0": it makes VLC pace a live RTSP stream like
            // a local file, reading the network only as fast as it plays, so any delay
            // (Wi-Fi hiccup, slow decode) becomes permanent. LatencyGuard catches the rest.
            "--clock-jitter=0",
            "--drop-late-frames",
            "--skip-frames",
            "--image-duration=1",  // for "events" slideshow
        )
        if (tcp)
            options.add("--rtsp-tcp")
        if (!StreamData.logConnections)
            options.add("--verbose=-1")

        libVlc = LibVLC(context, options)
        mediaPlayer = MediaPlayer(libVlc)
        mediaPlayer.attachViews(view, null, false, false)

        if (SourceData.getStretch()) {
            mediaPlayer.videoScale = MediaPlayer.ScaleType.SURFACE_FILL
        }
        
        mediaPlayer.videoScale = MediaPlayer.ScaleType.SURFACE_FILL

        mediaPlayer.setEventListener {
            when (it.type) {
                MediaPlayer.Event.Buffering -> if (it.buffering == 100f)
                    onBufferReady(mediaPlayer.audioTracksCount > 0)
                MediaPlayer.Event.EndReached -> onEndReached()
            }
        }
    }

    fun start(uri: Uri) {
        startPlayback(Media(libVlc, uri))
    }

    fun start(path: String) {
        startPlayback(Media(libVlc, path))
    }

    private fun startPlayback(media: Media) {
        try {
            mediaPlayer.media = media
            play()
            media.release()
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    fun play() {
        mediaPlayer.play()
        mediaPlayer.volume = volume
    }

    fun stop() {
        mediaPlayer.stop()
    }

    fun release() {
        mediaPlayer.release()
        mediaPlayer.media?.release()
        libVlc.release()
    }

    fun watchdog(): Boolean {
        if (mediaPlayer.isPlaying)
            return true
        mediaPlayer.stop()
        play()
        return false
    }

    fun onBufferReady(isAudioAvailable: Boolean) { }

    fun onEndReached() { }
}
