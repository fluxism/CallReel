/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.transcription

import android.content.Context
import android.net.Uri
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

sealed interface TranscriptionJobState {
    data object Idle : TranscriptionJobState
    data class Running(val uriString: String, val stage: String, val progress: Float) : TranscriptionJobState
    data class Failed(val uriString: String, val error: String) : TranscriptionJobState
}

/**
 * Coordinates on-device call transcription using sherpa-onnx + NVIDIA Parakeet TDT 0.6B v2.
 *
 * Serializes decode work through a [Mutex] and releases the native [OfflineRecognizer] immediately
 * after each recording finishes so memory (~1.3 GB during decode) is never held idle.
 */
class TranscriptionManager private constructor(context: Context) {

    companion object {
        private const val INFERENCE_THREADS = 2

        @Volatile
        private var instance: TranscriptionManager? = null

        fun getInstance(context: Context): TranscriptionManager {
            return instance ?: synchronized(this) {
                instance ?: TranscriptionManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext
    private val modelManager = ParakeetModelManager.getInstance(appContext)
    private val transcriptStore = TranscriptStore.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val decodeMutex = Mutex()

    private val _jobState = MutableStateFlow<TranscriptionJobState>(TranscriptionJobState.Idle)
    val jobState: StateFlow<TranscriptionJobState> = _jobState.asStateFlow()

    val transcripts: StateFlow<Map<String, SavedTranscript>> = transcriptStore.transcripts
    val modelState: StateFlow<ParakeetModelState> = modelManager.state

    private var activeJob: Job? = null

    /** Starts transcribing [uri] on-device with NVIDIA Parakeet. */
    fun transcribe(uri: Uri) {
        val uriKey = uri.toString()
        val current = _jobState.value
        if (current is TranscriptionJobState.Running && current.uriString == uriKey) return

        activeJob?.cancel()
        activeJob = scope.launch {
            decodeMutex.withLock {
                runTranscription(uri)
            }
        }
    }

    /** Cancels the currently running transcription job, if any. */
    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        _jobState.value = TranscriptionJobState.Idle
    }

    fun clearError() {
        if (_jobState.value is TranscriptionJobState.Failed) {
            _jobState.value = TranscriptionJobState.Idle
        }
    }

    private fun runTranscription(uri: Uri) {
        val uriKey = uri.toString()
        val spec = ParakeetModelSpec.PARAKEET_TDT_V2_INT8
        val modelDir = modelManager.getReadyModelDir(spec)
        if (modelDir == null) {
            _jobState.value = TranscriptionJobState.Failed(
                uriKey,
                "Speech model is not installed yet. Download the Parakeet model first."
            )
            return
        }

        var recognizer: OfflineRecognizer? = null
        try {
            _jobState.value = TranscriptionJobState.Running(uriKey, "Decoding audio…", 0.05f)
            val samples = AudioPcmDecoder.decodeTo16kMono(appContext, uri)
            if (samples.isEmpty()) {
                _jobState.value = TranscriptionJobState.Failed(uriKey, "Recording contains no audio to transcribe.")
                return
            }

            val chunks = AudioPcmDecoder.splitIntoChunks(samples, spec.sampleRate)
            if (chunks.isEmpty()) {
                _jobState.value = TranscriptionJobState.Failed(uriKey, "Recording is too short to transcribe.")
                return
            }

            _jobState.value = TranscriptionJobState.Running(uriKey, "Loading Parakeet model…", 0.12f)
            recognizer = OfflineRecognizer(
                config = OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = spec.sampleRate, featureDim = spec.featureDim),
                    modelConfig = OfflineModelConfig(
                        transducer = OfflineTransducerModelConfig(
                            encoder = File(modelDir, spec.encoder).path,
                            decoder = File(modelDir, spec.decoder).path,
                            joiner = File(modelDir, spec.joiner).path
                        ),
                        tokens = File(modelDir, spec.tokens).path,
                        numThreads = INFERENCE_THREADS,
                        provider = "cpu",
                        debug = false,
                        modelType = spec.modelType
                    ),
                    decodingMethod = "greedy_search"
                )
            )

            val minSamples = spec.sampleRate * spec.minDecodeMs / 1000
            val segments = mutableListOf<TranscriptSegment>()

            chunks.forEachIndexed { idx, chunk ->
                if (!scope.isActive) throw CancellationException()
                val progress = 0.15f + (idx.toFloat() / chunks.size.toFloat()) * 0.82f
                _jobState.value = TranscriptionJobState.Running(
                    uriString = uriKey,
                    stage = "Transcribing part ${idx + 1} of ${chunks.size}…",
                    progress = progress
                )

                val padded = if (chunk.samples.size < minSamples) {
                    chunk.samples.copyOf(minSamples)
                } else {
                    chunk.samples
                }

                val stream = recognizer.createStream()
                val text = try {
                    stream.acceptWaveform(padded, spec.sampleRate)
                    recognizer.decode(stream)
                    recognizer.getResult(stream).text.trim()
                } finally {
                    stream.release()
                }

                if (text.isNotEmpty()) {
                    segments.add(TranscriptSegment(chunk.startMs, chunk.endMs, text))
                }
            }

            val fullText = segments.joinToString("\n\n") { it.text }.ifBlank { "(No speech detected)" }
            transcriptStore.save(
                SavedTranscript(
                    uriString = uriKey,
                    text = fullText,
                    segments = segments,
                    modelName = spec.displayName,
                    createdAtMs = System.currentTimeMillis()
                )
            )
            AppLogger.i("On-device Parakeet transcription finished (${segments.size} segments).")
            _jobState.value = TranscriptionJobState.Idle
        } catch (e: CancellationException) {
            _jobState.value = TranscriptionJobState.Idle
            throw e
        } catch (e: Throwable) {
            AppLogger.e("On-device transcription failed for $uriKey", e)
            _jobState.value = TranscriptionJobState.Failed(
                uriKey,
                e.message ?: "Transcription failed on this device."
            )
        } finally {
            runCatching { recognizer?.release() }
        }
    }
}
