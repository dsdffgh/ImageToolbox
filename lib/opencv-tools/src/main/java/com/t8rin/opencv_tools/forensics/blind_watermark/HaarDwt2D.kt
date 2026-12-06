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

/** Single-level 2D Haar discrete wavelet transform matching PyWavelets `'haar'` scaling (`0.5`). */
internal object HaarDwt2D {

    class Subbands(
        val ca: FloatArray,
        val ch: FloatArray,
        val cv: FloatArray,
        val cd: FloatArray
    )

    fun forward(data: FloatArray, rows: Int, cols: Int): Subbands {
        val caH = rows / 2
        val caW = cols / 2
        val n = caH * caW
        val ca = FloatArray(n)
        val ch = FloatArray(n)
        val cv = FloatArray(n)
        val cd = FloatArray(n)
        for (y in 0 until caH) {
            val r0 = 2 * y * cols
            val r1 = (2 * y + 1) * cols
            val outOff = y * caW
            for (x in 0 until caW) {
                val x2 = 2 * x
                val a = data[r0 + x2]
                val b = data[r0 + x2 + 1]
                val c = data[r1 + x2]
                val d = data[r1 + x2 + 1]
                ca[outOff + x] = (a + b + c + d) * 0.5f
                ch[outOff + x] = (a + b - c - d) * 0.5f
                cv[outOff + x] = (a - b + c - d) * 0.5f
                cd[outOff + x] = (a - b - c + d) * 0.5f
            }
        }
        return Subbands(ca, ch, cv, cd)
    }

    fun inverse(subbands: Subbands, caH: Int, caW: Int): FloatArray {
        val cols = caW * 2
        val out = FloatArray(caH * 2 * cols)
        for (y in 0 until caH) {
            val r0 = 2 * y * cols
            val r1 = (2 * y + 1) * cols
            val inOff = y * caW
            for (x in 0 until caW) {
                val i = inOff + x
                val x2 = 2 * x
                val a = subbands.ca[i]
                val h = subbands.ch[i]
                val v = subbands.cv[i]
                val d = subbands.cd[i]
                out[r0 + x2] = (a + h + v + d) * 0.5f
                out[r0 + x2 + 1] = (a + h - v - d) * 0.5f
                out[r1 + x2] = (a - h + v - d) * 0.5f
                out[r1 + x2 + 1] = (a - h - v + d) * 0.5f
            }
        }
        return out
    }
}
