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

package com.t8rin.imagetoolbox.feature.filters.data.model

import android.graphics.Bitmap
import com.t8rin.imagetoolbox.core.domain.model.IntegerSize
import com.t8rin.imagetoolbox.core.filters.domain.model.Filter
import com.t8rin.imagetoolbox.core.filters.domain.model.Filter.NoiseResidual.Value
import com.t8rin.imagetoolbox.core.filters.domain.model.FilterInfo
import com.t8rin.imagetoolbox.core.filters.domain.model.enums.NoiseResidualChannel
import com.t8rin.imagetoolbox.core.ksp.annotations.FilterDefinition
import com.t8rin.imagetoolbox.core.ksp.annotations.FilterGroups
import com.t8rin.imagetoolbox.core.resources.R
import com.t8rin.imagetoolbox.feature.filters.data.transformation.FilterTransformation
import com.t8rin.imagetoolbox.feature.filters.data.utils.toOpenCvChannel
import com.t8rin.opencv_tools.forensics.ImageForensics
import kotlin.math.roundToInt

@FilterDefinition(group = FilterGroups.EFFECTS)
internal class NoiseResidualFilter(
    override val value: Value
) : FilterTransformation, Filter.NoiseResidual {

    override suspend fun transform(
        input: Bitmap,
        size: IntegerSize
    ): Bitmap = ImageForensics.noiseResidual(
        input = input,
        kernelSize = 2 * value.radius.roundToInt() + 1,
        amplification = value.gain,
        channel = value.channel.toOpenCvChannel()
    )

    companion object : Filter.Schema.Structured<Value> {
        override val info = FilterInfo(
            R.string.noise_residual,
            R.string.filter_help_noise_residual
        )

        override val parameters = structuredParameters {
            Value::radius.float(R.string.radius, 3f, 1f..7f, roundTo = 0)
            Value::gain.float(R.string.gain, 15f, 1f..40f, roundTo = 0)
            Value::channel.enum(
                R.string.channel,
                label = { it.label }
            ) { NoiseResidualChannel.RGB }
        }
    }
}
