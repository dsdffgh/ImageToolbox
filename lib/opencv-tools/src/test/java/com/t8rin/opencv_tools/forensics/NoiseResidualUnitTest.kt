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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class NoiseResidualUnitTest {

    @Test
    fun uniformImageProducesMidGrayResidualAcrossChannels() {
        val raw = byteArrayOf(40, 80, 120, 40, 80, 120)
        val blurred = raw.copyOf()

        for (channel in NoiseResidualChannel.entries) {
            val out = NoiseResidualMapper.mapResidualsToRgba(
                rawRgb = raw,
                blurredRgb = blurred,
                amplification = 15f,
                channel = channel
            )
            val expected = byteArrayOf(
                128.toByte(), 128.toByte(), 128.toByte(), 255.toByte(),
                128.toByte(), 128.toByte(), 128.toByte(), 255.toByte()
            )
            assertArrayEquals(expected, out)
        }
    }

    @Test
    fun residualMapperIsolatesChannelsAndClampsExtremes() {
        val raw = byteArrayOf(110, 96, 80)
        val blurred = byteArrayOf(100, 100, 100)

        val rgb = NoiseResidualMapper.mapResidualsToRgba(raw, blurred, 10f, NoiseResidualChannel.RGB)
        assertEquals(228, rgb[0].toInt() and 0xFF)
        assertEquals(88, rgb[1].toInt() and 0xFF)
        assertEquals(0, rgb[2].toInt() and 0xFF)
        assertEquals(255, rgb[3].toInt() and 0xFF)

        val redOnly = NoiseResidualMapper.mapResidualsToRgba(raw, blurred, 20f, NoiseResidualChannel.RED)
        assertEquals(255, redOnly[0].toInt() and 0xFF)
        assertEquals(255, redOnly[1].toInt() and 0xFF)
        assertEquals(255, redOnly[2].toInt() and 0xFF)

        val greenOnly = NoiseResidualMapper.mapResidualsToRgba(raw, blurred, 10f, NoiseResidualChannel.GREEN)
        assertEquals(88, greenOnly[0].toInt() and 0xFF)

        val blueOnly = NoiseResidualMapper.mapResidualsToRgba(raw, blurred, 10f, NoiseResidualChannel.BLUE)
        assertEquals(0, blueOnly[0].toInt() and 0xFF)
    }
}
