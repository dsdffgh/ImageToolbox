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

@file:Suppress("UnnecessaryVariable")

package com.t8rin.imagetoolbox.feature.watermarking.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuffXfermode
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.applyCanvas
import coil3.transform.RoundedCornersTransformation
import com.t8rin.imagetoolbox.core.data.image.utils.drawBitmap
import com.t8rin.imagetoolbox.core.data.image.utils.toAndroidBlendMode
import com.t8rin.imagetoolbox.core.data.image.utils.toPorterDuffMode
import com.t8rin.imagetoolbox.core.data.utils.asDomain
import com.t8rin.imagetoolbox.core.domain.coroutines.DispatchersHolder
import com.t8rin.imagetoolbox.core.domain.image.ImageGetter
import com.t8rin.imagetoolbox.core.domain.image.ImageScaler
import com.t8rin.imagetoolbox.core.domain.image.ImageShareProvider
import com.t8rin.imagetoolbox.core.domain.image.ImageTransformer
import com.t8rin.imagetoolbox.core.domain.image.model.BlendingMode
import com.t8rin.imagetoolbox.core.domain.image.model.ImageFormat
import com.t8rin.imagetoolbox.core.domain.image.model.ImageInfo
import com.t8rin.imagetoolbox.core.domain.image.model.ResizeType
import com.t8rin.imagetoolbox.core.domain.model.IntegerSize
import com.t8rin.imagetoolbox.core.domain.model.Position
import com.t8rin.imagetoolbox.core.domain.utils.runSuspendCatching
import com.t8rin.imagetoolbox.core.domain.utils.timestamp
import com.t8rin.imagetoolbox.core.utils.makeLog
import com.t8rin.imagetoolbox.core.utils.toTypeface
import com.t8rin.imagetoolbox.feature.watermarking.domain.AndroidWmMode
import com.t8rin.imagetoolbox.feature.watermarking.domain.BlindPayloadType
import com.t8rin.imagetoolbox.feature.watermarking.domain.DigitalParams
import com.t8rin.imagetoolbox.feature.watermarking.domain.DigitalWatermarkMethod
import com.t8rin.imagetoolbox.feature.watermarking.domain.HiddenWatermark
import com.t8rin.imagetoolbox.feature.watermarking.domain.TextParams
import com.t8rin.imagetoolbox.feature.watermarking.domain.WatermarkApplier
import com.t8rin.imagetoolbox.feature.watermarking.domain.WatermarkExtractionMethod
import com.t8rin.imagetoolbox.feature.watermarking.domain.WatermarkParams
import com.t8rin.imagetoolbox.feature.watermarking.domain.WatermarkingType
import com.t8rin.opencv_tools.forensics.blind_watermark.BlindWatermarkEngine
import com.watermark.androidwm.WatermarkBuilder
import com.watermark.androidwm.WatermarkDetector
import com.watermark.androidwm.bean.WatermarkImage
import com.watermark.androidwm.bean.WatermarkText
import com.watermark.androidwm.listener.BuildFinishListener
import com.watermark.androidwm.listener.DetectFinishListener
import com.watermark.androidwm.task.DetectionReturnValue
import com.watermark.androidwm.utils.BitmapUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.math.roundToInt

