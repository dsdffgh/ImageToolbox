/*
 * ImageToolbox is an image editor for android
 * Copyright (c) 2026 T8RIN (Malik Mukhametzyanov)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * You should have received a copy of the Apache License
 * along with this program.  If not, see <http://www.apache.org/licenses/LICENSE-2.0>.
 */

package com.t8rin.opencv_tools.forensics

internal object NoiseResidualMapper {

    fun mapResidualsToRgba(
        rawRgb: ByteArray,
        blurredRgb: ByteArray,
        amplification: Float,
        channel: NoiseResidualChannel,
        onCheckpoint: (Int) -> Unit = {}
    ): ByteArray {
        val pixelCount = minOf(rawRgb.size, blurredRgb.size) / 3
        val amp = amplification.takeIf(Float::isFinite)?.coerceIn(1f, 50f) ?: 15f
        val outRgba = ByteArray(pixelCount * 4)

        for (i in 0 until pixelCount) {
            if (i and 0xFFFF == 0) onCheckpoint(i)
            val srcIdx = i * 3
            val dr = (rawRgb[srcIdx].toInt() and 0xFF) - (blurredRgb[srcIdx].toInt() and 0xFF)
            val dg = (rawRgb[srcIdx + 1].toInt() and 0xFF) - (blurredRgb[srcIdx + 1].toInt() and 0xFF)
            val db = (rawRgb[srcIdx + 2].toInt() and 0xFF) - (blurredRgb[srcIdx + 2].toInt() and 0xFF)

            val outIdx = i * 4
            if (channel == NoiseResidualChannel.RGB) {
                outRgba[outIdx] = encodeResidual(dr.toFloat(), amp)
                outRgba[outIdx + 1] = encodeResidual(dg.toFloat(), amp)
                outRgba[outIdx + 2] = encodeResidual(db.toFloat(), amp)
            } else {
                fillGray(outRgba, outIdx, encodeResidual(selectMonoDelta(channel, dr, dg, db), amp))
            }
            outRgba[outIdx + 3] = 255.toByte()
        }
        return outRgba
    }

    private fun selectMonoDelta(
        channel: NoiseResidualChannel,
        dr: Int,
        dg: Int,
        db: Int
    ): Float = when (channel) {
        NoiseResidualChannel.LUMINANCE -> 0.299f * dr + 0.587f * dg + 0.114f * db
        NoiseResidualChannel.RED -> dr.toFloat()
        NoiseResidualChannel.GREEN -> dg.toFloat()
        NoiseResidualChannel.BLUE -> db.toFloat()
        NoiseResidualChannel.RGB -> 0f
    }

    private fun fillGray(out: ByteArray, outIdx: Int, value: Byte) {
        out[outIdx] = value
        out[outIdx + 1] = value
        out[outIdx + 2] = value
    }

    private fun encodeResidual(delta: Float, amp: Float): Byte =
        (128f + delta * amp).toInt().coerceIn(0, 255).toByte()
}
