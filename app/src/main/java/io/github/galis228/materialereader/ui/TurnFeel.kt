package io.github.galis228.materialereader.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** The feel of a page turn: a soft tick of the vibration motor and/or a quiet rustle of paper. */
object TurnFeel {
    private var pool: SoundPool? = null
    private var sound = 0
    private var ready = false

    fun turn(ctx: Context, haptic: Boolean, sound: Boolean) {
        if (haptic) tick(ctx)
        if (sound) rustle(ctx)
    }

    private fun tick(ctx: Context) = runCatching {
        val v = if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
        if (!v.hasVibrator()) return@runCatching
        // the Pixel's motor plays crisp primitives; a light «tick» feels like paper, not a phone buzz
        val e = when {
            Build.VERSION.SDK_INT >= 30 && v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK) ->
                VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f).compose()
            Build.VERSION.SDK_INT >= 29 -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
            // older phones: a very short, soft pulse
            else -> VibrationEffect.createOneShot(12, 60)
        }
        v.vibrate(e)
    }

    private fun rustle(ctx: Context) {
        if (pool == null) {
            pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
            pool!!.setOnLoadCompleteListener { p, id, status -> if (status == 0) { ready = true; p.play(id, .35f, .35f, 0, 0, 1f) } }
            sound = pool!!.load(paperWav(ctx).path, 1)
            return
        }
        if (ready) pool?.play(sound, .35f, .35f, 0, 0, 0.9f + Random.nextFloat() * 0.2f)
    }

    /** A short rustle made once: filtered noise with a soft swell and fade, like a page sliding over a page. */
    private fun paperWav(ctx: Context): File {
        val f = File(ctx.cacheDir, "page_turn_v1.wav")
        if (f.exists()) return f
        val rate = 22050; val n = (rate * 0.22).toInt()
        val pcm = ShortArray(n)
        var lp = 0.0; var hp = 0.0; var prev = 0.0
        val rnd = Random(7)
        for (i in 0 until n) {
            val t = i.toDouble() / n
            val env = sin(PI * t).let { it * it } * exp(-2.2 * t)
            val white = rnd.nextDouble() * 2 - 1
            lp += 0.35 * (white - lp)                // soften the hiss
            hp = 0.92 * (hp + lp - prev); prev = lp   // and take away the rumble
            val crinkle = if (rnd.nextDouble() < 0.004) (rnd.nextDouble() - .5) * 1.6 else 0.0
            pcm[i] = ((hp * 1.8 + crinkle) * env * 9000).coerceIn(-32000.0, 32000.0).toInt().toShort()
        }
        val data = java.nio.ByteBuffer.allocate(44 + n * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVE".toByteArray()).put("fmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(n * 2)
        pcm.forEach { data.putShort(it) }
        f.writeBytes(data.array())
        return f
    }

    fun release() { pool?.release(); pool = null; ready = false }
}
