package com.ssrtist.pythman.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.ssrtist.pythman.R
import com.ssrtist.pythman.engine.SoundEvent

/**
 * Manages game audio using low-latency SoundPool for short arcade effects
 * and MediaPlayer for longer intro/victory jingles.
 */
class SoundManager(private val context: Context, initialEnabled: Boolean) {

    var enabled: Boolean = initialEnabled
        set(value) {
            field = value
            if (!value) {
                stopAll()
            }
        }

    private val soundPool: SoundPool
    private val loadedIds = HashSet<Int>()
    private val chompId: Int
    private val fruitId: Int
    private val ghostId: Int
    private val deathId: Int
    private val extraId: Int

    private var activeChompStream: Int = 0
    private var musicPlayer: MediaPlayer? = null

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()

        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds.add(sampleId)
            }
        }

        chompId = soundPool.load(context, R.raw.chomp, 1)
        fruitId = soundPool.load(context, R.raw.fruit, 1)
        ghostId = soundPool.load(context, R.raw.ghost, 1)
        deathId = soundPool.load(context, R.raw.death, 1)
        extraId = soundPool.load(context, R.raw.extra, 1)
    }

    fun handleEvent(event: SoundEvent) {
        if (event == SoundEvent.STOP_ALL) {
            stopAll()
            return
        }
        if (!enabled) return

        when (event) {
            SoundEvent.INTRO -> playTrack(R.raw.intro)
            SoundEvent.CHOMP -> {
                if (chompId in loadedIds) {
                    activeChompStream = soundPool.play(chompId, 0.7f, 0.7f, 1, 0, 1f)
                }
            }
            SoundEvent.BIG_BEAN -> playSfx(fruitId, 1.0f)
            SoundEvent.EAT_GHOST -> playSfx(ghostId, 1.0f)
            SoundEvent.DEATH -> {
                stopMusic()
                playSfx(deathId, 1.0f)
            }
            SoundEvent.LEVEL_CLEARED -> playSfx(extraId, 1.0f)
            SoundEvent.VICTORY -> playTrack(R.raw.cutscene)
            SoundEvent.STOP_ALL -> Unit
        }
    }

    private fun playSfx(soundId: Int, volume: Float) {
        if (soundId in loadedIds) {
            soundPool.play(soundId, volume, volume, 2, 0, 1f)
        }
    }

    private fun playTrack(rawResId: Int) {
        stopMusic()
        try {
            musicPlayer = MediaPlayer.create(context, rawResId)?.apply {
                setOnCompletionListener { mp ->
                    mp.release()
                    if (musicPlayer === mp) {
                        musicPlayer = null
                    }
                }
                start()
            }
        } catch (_: Exception) {
            musicPlayer = null
        }
    }

    fun stopAll() {
        if (activeChompStream != 0) {
            soundPool.stop(activeChompStream)
            activeChompStream = 0
        }
        soundPool.autoPause()
        stopMusic()
    }

    fun onPause() {
        soundPool.autoPause()
        musicPlayer?.takeIf { it.isPlaying }?.pause()
    }

    fun onResume() {
        soundPool.autoResume()
        if (enabled) {
            musicPlayer?.start()
        }
    }

    fun release() {
        stopMusic()
        soundPool.release()
    }

    private fun stopMusic() {
        musicPlayer?.let { mp ->
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: IllegalStateException) {
                // Already stopped
            }
            mp.release()
        }
        musicPlayer = null
    }
}