internal class AndroidWatermarkApplier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val imageGetter: ImageGetter<Bitmap>,
    private val imageScaler: ImageScaler<Bitmap>,
    private val imageTransformer: ImageTransformer<Bitmap>,
    private val shareProvider: ImageShareProvider<Bitmap>,
    dispatchersHolder: DispatchersHolder,
) : DispatchersHolder by dispatchersHolder, WatermarkApplier<Bitmap> {

    override suspend fun applyWatermark(
        image: Bitmap,
        originalSize: Boolean,
        params: WatermarkParams
    ): Bitmap? = withContext(defaultDispatcher) {
        when (val type = params.watermarkingType) {
            is WatermarkingType.Text -> applyTextWatermark(image, originalSize, params, type)

            is WatermarkingType.Image -> applyImageWatermark(image, originalSize, params, type)

            is WatermarkingType.Stamp.Text -> {
                drawStamp(
                    image = image,
                    alpha = params.alpha,
                    overlayMode = params.overlayMode,
                    position = type.position,
                    params = type.params,
                    text = type.text,
                    padding = type.padding
                )
            }

            is WatermarkingType.Stamp.Time -> {
                drawStamp(
                    image = image,
                    alpha = params.alpha,
                    overlayMode = params.overlayMode,
                    position = type.position,
                    params = type.params,
                    text = timestamp(type.format),
                    padding = type.padding
                )
            }
        }
    }

    override suspend fun checkHiddenWatermark(
        image: Bitmap
    ): HiddenWatermark? = detectAndroidWm(image = image, isLSB = null).getOrNull()

    override suspend fun extractHiddenWatermark(
        image: Bitmap,
        method: WatermarkExtractionMethod
    ): Result<HiddenWatermark?> = withContext(defaultDispatcher) {
        when (method) {
            is WatermarkExtractionMethod.AndroidWm -> {
                val isLsb = when (method.mode) {
                    AndroidWmMode.Auto -> null
                    AndroidWmMode.LSB -> true
                    AndroidWmMode.FrequencyDomain -> false
                }
                detectAndroidWm(image = image, isLSB = isLsb)
            }

            is WatermarkExtractionMethod.BlindDwtDctSvd -> extractBlindWatermark(image, method)
        }
    }

    private suspend fun applyTextWatermark(
        image: Bitmap,
        originalSize: Boolean,
        params: WatermarkParams,
        type: WatermarkingType.Text
    ): Bitmap? {
        if (type.digitalParams.isInvisible && type.digitalParams.method == DigitalWatermarkMethod.BlindDwtDctSvd) {
            return runSuspendCatching {
                BlindWatermarkEngine.embedText(
                    input = image,
                    text = type.text,
                    passwordImg = type.digitalParams.passwordImg,
                    passwordWm = type.digitalParams.passwordWm
                )
            }.getOrNull()
        }
        return WatermarkBuilder
            .create(context, image, !originalSize)
            .loadWatermarkText(
                WatermarkText(type.text)
                    .setPositionX(params.positionX.toDouble())
                    .setPositionY(params.positionY.toDouble())
                    .setRotation(params.rotation.toDouble())
                    .setTextAlpha((params.alpha * 255).roundToInt())
                    .setTextSize(type.params.size.toDouble())
                    .setBackgroundColor(type.params.backgroundColor)
                    .setTextColor(type.params.color)
                    .apply { type.params.font.toTypeface()?.let(::setTextTypeface) }
                    .setTextStyle(Paint.Style.FILL)
            )
            .applyOverlayParams(params)
            .generateImage(type.digitalParams)
    }

    private suspend fun applyImageWatermark(
        image: Bitmap,
        originalSize: Boolean,
        params: WatermarkParams,
        type: WatermarkingType.Image
    ): Bitmap? {
        if (type.digitalParams.isInvisible && type.digitalParams.method == DigitalWatermarkMethod.BlindDwtDctSvd) {
            val wmBitmap = imageGetter.getImage(
                data = type.imageData,
                size = IntegerSize(64, 64)
            ) ?: return null
            return runSuspendCatching {
                BlindWatermarkEngine.embedImage(
                    input = image,
                    watermark = wmBitmap,
                    passwordImg = type.digitalParams.passwordImg,
                    passwordWm = type.digitalParams.passwordWm
                )
            }.getOrNull()
        }
        return imageGetter.getImage(
            data = type.imageData,
            size = IntegerSize(
                (image.width * type.size).toInt(),
                (image.height * type.size).toInt()
            )
        )?.let { watermarkSource ->
            WatermarkBuilder
                .create(context, image, !originalSize)
                .loadWatermarkImage(
                    WatermarkImage(watermarkSource)
                        .setPositionX(params.positionX.toDouble())
                        .setPositionY(params.positionY.toDouble())
                        .setRotation(params.rotation.toDouble())
                        .setImageAlpha((params.alpha * 255).roundToInt())
                        .setSize(type.size.toDouble())
                )
                .applyOverlayParams(params)
                .generateImage(type.digitalParams)
        }
    }

    private fun WatermarkBuilder.applyOverlayParams(params: WatermarkParams): WatermarkBuilder =
        setTileMode(params.isRepeated).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setBlendMode(params.overlayMode.toAndroidBlendMode())
            } else {
                setPorterDuffMode(params.overlayMode.toPorterDuffMode())
            }
        }

    private suspend fun extractBlindWatermark(
        image: Bitmap,
        method: WatermarkExtractionMethod.BlindDwtDctSvd
    ): Result<HiddenWatermark?> = runSuspendCatching {
        when (method.payloadType) {
            BlindPayloadType.Text -> {
                val text = BlindWatermarkEngine.extractText(
                    input = image,
                    bitLength = method.bitLength.coerceAtLeast(1),
                    passwordImg = method.passwordImg,
                    passwordWm = method.passwordWm
                )
                text.takeIf { it.isNotEmpty() }?.let(HiddenWatermark::Text)
            }

            BlindPayloadType.Image -> {
                val bitmap = BlindWatermarkEngine.extractImage(
                    input = image,
                    width = method.width.coerceAtLeast(1),
                    height = method.height.coerceAtLeast(1),
                    passwordImg = method.passwordImg,
                    passwordWm = method.passwordWm
                )
                shareProvider.cacheImage(
                    image = bitmap,
                    imageInfo = ImageInfo(
                        width = bitmap.width,
                        height = bitmap.height,
                        imageFormat = ImageFormat.Png.Lossless
                    )
                )?.let(HiddenWatermark::Image)
            }
        }
    }

    @OptIn(InternalCoroutinesApi::class)
    private suspend fun detectAndroidWm(
        image: Bitmap,
        isLSB: Boolean?
    ): Result<HiddenWatermark?> = runSuspendCatching {
        val returnValue = suspendCancellableCoroutine<DetectionReturnValue?> { continuation ->
            val detector = if (isLSB == null) {
                WatermarkDetector.create(image)
            } else {
                WatermarkDetector.create(image, isLSB)
            }
            val task = detector.detect(
                object : DetectFinishListener {
                    override fun onSuccess(returnValue: DetectionReturnValue) =
                        continuation.resume(returnValue)

                    override fun onFailure(message: String?) = continuation.resume(null)
                }
            )
            continuation.invokeOnCancellation { task.cancel(true) }
        } ?: return@runSuspendCatching null

        returnValue.watermarkBitmap?.let { watermark ->
            shareProvider.cacheImage(
                image = watermark,
                imageInfo = ImageInfo(
                    width = watermark.width,
                    height = watermark.height,
                    imageFormat = ImageFormat.Png.Lossless
                )
            )?.let(HiddenWatermark::Image)
        } ?: returnValue.watermarkString
            ?.takeIf { it.isNotEmpty() }
            ?.let(HiddenWatermark::Text)
    }

    @OptIn(InternalCoroutinesApi::class)
    private suspend fun WatermarkBuilder.generateImage(
        params: DigitalParams
    ): Bitmap? = runSuspendCatching {
        if (params.isInvisible) {
            suspendCancellableCoroutine { continuation ->
                val cancel = setInvisibleWMListener(
                    params.isLSB,
                    object : BuildFinishListener<Bitmap> {
                        override fun onSuccess(image: Bitmap) = continuation.resume(image)
                        override fun onFailure(reason: String) = (reason to params)
                            .makeLog("WatermarkBuilder.generateImage")
                            .run { continuation.resume(null) }
                    }
                )
                continuation.invokeOnCancellation { cancel.run() }
            }
        } else {
            watermark?.outputImage
        }
    }.getOrNull()

    private suspend fun drawStamp(
        image: Bitmap,
        alpha: Float,
        overlayMode: BlendingMode,
        position: Position,
        padding: Float,
        params: TextParams,
        text: String,
    ): Bitmap = coroutineScope {
        image.copy(Bitmap.Config.ARGB_8888, true).applyCanvas {
            val watermark = WatermarkText(text)
                .setTextAlpha(
                    (alpha * 255).roundToInt()
                )
                .setTextSize(
                    params.size.toDouble()
                )
                .setBackgroundColor(params.backgroundColor)
                .setTextColor(params.color)
                .apply {
                    params.font.toTypeface()?.let(::setTextTypeface)
                }
                .setTextStyle(
                    Paint.Style.FILL
                )

            val verticalPadding = padding - (6f * padding / 20f)
            val horizontalPadding = padding

            val processedText = BitmapUtils.textAsBitmap(context, watermark, image)
            val scaled = imageScaler.scaleImage(
                image = processedText,
                width = (processedText.width - 2 * horizontalPadding).roundToInt(),
                height = (processedText.height - 2 * verticalPadding).roundToInt(),
                resizeType = ResizeType.Flexible
            )
            val textBitmap = if (params.backgroundColor != Color.Transparent.toArgb()) {
                imageTransformer.transform(
                    image = scaled,
                    transformations = listOf(
                        RoundedCornersTransformation(12f).asDomain()
                    )
                ) ?: scaled
            } else {
                scaled
            }

            drawBitmap(
                bitmap = textBitmap,
                position = position,
                paint = Paint().apply {
                    if (Build.VERSION.SDK_INT >= 29) {
                        blendMode = overlayMode.toAndroidBlendMode()
                    } else {
                        xfermode = PorterDuffXfermode(overlayMode.toPorterDuffMode())
                    }
                },
                verticalPadding = verticalPadding,
                horizontalPadding = horizontalPadding
            )
        }
    }

}