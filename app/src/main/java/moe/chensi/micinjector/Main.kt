
package moe.chensi.micinjector

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Looper
import java.util.Objects
import kotlin.concurrent.thread

object Main {
    private const val MIX_ROLE_INJECTOR = 1
    private const val RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET = 1 shl 1
    private const val ROUTE_FLAG_LOOP_BACK = 1 shl 1

    private fun createAudioAttributes(capturePreset: Int): AudioAttributes {
        val builder = AudioAttributes.Builder()
        val method = builder.javaClass.getDeclaredMethod(
            "setCapturePreset",
            Int::class.javaPrimitiveType
        )
        method.invoke(builder, capturePreset)
        return builder.build()
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun createAudioMix(
        capturePreset: Int,
        audioFormat: AudioFormat
    ): Any {
        val ruleBuilderClass = Class.forName(
            "android.media.audiopolicy.AudioMixingRule\$Builder"
        )
        val ruleBuilder = ruleBuilderClass.getDeclaredConstructor().newInstance()

        try {
            val setRole = ruleBuilder.javaClass.getDeclaredMethod(
                "setTargetMixRole",
                Int::class.javaPrimitiveType
            )
            setRole.invoke(ruleBuilder, MIX_ROLE_INJECTOR)
        } catch (_: Exception) {
            // Older Android versions may not expose this method.
        }

        val addRule = ruleBuilder.javaClass.getDeclaredMethod(
            "addMixRule",
            Int::class.javaPrimitiveType,
            Any::class.java
        )

        addRule.invoke(
            ruleBuilder,
            RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET,
            createAudioAttributes(capturePreset)
        )

        val rule = ruleBuilder.javaClass
            .getDeclaredMethod("build")
            .invoke(ruleBuilder)

        Objects.requireNonNull(rule)

        val mixBuilderClass = Class.forName(
            "android.media.audiopolicy.AudioMix\$Builder"
        )
        val mixBuilder = mixBuilderClass
            .getDeclaredConstructor(rule.javaClass)
            .newInstance(rule)

        mixBuilder.javaClass.getDeclaredMethod(
            "setFormat",
            AudioFormat::class.java
        ).invoke(mixBuilder, audioFormat)

        mixBuilder.javaClass.getDeclaredMethod(
            "setRouteFlags",
            Int::class.javaPrimitiveType
        ).invoke(mixBuilder, ROUTE_FLAG_LOOP_BACK)

        return mixBuilder.javaClass.getDeclaredMethod("build")
            .invoke(mixBuilder)
    }

    @JvmStatic
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    fun main(vararg args: String) {
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            e.printStackTrace()
        }

        Looper.prepare()

        val activityThreadClass =
            Class.forName("android.app.ActivityThread")

        val systemMain = activityThreadClass
            .getDeclaredMethod("systemMain")
            .invoke(null)

        Objects.requireNonNull(systemMain)

        val systemContext = systemMain.javaClass
            .getDeclaredMethod("getSystemContext")
            .invoke(systemMain) as Context

        Objects.requireNonNull(systemContext)

        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(48000)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()

        // Original route: CAMCORDER.
        val camcorderMix = createAudioMix(
            MediaRecorder.AudioSource.CAMCORDER,
            audioFormat
        )

        // New route: VOICE_RECOGNITION for GILLA.
        val voiceRecognitionMix = createAudioMix(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            audioFormat
        )

        val policyBuilderClass = Class.forName(
            "android.media.audiopolicy.AudioPolicy\$Builder"
        )

        val policyBuilder = policyBuilderClass
            .getDeclaredConstructor(Context::class.java)
            .newInstance(systemContext)

        val addMixMethod = policyBuilder.javaClass.getDeclaredMethod(
            "addMix",
            camcorderMix.javaClass
        )

        addMixMethod.invoke(policyBuilder, camcorderMix)
        addMixMethod.invoke(policyBuilder, voiceRecognitionMix)

        val audioPolicy = policyBuilder.javaClass
            .getDeclaredMethod("build")
            .invoke(policyBuilder)

        Objects.requireNonNull(audioPolicy)

        val audioManager =
            systemContext.getSystemService(AudioManager::class.java)

        val registerMethod = audioManager.javaClass.getDeclaredMethod(
            "registerAudioPolicy",
            audioPolicy.javaClass
        )

        val result = registerMethod.invoke(
            audioManager,
            audioPolicy
        ) as Int

        if (result != 0) {
            println("registerAudioPolicy failed: $result")
            return
        }

        val createTrackMethod = audioPolicy.javaClass.getDeclaredMethod(
            "createAudioTrackSource",
            camcorderMix.javaClass
        )

        val camcorderTrack = createTrackMethod.invoke(
            audioPolicy,
            camcorderMix
        ) as AudioTrack

        val voiceRecognitionTrack = createTrackMethod.invoke(
            audioPolicy,
            voiceRecognitionMix
        ) as AudioTrack

        Objects.requireNonNull(camcorderTrack)
        Objects.requireNonNull(voiceRecognitionTrack)

        camcorderTrack.play()
        voiceRecognitionTrack.play()

        val totalWrite = intArrayOf(0)

        thread {
            while (true) {
                Thread.sleep(1000)
                println("Total bytes received: ${totalWrite[0]}")
            }
        }

        val buffer = ByteArray(480 * 2 * 2)

        while (true) {
            val read = System.`in`.read(buffer)

            if (read <= 0) {
                break
            }

            // Send identical audio to both capture-preset routes.
            val tracks = arrayOf(
                camcorderTrack,
                voiceRecognitionTrack
            )

            for (track in tracks) {
                var offset = 0

                while (offset < read) {
                    val written = track.write(
                        buffer,
                        offset,
                        read - offset,
                        AudioTrack.WRITE_BLOCKING
                    )

                    if (written < 0) {
                        throw IllegalStateException(
                            "AudioTrack write failed: $written"
                        )
                    }

                    if (written == 0) {
                        Thread.sleep(1)
                    } else {
                        offset += written
                    }
                }
            }

            totalWrite[0] += read
        }

        camcorderTrack.stop()
        voiceRecognitionTrack.stop()
        camcorderTrack.release()
        voiceRecognitionTrack.release()
    }
}
