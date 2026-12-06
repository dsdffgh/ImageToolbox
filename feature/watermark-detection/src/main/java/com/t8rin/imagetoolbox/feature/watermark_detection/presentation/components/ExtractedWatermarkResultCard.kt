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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.t8rin.imagetoolbox.core.resources.Icons
import com.t8rin.imagetoolbox.core.resources.R
import com.t8rin.imagetoolbox.core.resources.icons.ContentCopy
import com.t8rin.imagetoolbox.core.resources.icons.Info
import com.t8rin.imagetoolbox.core.ui.utils.helper.Clipboard
import com.t8rin.imagetoolbox.core.ui.widget.enhanced.EnhancedButton
import com.t8rin.imagetoolbox.core.ui.widget.image.Picture
import com.t8rin.imagetoolbox.core.ui.widget.modifier.ShapeDefaults
import com.t8rin.imagetoolbox.core.ui.widget.modifier.container
import com.t8rin.imagetoolbox.core.ui.widget.other.InfoContainer
import com.t8rin.imagetoolbox.core.ui.widget.preferences.PreferenceItemDefaults
import com.t8rin.imagetoolbox.core.ui.widget.preferences.PreferenceItemOverload
import com.t8rin.imagetoolbox.feature.watermarking.domain.HiddenWatermark

@Composable
internal fun ExtractedWatermarkResultCard(
    watermark: HiddenWatermark?,
    onPreviewImage: (String) -> Unit,
    onShareImage: (String) -> Unit,
    onSaveImage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (watermark) {
        is HiddenWatermark.Text -> ExtractedTextCard(
            text = watermark.text,
            modifier = modifier
        )

        is HiddenWatermark.Image -> ExtractedImageCard(
            uri = watermark.uri,
            onPreview = { onPreviewImage(watermark.uri) },
            onShare = { onShareImage(watermark.uri) },
            onSave = { onSaveImage(watermark.uri) },
            modifier = modifier
        )

        null -> InfoContainer(
            text = stringResource(R.string.no_hidden_watermark_found),
            modifier = modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ExtractedTextCard(
    text: String,
    modifier: Modifier = Modifier
) {
    PreferenceItemOverload(
        title = stringResource(R.string.hidden_watermark_text_detected),
        subtitle = text,
        onClick = { Clipboard.copy(text) },
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
        titleFontStyle = PreferenceItemDefaults.TitleFontStyleSmall,
        startIcon = {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null
            )
        },
        endIcon = {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = stringResource(R.string.copy)
            )
        },
        modifier = modifier.fillMaxWidth(),
        shape = ShapeDefaults.large
    )
}

@Composable
private fun ExtractedImageCard(
    uri: String,
    onPreview: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .container(shape = ShapeDefaults.large)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Picture(
            model = uri,
            contentDescription = stringResource(R.string.hidden_watermark_image_detected),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(ShapeDefaults.default)
                .clickable(onClick = onPreview)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EnhancedButton(
                onClick = onShare,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.share))
            }
            EnhancedButton(
                onClick = onSave,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.save))
            }
        }
    }
}
