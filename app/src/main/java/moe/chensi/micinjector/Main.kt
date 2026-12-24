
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
        val audioAttributesBuilder = AudioAttributes.Builder()
        val setCapturePresetMethod = audioAttributesBuilder.javaClass.getDeclaredMethod(
            "setCapturePreset",
            Int::class.javaPrimitiveType
        )
        setCapturePresetMethod.invoke(audioAttributesBuilder, capturePreset)
        return audioAttributesBuilder.build()
    }

    @JvmStatic
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    fun main(vararg args: String) {
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            e.printStackTrace()
        }

        Looper.prepare()

        val activityThreadClass = Class.forName("android.app.ActivityThread")
        val systemMainMethod = activityThreadClass.getDeclaredMethod("systemMain")
        val systemMain = systemMainMethod.invoke(null)
        Objects.requireNonNull(systemMain)

        val getSystemContextMethod =
            systemMain.javaClass.getDeclaredMethod("getSystemContext")
        val systemContext = getSystemContextMethod.invoke(systemMain) as Context
        Objects.requireNonNull(systemContext)

        val audioMixRuleBuilderClass =
            Class.forName("android.media.audiopolicy.AudioMixingRule\$Builder")
        val audioMixRuleBuilder =
            audioMixRuleBuilderClass.getDeclaredConstructor().newInstance()

        try {
            val setTargetMixRoleMethod = audioMixRuleBuilder.javaClass.getDeclaredMethod(
                "setTargetMixRole",
                Int::class.javaPrimitiveType
            )
            setTargetMixRoleMethod.invoke(audioMixRuleBuilder, MIX_ROLE_INJECTOR)
        } catch (_: Exception) {
        }

        val addMixRuleMethod = audioMixRuleBuilder.javaClass.getDeclaredMethod(
            "addMixRule",
            Int::class.javaPrimitiveType,
            Any::class.java
        )

        addMixRuleMethod.invoke(
            audioMixRuleBuilder,
            RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET,
            createAudioAttributes(MediaRecorder.AudioSource.CAMCORDER)
        )

        addMixRuleMethod.invoke(
            audioMixRuleBuilder,
            RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET,
            createAudioAttributes(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        )

        val audioMixRuleBuildMethod =
            audioMixRuleBuilder.javaClass.getDeclaredMethod("build")
        val audioMixingRule = audioMixRuleBuildMethod.invoke(audioMixRuleBuilder)
        Objects.requireNonNull(audioMixingRule)

        val audioMixBuilderClass =
            Class.forName("android.media.audiopolicy.AudioMix\$Builder")
        val audioMixBuilderConstructor =
            audioMixBuilderClass.getDeclaredConstructor(audioMixingRule.javaClass)
        val audioMixBuilder =
            audioMixBuilderConstructor.newInstance(audioMixingRule)

        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(48000)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()

        val setFormatMethod = audioMixBuilder.javaClass.getDeclaredMethod(
            "setFormat",
            AudioFormat::class.java
        )
        setFormatMethod.invoke(audioMixBuilder, audioFormat)

        val setRouteFlagsMethod = audioMixBuilder.javaClass.getDeclaredMethod(
            "setRouteFlags",
            Int::class.javaPrimitiveType
        )
        setRouteFlagsMethod.invoke(audioMixBuilder, ROUTE_FLAG_LOOP_BACK)

        val audioMixBuildMethod =
            audioMixBuilder.javaClass.getDeclaredMethod("build")
        val audioMix = audioMixBuildMethod.invoke(audioMixBuilder)
        Objects.requireNonNull(audioMix)

        val audioPolicyBuilderClass =
            Class.forName("android.media.audiopolicy.AudioPolicy\$Builder")
        val audioPolicyBuilderConstructor =
            audioPolicyBuilderClass.getDeclaredConstructor(Context::class.java)
        val audioPolicyBuilder =
            audioPolicyBuilderConstructor.newInstance(systemContext)

        val addMixMethod = audioPolicyBuilder.javaClass.getDeclaredMethod(
            "addMix",
            audioMix.javaClass
        )
        addMixMethod.invoke(audioPolicyBuilder, audioMix)

        val audioPolicyBuildMethod =
            audioPolicyBuilder.javaClass.getDeclaredMethod("build")
        val audioPolicy = audioPolicyBuildMethod.invoke(audioPolicyBuilder)
        Objects.requireNonNull(audioPolicy)

        val audioManager = systemContext.getSystemService(AudioManager::class.java)

        val registerAudioPolicyMethod =
            audioManager.javaClass.getDeclaredMethod(
                "registerAudioPolicy",
                audioPolicy.javaClass
            )

        val result = registerAudioPolicyMethod.invoke(
            audioManager,
            audioPolicy
        ) as Int

        if (result != 0) {
            println("registerAudioPolicy failed: $result")
            return
        }

        val createAudioTrackSourceMethod =
            audioPolicy.javaClass.getDeclaredMethod(
                "createAudioTrackSource",
                audioMix.javaClass
            )

        val audioTrack = createAudioTrackSourceMethod.invoke(
            audioPolicy,
            audioMix
        ) as AudioTrack

        Objects.requireNonNull(audioTrack)

        audioTrack.play()

        val totalWrite = intArrayOf(0)

        thread {
            while (true) {
                Thread.sleep(1000)
                println("${totalWrite[0]}")
            }
        }

        val buffer = ByteArray(480 * 2 * 2)

        while (true) {
            val read = System.`in`.read(buffer)

            if (read <= 0) {
                break
            }

            audioTrack.write(
                buffer,
                0,
                read,
                AudioTrack.WRITE_NON_BLOCKING
            )

            totalWrite[0] += read
        }
    }
}
