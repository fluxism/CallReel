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

data class ModelFileSpec(
    val name: String,
    val bytes: Long,
    val sha256: String
)

/**
 * Pinned model metadata and SHA-256 verification checksums for NVIDIA Parakeet TDT 0.6B v2 int8
 * packaged for sherpa-onnx 2.0.3 (matching the proven InfinityRecorder on-device setup).
 */
data class ParakeetModelSpec(
    val id: String,
    val displayName: String,
    val downloadUrl: String,
    val archiveName: String,
    val archiveBytes: Long,
    val encoder: String,
    val decoder: String,
    val joiner: String,
    val tokens: String,
    val files: List<ModelFileSpec>,
    val modelType: String = "nemo_transducer",
    val sampleRate: Int = 16_000,
    val featureDim: Int = 80,
    /** Minimum decode duration in ms; shorter chunks are zero-padded to avoid hallucinations. */
    val minDecodeMs: Int = 1_000
) {
    val totalBytes: Long get() = files.sumOf { it.bytes }

    companion object {
        val PARAKEET_TDT_V2_INT8 = ParakeetModelSpec(
            id = "sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8",
            displayName = "NVIDIA Parakeet TDT 0.6B v2",
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8.tar.bz2",
            archiveName = "sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8.tar.bz2",
            archiveBytes = 482_440_461L,
            encoder = "encoder.int8.onnx",
            decoder = "decoder.int8.onnx",
            joiner = "joiner.int8.onnx",
            tokens = "tokens.txt",
            files = listOf(
                ModelFileSpec("encoder.int8.onnx", 652_282_309L, "92a10bd9c23936ea0566c29f963bc57c2a5df4261b6a8921c39abea66557ca8b"),
                ModelFileSpec("decoder.int8.onnx", 7_257_753L, "4d097bae3bac5c96018d5293ba39f1b657296102b142affda40378f38b020f41"),
                ModelFileSpec("joiner.int8.onnx", 1_739_080L, "77a29f3e5ac7d37074e0af465391b80f314015d5b97f0f90c6c7767f1d56f428"),
                ModelFileSpec("tokens.txt", 9_384L, "ec182b70dd42113aff6c5372c75cac58c952443eb22322f57bbd7f53977d497d")
            )
        )
    }
}
