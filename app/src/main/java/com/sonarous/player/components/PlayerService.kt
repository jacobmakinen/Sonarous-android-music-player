package com.sonarous.player.components

import android.app.PendingIntent
import android.content.*
import android.os.*
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.audio.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.*
import androidx.media3.exoplayer.audio.*
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.session.*
import com.sonarous.player.VisualiserData
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.jtransforms.fft.DoubleFFT_1D
import java.lang.Thread.sleep
import java.nio.*
import kotlin.math.*

@UnstableApi
class PlayerService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onCreate() {
        super.onCreate()
        // --------------------- Player dependency & player init --------------------- //
        val renderersFactory = getRendererFactory()

        player = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.repeatMode = ExoPlayer.REPEAT_MODE_ALL

        // Allows the media "chip" to show
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .build()
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun getRendererFactory(): RenderersFactory {
        val myAudioSink = DefaultAudioSink.Builder(this)
            .setAudioProcessors(arrayOf(AudioVisualizerProcessor))
            .build()
        return object : DefaultRenderersFactory(this) {
            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: Handler,
                eventListener: AudioRendererEventListener,
                out: ArrayList<Renderer>
            ) {
                super.buildAudioRenderers(
                    context,
                    extensionRendererMode,
                    mediaCodecSelector,
                    enableDecoderFallback,
                    myAudioSink,
                    eventHandler,
                    eventListener,
                    out
                )
            }
        }
    }

    object AudioVisualizerProcessor : AudioProcessor {
        private val _visualizerStateFlow = MutableStateFlow(
            VisualiserData(doubleArrayOf(), 0.0)
        )
        val visualizerStateFlow: StateFlow<VisualiserData> = _visualizerStateFlow.asStateFlow()
        var speed = 1f
        var pitch = 1f
        var isVisualiserOn = false
        private val sonicAudioProcessor = SonicAudioProcessor()
        private var outputBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        // 512 as it's a power of 2 and isn't too laggy
        private var ARRAY_SIZE = 1024 // 1024 // 512
        private var fft = DoubleFFT_1D(ARRAY_SIZE.toLong())
        private var endOfStreamQueued = false
        private var isEnded = false
        var usingSonicProcessor = false
        private val emissionScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        private var allowProcessorMod = true
        // Hann window to reduce sound leakage // Precompute
        private val window = DoubleArray(ARRAY_SIZE) { x ->
            0.5 * (1.0 - cos(2.0 * Math.PI * x / (ARRAY_SIZE - 1)))
        }

        // ---- Large visualiser
        var usingLargeVisualiser = true
            private set
        val largeVisualizerIndexMap = IntArray(ARRAY_SIZE / 2)
        private const val BANDS = 50

        // Precompute mapped indices
        init {
            val factor = 20000f / (ARRAY_SIZE / 2f)
            val f = { x: Int ->
                val y = 50f * 400f.pow(x.toFloat() / BANDS.toFloat())
                (y / factor).toInt().coerceIn(0, (ARRAY_SIZE / 2) - 1)
            }
            for (x in largeVisualizerIndexMap.indices) {
                largeVisualizerIndexMap[x] = f(x)
            }
        }

        override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            } catch (e: SecurityException) {
                e.printStackTrace()
                Log.e("SonarousLogs", "${e.message}")
            }
            if (usingSonicProcessor) {
                sonicAudioProcessor.configure(inputAudioFormat)
                // Factors must not be 1 or 0 -> crash
                if (speed != 1f && speed != 0f) {
                    sonicAudioProcessor.setSpeed(speed)
                }
                if (pitch != 1f && pitch != 0f) {
                    sonicAudioProcessor.setPitch(pitch)
                }
            }
            return inputAudioFormat
        }

        override fun isActive(): Boolean = isVisualiserOn || usingSonicProcessor

        override fun queueInput(inputBuffer: ByteBuffer) {
            if (!inputBuffer.hasRemaining()) {
                return
            }
            if (usingSonicProcessor) {
                sonicAudioProcessor.queueInput(inputBuffer)
            } else {
                outputBuffer = inputBuffer
            }
        }

        override fun queueEndOfStream() {
            endOfStreamQueued = true
            sonicAudioProcessor.queueEndOfStream()
        }

        override fun getOutput(): ByteBuffer {
            val soundBuffer = if (usingSonicProcessor) {
                sonicAudioProcessor.output
            } else {
                outputBuffer
            }
            if (isVisualiserOn) {
                processVisualizerData(soundBuffer)
            }
            outputBuffer = AudioProcessor.EMPTY_BUFFER
            if (endOfStreamQueued) {
                isEnded = true
            }
            return soundBuffer
        }

        private fun processVisualizerData(soundBuffer: ByteBuffer) {
            allowProcessorMod = false
            // Collecting buffer data
            val fftArray = DoubleArray(ARRAY_SIZE)
            val bufferVolume = getFftData(soundBuffer, fftArray)

            val absValueArray = DoubleArray(fftArray.count() / 2)
            getRealValues(fftArray, absValueArray)
            val capturedVisualizerList = if (usingLargeVisualiser) {
                frequencyCalculatorLarge(absValueArray)
            } else {
                frequencyCalculatorSmall(absValueArray)
            }
            val capturedVolume = sqrt(bufferVolume / ARRAY_SIZE)
            allowProcessorMod = true
            emissionScope.launch {
                // Estimated delay between processed buffer and sound output
                delay(500)
                _visualizerStateFlow.emit(
                    VisualiserData(capturedVisualizerList, capturedVolume)
                )
            }
        }

        private fun getRealValues(fftArray: DoubleArray, output: DoubleArray) {
            // Skip index 0 & 1 as those store DC offset and Nyquist
            for (i in 1 until fftArray.count() / 2) {
                val real = fftArray[i * 2]
                val imaginary = fftArray[i * 2 + 1]
                output[i] = sqrt((real * real) + (imaginary * imaginary))
            }
        }

        /**
         * Calculates the FFT of the input buffer and fills the fftArray with the result.
         * The volume of the buffer is returned
         */
        private fun getFftData(inputBuffer: ByteBuffer, fftArray: DoubleArray): Double {
            val shortBuffer = inputBuffer.asShortBuffer()
            val frames = minOf(ARRAY_SIZE, shortBuffer.remaining() / 2)
            var bufferVolume = 0.0
            for (i in 0 until ARRAY_SIZE) {
                val sample = if (i < frames) {
                    // Take both L & R channels
                    (shortBuffer.get().toInt() + shortBuffer.get().toInt()) / 2
                } else {
                    0
                }
                fftArray[i] = sample / 32768.0 // Normalisation
                bufferVolume += (sample * sample).toDouble() // To cancel out the - & + values
                fftArray[i] = fftArray[i] * window[i]
            }
            fft.realForward(fftArray)
            return bufferVolume
        }

        private fun frequencyCalculatorSmall(absValueList: DoubleArray): DoubleArray {
            val tempList = DoubleArray(7)
            tempList[0] = absValueList[1]
            tempList[1] = absValueList[2]
            tempList[2] = absValueList[4] // 5
            tempList[3] = absValueList[9] // 13
            tempList[4] = absValueList[23] // 32
            tempList[5] = absValueList[59] // 80
            tempList[6] = absValueList[150] // 205
            return tempList
        }

        private fun frequencyCalculatorLarge(absValueArray: DoubleArray): DoubleArray {
            val tmpList = DoubleArray(BANDS)
            val factor1 = 11
            val factor2 = 18
            // Piecewise amp later bins as their signals are weaker
            for (i in 0 until 24) {
                tmpList[i] = factor1 * 20 * log(absValueArray[i], 10.0)
            }
            for (i in 24 until 40) {
                val mappedIndex = largeVisualizerIndexMap[i]
                tmpList[i] = factor1 * 20 * log(absValueArray[mappedIndex], 10.0)
            }
            for (i in 40 until tmpList.size) {
                val mappedIndex = largeVisualizerIndexMap[i]
                tmpList[i] = factor2 * 20 * log(absValueArray[mappedIndex], 10.0)
            }
            return tmpList
        }

        fun switchVisualiserMode(switchToLargeVisualiser: Boolean) {
            if (switchToLargeVisualiser) {
                while (!allowProcessorMod) sleep(0, 10)
                usingLargeVisualiser = true
//                ARRAY_SIZE = 1024
            } else {
                while (!allowProcessorMod) sleep(0, 10)
                usingLargeVisualiser = false
//                ARRAY_SIZE = 512
            }
        }

        override fun isEnded(): Boolean = isEnded

        override fun flush() {
            emissionScope.coroutineContext.cancelChildren()
            if (usingSonicProcessor) {
                sonicAudioProcessor.flush()
            }
            isEnded = false
            endOfStreamQueued = false
            outputBuffer = AudioProcessor.EMPTY_BUFFER
        }

        override fun reset() {
            emissionScope.coroutineContext.cancelChildren() // Cancel pending delayed emissions

            if (usingSonicProcessor) {
                sonicAudioProcessor.reset()
            }
            isEnded = false
            endOfStreamQueued = false
            outputBuffer = AudioProcessor.EMPTY_BUFFER
        }
    }
}