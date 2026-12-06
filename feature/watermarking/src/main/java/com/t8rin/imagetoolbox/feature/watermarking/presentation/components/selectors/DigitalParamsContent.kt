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

package com.t8rin.imagetoolbox.feature.watermarking.presentation.components.selectors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import com.t8rin.imagetoolbox.core.resources.Icons
import com.t8rin.imagetoolbox.core.resources.R
import com.t8rin.imagetoolbox.core.resources.icons.DisabledVisible
import com.t8rin.imagetoolbox.core.ui.widget.enhanced.EnhancedButtonGroup
import com.t8rin.imagetoolbox.core.ui.widget.modifier.ShapeDefaults
import com.t8rin.imagetoolbox.core.ui.widget.modifier.container
import com.t8rin.imagetoolbox.core.ui.widget.preferences.PreferenceRowSwitch
import com.t8rin.imagetoolbox.core.ui.widget.text.RoundedTextField
import com.t8rin.imagetoolbox.feature.watermarking.domain.DigitalParams
import com.t8rin.imagetoolbox.feature.watermarking.domain.DigitalWatermarkMethod
import com.t8rin.imagetoolbox.feature.watermarking.domain.WatermarkParams
import com.t8rin.imagetoolbox.feature.watermarking.domain.copy
import com.t8rin.imagetoolbox.feature.watermarking.domain.digitalParams
import com.t8rin.imagetoolbox.feature.watermarking.domain.isStamp

@Composable
internal fun DigitalParamsContent(
    params: WatermarkParams,
    onValueChange: (WatermarkParams) -> Unit
) {
    val digitalParams = params.watermarkingType.digitalParams()
    val isInvisible = digitalParams?.isInvisible == true

    AnimatedVisibility(
        visible = !params.watermarkingType.isStamp(),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Column {
            PreferenceRowSwitch(
                title = stringResource(id = R.string.invisible_mode),
                subtitle = stringResource(id = R.string.invisible_mode_sub),
                checked = isInvisible,
                startIcon = Icons.Rounded.DisabledVisible,
                onClick = {
                    onValueChange(
                        params.copy(
                            digitalParams = digitalParams?.copy(
                                isInvisible = !isInvisible
                            )
                        )
                    )
                },
                shape = if (isInvisible) ShapeDefaults.top else ShapeDefaults.bottom,
                containerColor = MaterialTheme.colorScheme.surface
            )
            AnimatedVisibility(visible = isInvisible) {
                digitalParams?.let { dp ->
                    InvisibleMethodControls(
                        digitalParams = dp,
                        onDigitalParamsChange = { updated ->
                            onValueChange(params.copy(digitalParams = updated))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun InvisibleMethodControls(
    digitalParams: DigitalParams,
    onDigitalParamsChange: (DigitalParams) -> Unit
) {
    val isBlind = digitalParams.method == DigitalWatermarkMethod.BlindDwtDctSvd

    Column(
        modifier = Modifier.padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        EnhancedButtonGroup(
            modifier = Modifier.container(
                shape = if (isBlind) ShapeDefaults.center else ShapeDefaults.bottom,
                color = MaterialTheme.colorScheme.surface
            ),
            enabled = true,
            title = stringResource(R.string.watermark_algorithm),
            items = DigitalWatermarkMethod.entries.map { method ->
                when (method) {
                    DigitalWatermarkMethod.LSB -> stringResource(R.string.watermark_method_lsb)
                    DigitalWatermarkMethod.FrequencyDomain -> stringResource(R.string.watermark_method_fd)
                    DigitalWatermarkMethod.BlindDwtDctSvd -> stringResource(R.string.watermark_method_blind_dwt)
                }
            },
            selectedIndex = DigitalWatermarkMethod.entries.indexOf(digitalParams.method),
            onIndexChange = { index ->
                DigitalWatermarkMethod.entries.getOrNull(index)?.let { method ->
                    onDigitalParamsChange(digitalParams.copy(method = method))
                }
            },
            inactiveButtonColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
        AnimatedVisibility(visible = isBlind) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .container(
                        shape = ShapeDefaults.bottom,
                        color = MaterialTheme.colorScheme.surface,
                        resultPadding = 12.dp
                    ),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SeedTextField(
                    value = digitalParams.passwordImg,
                    label = stringResource(R.string.image_seed),
                    onValueChange = { onDigitalParamsChange(digitalParams.copy(passwordImg = it)) },
                    modifier = Modifier.weight(1f)
                )
                SeedTextField(
                    value = digitalParams.passwordWm,
                    label = stringResource(R.string.watermark_seed),
                    onValueChange = { onDigitalParamsChange(digitalParams.copy(passwordWm = it)) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SeedTextField(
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