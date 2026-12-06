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

package com.t8rin.opencv_tools.forensics.blind_watermark

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.createBitmap
import java.math.BigInteger

object BlindWatermarkCodec {

    fun stringToBits(text: String): BooleanArray {
        if (text.isEmpty()) return BooleanArray(0)
        val bytes = text.toByteArray(Charsets.UTF_8)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        val bin = BigInteger(hex, 16).toString(2)
        return BooleanArray(bin.length) { bin[it] == '1' }
    }

    fun bitsToString(bits: DoubleArray): String {
        if (bits.isEmpty()) return ""
        val bin = buildString(bits.size) {
            for (b in bits) append(if (b > 0.5) '1' else '0')
        }
        val firstOne = bin.indexOf('1')
        if (firstOne < 0) return ""
        val trimmed = bin.substring(firstOne)
        val padded = trimmed.padStart((trimmed.length + 7) / 8 * 8, '0')
        val out = ByteArray(padded.length / 8)
        for (i in out.indices) {
            val chunk = padded.substring(i * 8, (i + 1) * 8)
            out[i] = chunk.toInt(2).toByte()
        }
        return runCatching { String(out, Charsets.UTF_8) }.getOrDefault("")
    }

    fun bitmapToBits(wm: Bitmap): BooleanArray {
        val w = wm.width
        val h = wm.height
        val pixels = IntArray(w * h)
        wm.getPixels(pixels, 0, w, 0, 0, w, h)
        return BooleanArray(pixels.size) { i ->
            val p = pixels[i]
            val lum = 0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)
            lum > 128.0
        }
    }

    fun bitsToBitmap(bits: DoubleArray, width: Int, height: Int): Bitmap {
        val pixels = IntArray(width * height) { i ->
            val v = (bits.getOrElse(i) { 0.0 }.coerceIn(0.0, 1.0) * 255.0).toInt()
            Color.rgb(v, v, v)
        }
        return createBitmap(width, height).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }
}
