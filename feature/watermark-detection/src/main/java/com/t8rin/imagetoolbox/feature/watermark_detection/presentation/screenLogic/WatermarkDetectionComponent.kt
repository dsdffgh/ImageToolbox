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

package com.t8rin.imagetoolbox.feature.watermark_detection.presentation.screenLogic

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.arkivanov.decompose.ComponentContext
import com.t8rin.imagetoolbox.core.domain.coroutines.DispatchersHolder
import com.t8rin.imagetoolbox.core.domain.image.ImageCompressor
import com.t8rin.imagetoolbox.core.domain.image.ImageGetter
import com.t8rin.imagetoolbox.core.domain.image.ImageShareProvider
import com.t8rin.imagetoolbox.core.domain.image.model.ImageFormat
import com.t8rin.imagetoolbox.core.domain.image.model.ImageInfo
import com.t8rin.imagetoolbox.core.domain.image.model.Quality
import com.t8rin.imagetoolbox.core.domain.saving.FileController
import com.t8rin.imagetoolbox.core.domain.saving.model.ImageSaveTarget
import com.t8rin.imagetoolbox.core.domain.saving.model.onSuccess
import com.t8rin.imagetoolbox.core.domain.utils.smartJob
import com.t8rin.imagetoolbox.core.ui.utils.BaseComponent
import com.t8rin.imagetoolbox.core.ui.utils.helper.AppToastHost
import com.t8rin.imagetoolbox.core.ui.utils.navigation.Screen
import com.t8rin.imagetoolbox.core.ui.utils.state.update
import com.t8rin.imagetoolbox.feature.watermarking.domain.HiddenWatermark
import com.t8rin.imagetoolbox.feature.watermarking.domain.WatermarkApplier
import com.t8rin.imagetoolbox.feature.watermarking.domain.WatermarkExtractionMethod
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

class WatermarkDetectionComponent @AssistedInject internal constructor(
    @Assisted componentContext: ComponentContext,
    @Assisted val initialUri: Uri?,
    @Assisted val onGoBack: () -> Unit,
    @Assisted val onNavigate: (Screen) -> Unit,
    private val watermarkApplier: WatermarkApplier<Bitmap>,
    private val imageGetter: ImageGetter<Bitmap>,
    private val imageCompressor: ImageCompressor<Bitmap>,
    private val shareProvider: ImageShareProvider<Bitmap>,
    private val fileController: FileController,
    dispatchersHolder: DispatchersHolder
) : BaseComponent(dispatchersHolder, componentContext) {

    init {
        debounce {
            initialUri?.let(::setUri)
        }
    }

    private val _selectedUri = mutableStateOf(Uri.EMPTY)
    val selectedUri: Uri by _selectedUri

    private val _bitmap: MutableState<Bitmap?> = mutableStateOf(null)
    val bitmap: Bitmap? by _bitmap

    private val _method = mutableStateOf<WatermarkExtractionMethod>(WatermarkExtractionMethod.AndroidWm())
    val method: WatermarkExtractionMethod by _method

    private val _extractedWatermark: MutableState<HiddenWatermark?> = mutableStateOf(null)
    val extractedWatermark: HiddenWatermark? by _extractedWatermark

    private val _hasSearched = mutableStateOf(false)
    val hasSearched: Boolean by _hasSearched

    private val _isExtracting = mutableStateOf(false)
    val isExtracting: Boolean by _isExtracting

    private val _isSaving = mutableStateOf(false)
    val isSaving: Boolean by _isSaving

    private val _currentHiddenWatermark: MutableState<HiddenWatermark?> = mutableStateOf(null)
    val currentHiddenWatermark: HiddenWatermark? by _currentHiddenWatermark

    private val _isCheckingHiddenWatermark = mutableStateOf(false)
    val isCheckingHiddenWatermark: Boolean by _isCheckingHiddenWatermark

    private var hiddenWatermarkJob: Job? by smartJob {
        _isCheckingHiddenWatermark.update { false }
    }

    private var extractionJob: Job? by smartJob {
        _isExtracting.update { false }
    }

    private var savingJob: Job? by smartJob {
        _isSaving.update { false }
    }

    fun setUri(uri: Uri) {
        if (uri == Uri.EMPTY) return
        extractionJob?.cancel()
        componentScope.launch {
            _selectedUri.update { uri }
            _isImageLoading.update { true }
            _extractedWatermark.update { null }
            _hasSearched.update { false }
            _currentHiddenWatermark.update { null }
            imageGetter.getImageAsync(
                uri = uri.toString(),
                originalSize = true,
                onGetImage = { data ->
                    _bitmap.update { data.image }
                    _isImageLoading.update { false }
                    probeHiddenWatermark(data.image)
                },
                onFailure = {
                    _isImageLoading.update { false }
                    AppToastHost.showFailureToast(it)
                }
            )
        }
    }

    fun updateMethod(newMethod: WatermarkExtractionMethod) {
        if (_method.value == newMethod) return
        _method.update { newMethod }
        _hasSearched.update { false }
        _extractedWatermark.update { null }
    }

    fun extract() {
        val targetBitmap = bitmap ?: return
        val currentMethod = method
        extractionJob = componentScope.launch {
            _isExtracting.update { true }
            _hasSearched.update { false }
            _extractedWatermark.update { null }
            withContext(defaultDispatcher) {
                watermarkApplier.extractHiddenWatermark(
                    image = targetBitmap,
                    method = currentMethod
                )
            }.onSuccess { result ->
                _extractedWatermark.update { result }
                _hasSearched.update { true }
            }.onFailure { throwable ->
                AppToastHost.showFailureToast(throwable)
            }
            _isExtracting.update { false }
        }
    }

    fun shareUri(uri: String) {
        componentScope.launch {
            shareProvider.shareUri(
                uri = uri,
                onComplete = AppToastHost::showConfetti
            )
        }
    }

    fun saveExtractedImage(
        uri: String,
        oneTimeSaveLocationUri: String?
    ) {
        savingJob = trackProgress {
            _isSaving.update { true }
            imageGetter.getImage(data = uri, originalSize = true)?.let { image ->
                val imageInfo = ImageInfo(
                    width = image.width,
                    height = image.height,
                    imageFormat = ImageFormat.Png.Lossless,
                    quality = Quality.Base(),
                    originalUri = uri
                )
                parseSaveResult(
                    fileController.save(
                        saveTarget = ImageSaveTarget(
                            imageInfo = imageInfo,
                            metadata = null,
                            originalUri = uri,
                            sequenceNumber = null,
                            data = imageCompressor.compressAndTransform(
                                image = image,
                                imageInfo = imageInfo
                            )
                        ),
                        keepOriginalMetadata = false,
                        oneTimeSaveLocationUri = oneTimeSaveLocationUri
                    ).onSuccess(::registerSave)
                )
            }
            _isSaving.update { false }
        }
    }

    fun cancelSaving() {
        savingJob?.cancel()
        savingJob = null
        _isSaving.update { false }
    }

    private fun probeHiddenWatermark(bmp: Bitmap) {
        _isCheckingHiddenWatermark.update { true }
        hiddenWatermarkJob = componentScope.launch {
            val detected = withContext(defaultDispatcher) {
                watermarkApplier.checkHiddenWatermark(bmp)
            }
            _currentHiddenWatermark.update { detected }
            _isCheckingHiddenWatermark.update { false }
        }
    }

    @AssistedFactory
    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            initialUri: Uri?,
            onGoBack: () -> Unit,
            onNavigate: (Screen) -> Unit,
        ): WatermarkDetectionComponent
    }
}
