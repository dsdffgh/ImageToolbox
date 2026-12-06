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

package com.t8rin.imagetoolbox.feature.watermark_detection.presentation

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.t8rin.imagetoolbox.core.domain.image.model.ImageFormat
import com.t8rin.imagetoolbox.core.resources.R
import com.t8rin.imagetoolbox.core.ui.utils.content_pickers.Picker
import com.t8rin.imagetoolbox.core.ui.utils.content_pickers.rememberImagePicker
import com.t8rin.imagetoolbox.core.ui.utils.helper.isPortraitOrientationAsState
import com.t8rin.imagetoolbox.core.ui.widget.AdaptiveLayoutScreen
import com.t8rin.imagetoolbox.core.ui.widget.buttons.BottomButtonsBlock
import com.t8rin.imagetoolbox.core.ui.widget.buttons.ZoomButton
import com.t8rin.imagetoolbox.core.ui.widget.dialogs.LoadingDialog
import com.t8rin.imagetoolbox.core.ui.widget.dialogs.OneTimeImagePickingDialog
import com.t8rin.imagetoolbox.core.ui.widget.dialogs.OneTimeSaveLocationSelectionDialog
import com.t8rin.imagetoolbox.core.ui.widget.image.AutoFilePicker
import com.t8rin.imagetoolbox.core.ui.widget.image.ImageContainer
import com.t8rin.imagetoolbox.core.ui.widget.image.ImageNotPickedWidget
import com.t8rin.imagetoolbox.core.ui.widget.image.ImagePager
import com.t8rin.imagetoolbox.core.ui.widget.other.TopAppBarEmoji
import com.t8rin.imagetoolbox.core.ui.widget.sheets.ZoomModalSheet
import com.t8rin.imagetoolbox.core.ui.widget.text.TopAppBarTitle
import com.t8rin.imagetoolbox.core.ui.widget.utils.AutoContentBasedColors
import com.t8rin.imagetoolbox.feature.watermark_detection.presentation.components.ExtractedWatermarkResultCard
import com.t8rin.imagetoolbox.feature.watermark_detection.presentation.components.ExtractionMethodSelector
import com.t8rin.imagetoolbox.feature.watermark_detection.presentation.screenLogic.WatermarkDetectionComponent
import com.t8rin.imagetoolbox.feature.watermarking.presentation.components.HiddenWatermarkInfo

@Composable
fun WatermarkDetectionContent(
    component: WatermarkDetectionComponent
) {
    AutoContentBasedColors(model = component.selectedUri)

    val imagePicker = rememberImagePicker { uri: Uri ->
        component.setUri(uri)
    }
    val pickImage = imagePicker::pickImage

    AutoFilePicker(
        onAutoPick = pickImage,
        isPickedAlready = component.initialUri != null
    )

    val isPortrait by isPortraitOrientationAsState()
    var showZoomSheet by rememberSaveable { mutableStateOf(false) }
    var previewImageUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingSaveUri by rememberSaveable { mutableStateOf<String?>(null) }

    AdaptiveLayoutScreen(
        isLoading = component.isImageLoading || component.isExtracting,
        shouldDisableBackHandler = true,
        title = {
            TopAppBarTitle(
                title = stringResource(R.string.watermark_extraction),
                input = component.selectedUri.takeIf { it != Uri.EMPTY },
                isLoading = component.isImageLoading || component.isExtracting,
                size = null
            )
        },
        onGoBack = component.onGoBack,
        topAppBarPersistentActions = {
            if (component.bitmap == null) TopAppBarEmoji()
            ZoomButton(
                onClick = { showZoomSheet = true },
                visible = component.bitmap != null
            )
        },
        actions = {},
        imagePreview = {
            ImageContainer(
                imageInside = isPortrait,
                showOriginal = false,
                previewBitmap = component.bitmap,
                originalBitmap = component.bitmap,
                isLoading = component.isImageLoading || component.isExtracting,
                shouldShowPreview = true
            )
        },
        controls = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                HiddenWatermarkInfo(
                    hiddenWatermark = component.currentHiddenWatermark,
                    isLoading = component.isCheckingHiddenWatermark,
                    onImageClick = { previewImageUri = it.uri.toUri() }
                )

                ExtractionMethodSelector(
                    method = component.method,
                    canExtract = component.bitmap != null,
                    isExtracting = component.isExtracting,
                    onMethodChange = component::updateMethod,
                    onExtract = component::extract
                )

                if (component.hasSearched) {
                    ExtractedWatermarkResultCard(
                        watermark = component.extractedWatermark,
                        onPreviewImage = { previewImageUri = it.toUri() },
                        onShareImage = component::shareUri,
                        onSaveImage = { pendingSaveUri = it }
                    )
                }
            }
        },
        buttons = {
            var showOneTimeImagePickingDialog by rememberSaveable { mutableStateOf(false) }
            BottomButtonsBlock(
                isNoData = component.bitmap == null,
                onSecondaryButtonClick = pickImage,
                isPrimaryButtonVisible = false,
                onPrimaryButtonClick = {},
                actions = {},
                onSecondaryButtonLongClick = { showOneTimeImagePickingDialog = true }
            )
            OneTimeImagePickingDialog(
                onDismiss = { showOneTimeImagePickingDialog = false },
                picker = Picker.Single,
                imagePicker = imagePicker,
                visible = showOneTimeImagePickingDialog
            )
        },
        noDataControls = {
            ImageNotPickedWidget(onPickImage = pickImage)
        },
        canShowScreenData = component.bitmap != null
    )

    OneTimeSaveLocationSelectionDialog(
        visible = pendingSaveUri != null,
        onDismiss = { pendingSaveUri = null },
        onSaveRequest = { locationUri ->
            pendingSaveUri?.let { imageUri ->
                component.saveExtractedImage(imageUri, locationUri)
            }
            pendingSaveUri = null
        },
        formatForFilenameSelection = ImageFormat.Png.Lossless
    )

    LoadingDialog(
        visible = component.isSaving,
        onCancelLoading = component::cancelSaving
    )

    ZoomModalSheet(
        data = component.bitmap,
        visible = showZoomSheet,
        onDismiss = { showZoomSheet = false }
    )

    ImagePager(
        visible = previewImageUri != null,
        selectedUri = previewImageUri,
        uris = listOfNotNull(previewImageUri),
        onNavigate = {
            previewImageUri = null
            component.onNavigate(it)
        },
        onUriSelected = { previewImageUri = it },
        onShare = { component.shareUri(it.toString()) },
        onDismiss = { previewImageUri = null }
    )
}
