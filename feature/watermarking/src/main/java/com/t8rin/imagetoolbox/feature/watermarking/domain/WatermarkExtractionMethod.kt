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

package com.t8rin.imagetoolbox.feature.watermarking.domain

enum class AndroidWmMode {
    Auto,
    LSB,
    FrequencyDomain
}

enum class BlindPayloadType {
    Text,
    Image
}

sealed interface WatermarkExtractionMethod {
    data class AndroidWm(
        val mode: AndroidWmMode = AndroidWmMode.Auto
    ) : WatermarkExtractionMethod

    data class BlindDwtDctSvd(
        val payloadType: BlindPayloadType = BlindPayloadType.Text,
        val passwordImg: Int = 1,
        val passwordWm: Int = 1,
        val bitLength: Int = 64,
        val width: Int = 64,
        val height: Int = 64
    ) : WatermarkExtractionMethod
}
