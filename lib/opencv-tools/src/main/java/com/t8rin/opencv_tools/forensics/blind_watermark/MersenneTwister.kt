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

/**
 * NumPy-compatible MT19937 pseudo-random generator for reproducible bit/block permutations
 * matching `np.random.RandomState(seed)`.
 */
internal class MersenneTwister(seed: Long) {
    private val mt = LongArray(N)
    private var mti = N + 1

    init {
        initGenrand(seed and 0xFFFFFFFFL)
    }

    private fun initGenrand(seed: Long) {
        mt[0] = seed and 0xFFFFFFFFL
        for (i in 1 until N) {
            mt[i] = 1812433253L * (mt[i - 1] xor (mt[i - 1] ushr 30)) + i and 0xFFFFFFFFL
        }
        mti = N
    }

    fun nextUInt32(): Long {
        if (mti >= N) twist()
        var y = mt[mti++]
        y = y xor (y ushr 11)
        y = y xor (y shl 7 and 0x9D2C5680L)
        y = y xor (y shl 15 and 0xEFC60000L)
        y = y xor (y ushr 18)
        return y and 0xFFFFFFFFL
    }

    private fun twist() {
        for (kk in 0 until N - M) {
            val y = (mt[kk] and UPPER_MASK) or (mt[kk + 1] and LOWER_MASK)
            mt[kk] = mt[kk + M] xor (y ushr 1) xor if (y and 1L != 0L) MATRIX_A else 0L
        }
        for (kk in N - M until N - 1) {
            val y = (mt[kk] and UPPER_MASK) or (mt[kk + 1] and LOWER_MASK)
            mt[kk] = mt[kk + (M - N)] xor (y ushr 1) xor if (y and 1L != 0L) MATRIX_A else 0L
        }
        val y = (mt[N - 1] and UPPER_MASK) or (mt[0] and LOWER_MASK)
        mt[N - 1] = mt[M - 1] xor (y ushr 1) xor if (y and 1L != 0L) MATRIX_A else 0L
        mti = 0
    }

    /** Matches NumPy `rk_double`: 53-bit IEEE-754 uniform float in `[0, 1)`. */
    fun nextDouble(): Double {
        val a = nextUInt32() ushr 5
        val b = nextUInt32() ushr 6
        return (a * 67108864.0 + b) / 9007199254740992.0
    }

    /** Matches `RandomState.randint` bounded integer via bit-mask rejection sampling. */
    private fun nextBounded(off: Int): Int {
        if (off <= 0) return 0
        var mask = off
        mask = mask or (mask ushr 1)
        mask = mask or (mask ushr 2)
        mask = mask or (mask ushr 4)
        mask = mask or (mask ushr 8)
        mask = mask or (mask ushr 16)
        while (true) {
            val value = nextUInt32().toInt() and mask
            if (value <= off) return value
        }
    }

    fun shuffle(arr: IntArray) {
        for (i in arr.size - 1 downTo 1) {
            val j = nextBounded(i)
            val tmp = arr[i]
            arr[i] = arr[j]
            arr[j] = tmp
        }
    }

    fun randomArgsortRows(rows: Int, cols: Int): Array<IntArray> = Array(rows) {
        val vals = DoubleArray(cols) { nextDouble() }
        IntArray(cols) { it }.apply {
            val sorted = sortedWith { a, b -> vals[a].compareTo(vals[b]) }
            for (k in indices) this[k] = sorted[k]
        }
    }

    private companion object {
        const val N = 624
        const val M = 397
        const val MATRIX_A = 0x9908B0DFL
        const val UPPER_MASK = 0x80000000L
        const val LOWER_MASK = 0x7FFFFFFFL
    }
}
