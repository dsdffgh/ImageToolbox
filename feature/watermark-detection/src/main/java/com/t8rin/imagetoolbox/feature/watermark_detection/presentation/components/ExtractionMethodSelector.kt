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

package com.t8rin.imagetoolbox.feature.watermark_detection.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.t8rin.imagetoolbox.core.resources.R
import com.t8rin.imagetoolbox.core.ui.widget.enhanced.EnhancedButton
import com.t8rin.imagetoolbox.core.ui.widget.enhanced.EnhancedButtonGroup
import com.t8rin.imagetoolbox.core.ui.widget.enhanced.EnhancedLoadingIndicator
import com.t8rin.imagetoolbox.core.ui.widget.modifier.ShapeDefaults
import com.t8rin.imagetoolbox.core.ui.widget.modifier.container
import com.t8rin.imagetoolbox.core.ui.widget.text.RoundedTextField
import com.t8rin.imagetoolbox.feature.watermarking.domain.AndroidWmMode
import com.t8rin.imagetoolbox.feature.watermarking.domain.BlindPayloadType
import com.t8rin.imagetoolbox.feature.watermarking.domain.WatermarkExtractionMethod

@Composable
internal fun ExtractionMethodSelector(
    method: WatermarkExtractionMethod,
    canExtract: Boolean,
    isExtracting: Boolean,
    onMethodChange: (WatermarkExtractionMethod) -> Unit,
    onExtract: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedMethodIndex = if (method is WatermarkExtractionMethod.AndroidWm) 0 else 1

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EnhancedButtonGroup(
            modifier = Modifier.container(shape = ShapeDefaults.large),
            enabled = true,
            title = stringResource(R.string.watermark_algorithm),
            items = listOf(
                stringResource(R.string.android_wm),
                stringResource(R.string.watermark_method_blind_dwt)
            ),
            selectedIndex = selectedMethodIndex,
            onIndexChange = { index ->
                onMethodChange(
                    if (index == 0) WatermarkExtractionMethod.AndroidWm()
                    else WatermarkExtractionMethod.BlindDwtDctSvd()
                )
            },
            inactiveButtonColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )

        AnimatedContent(
            targetState = method::class,
            transitionSpec = { fadeIn() togetherWith fadeOut() }
        ) { targetClass ->
            when (targetClass) {
                WatermarkExtractionMethod.AndroidWm::class -> {
                    val androidMethod = method as? WatermarkExtractionMethod.AndroidWm
                        ?: return@AnimatedContent
                    AndroidWmOptionsCard(
                        mode = androidMethod.mode,
                        onModeChange = { onMethodChange(androidMethod.copy(mode = it)) }
                    )
                }

                WatermarkExtractionMethod.BlindDwtDctSvd::class -> {
                    val blindMethod = method as? WatermarkExtractionMethod.BlindDwtDctSvd
                        ?: return@AnimatedContent
                    BlindExtractionOptionsCard(
                        params = blindMethod,
                        onParamsChange = onMethodChange
                    )
                }
            }
        }

        EnhancedButton(
            enabled = canExtract && !isExtracting,
            onClick = onExtract,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isExtracting) {
                EnhancedLoadingIndicator()
            } else {
                Text(stringResource(R.string.extract))
            }
        }
    }
}

@Composable
private fun AndroidWmOptionsCard(
    mode: AndroidWmMode,
    onModeChange: (AndroidWmMode) -> Unit
) {
    EnhancedButtonGroup(
        modifier = Modifier.container(shape = ShapeDefaults.large),
        enabled = true,
        title = stringResource(R.string.detection_method),
        items = AndroidWmMode.entries.map { entry ->
            when (entry) {
                AndroidWmMode.Auto -> stringResource(R.string.auto)
                AndroidWmMode.LSB -> stringResource(R.string.watermark_method_lsb)
                AndroidWmMode.FrequencyDomain -> stringResource(R.string.watermark_method_fd)
            }
        },
        selectedIndex = AndroidWmMode.entries.indexOf(mode),
        onIndexChange = { index ->
            AndroidWmMode.entries.getOrNull(index)?.let(onModeChange)
        },
        inactiveButtonColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}

@Composable
private fun BlindExtractionOptionsCard(
    params: WatermarkExtractionMethod.BlindDwtDctSvd,
    onParamsChange: (WatermarkExtractionMethod.BlindDwtDctSvd) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .container(shape = ShapeDefaults.large)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EnhancedButtonGroup(
            modifier = Modifier.container(
                shape = ShapeDefaults.default,
                color = MaterialTheme.colorScheme.surface
            ),
            enabled = true,
            title = stringResource(R.string.extraction_payload),
            items = listOf(
                stringResource(R.string.text),
                stringResource(R.string.image)
            ),
            selectedIndex = BlindPayloadType.entries.indexOf(params.payloadType),
            onIndexChange = { index ->
                BlindPayloadType.entries.getOrNull(index)?.let { type ->
                    onParamsChange(params.copy(payloadType = type))
                }
            },
            inactiveButtonColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NumericInputField(
                value = params.passwordImg,
                label = stringResource(R.string.image_seed),
                onValueChange = { onParamsChange(params.copy(passwordImg = it)) },
                modifier = Modifier.weight(1f)
            )
            NumericInputField(
                value = params.passwordWm,
                label = stringResource(R.string.watermark_seed),
                onValueChange = { onParamsChange(params.copy(passwordWm = it)) },
                modifier = Modifier.weight(1f)
            )
        }

        if (params.payloadType == BlindPayloadType.Text) {
            NumericInputField(
                value = params.bitLength,
                label = stringResource(R.string.wm_bit_length),
                onValueChange = { onParamsChange(params.copy(bitLength = it.coerceAtLeast(1))) },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NumericInputField(
                    value = params.width,
                    label = stringResource(R.string.wm_width),
                    onValueChange = { onParamsChange(params.copy(width = it.coerceAtLeast(1))) },
                    modifier = Modifier.weight(1f)
                )
                NumericInputField(
                    value = params.height,
                    label = stringResource(R.string.wm_height),
                    onValueChange = { onParamsChange(params.copy(height = it.coerceAtLeast(1))) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun NumericInputField(
    value: Int,
    label: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by remember { mutableStateOf(value.toString()) }
    LaunchedEffect(value) {
        if (text.toIntOrNull() != value) {
            text = value.toString()
        }
    }
    RoundedTextField(
        modifier = modifier,
        value = text,
        onValueChange = { input ->
            val filtered = input.filter(Char::isDigit)
            text = filtered
            filtered.toIntOrNull()?.let(onValueChange)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}
