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

import android.graphics.Bitmap
import com.t8rin.opencv_tools.utils.OpenCV
import com.t8rin.opencv_tools.utils.toBitmap
import com.t8rin.opencv_tools.utils.toMat
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Frequency-domain DWT + 4x4 DCT + SVD blind watermark embedding and extraction,
 * algorithmically compatible with guofei9987/blind_watermark.
 */
object BlindWatermarkEngine : OpenCV() {

    private const val D1 = 36.0
    private const val D2 = 20.0
    private const val BLOCK_SIZE = 4
    private const val MAX_WATERMARK_DIM = 64

    private data class BlockGrid(
        val rows: Int,
        val cols: Int,
        val caH: Int,
        val caW: Int,
        val blocksX: Int,
        val blockNum: Int,
        val shufflers: Array<IntArray>
    )

    private class BlockWorkspace : AutoCloseable {
        val blockMat = Mat(BLOCK_SIZE, BLOCK_SIZE, CvType.CV_32F)
        val dctMat = Mat(BLOCK_SIZE, BLOCK_SIZE, CvType.CV_32F)
        val shufMat = Mat(BLOCK_SIZE, BLOCK_SIZE, CvType.CV_32F)
        val wMat = Mat()
        val uMat = Mat()
        val vtMat = Mat()
        val diag = Mat.zeros(BLOCK_SIZE, BLOCK_SIZE, CvType.CV_32F)
        val tmp1 = Mat()
        val tmp2 = Mat()
        val emptyMat = Mat()
        val buf16 = FloatArray(16)
        val shuf16 = FloatArray(16)
        val sArr = FloatArray(4)

        override fun close() {
            blockMat.release()
            dctMat.release()
            shufMat.release()
            wMat.release()
            uMat.release()
            vtMat.release()
            diag.release()
            tmp1.release()
            tmp2.release()
            emptyMat.release()
        }
    }

    suspend fun embedText(
        input: Bitmap,
        text: String,
        passwordImg: Int = 1,
        passwordWm: Int = 1
    ): Bitmap {
        val bits = BlindWatermarkCodec.stringToBits(text)
        require(bits.isNotEmpty()) { "Watermark text must not be empty" }
        return embedBits(
            input = input,
            wmBits = bits,
            passwordImg = passwordImg,
            passwordWm = passwordWm
        )
    }

    suspend fun embedImage(
        input: Bitmap,
        watermark: Bitmap,
        passwordImg: Int = 1,
        passwordWm: Int = 1
    ): Bitmap {
        val blockNum = computeBlockCapacity(input.width, input.height)
        val scaledWm = scaleWatermarkToFit(watermark, (blockNum - 1).coerceAtLeast(1))
        return try {
            embedBits(
                input = input,
                wmBits = BlindWatermarkCodec.bitmapToBits(scaledWm),
                passwordImg = passwordImg,
                passwordWm = passwordWm
            )
        } finally {
            if (scaledWm !== watermark) scaledWm.recycle()
        }
    }

    suspend fun extractText(
        input: Bitmap,
        bitLength: Int,
        passwordImg: Int = 1,
        passwordWm: Int = 1
    ): String {
        val bits = extractBits(
            input = input,
            wmSize = bitLength,
            passwordImg = passwordImg,
            passwordWm = passwordWm,
            useKmeans = true
        )
        return BlindWatermarkCodec.bitsToString(bits)
    }

    suspend fun extractImage(
        input: Bitmap,
        width: Int,
        height: Int,
        passwordImg: Int = 1,
        passwordWm: Int = 1
    ): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val bits = extractBits(
            input = input,
            wmSize = w * h,
            passwordImg = passwordImg,
            passwordWm = passwordWm,
            useKmeans = false
        )
        return BlindWatermarkCodec.bitsToBitmap(bits, w, h)
    }

    private fun computeBlockCapacity(width: Int, height: Int): Int {
        val caH = (height + 1) / 2
        val caW = (width + 1) / 2
        return caH / BLOCK_SIZE * (caW / BLOCK_SIZE)
    }

    private fun scaleWatermarkToFit(watermark: Bitmap, maxPixels: Int): Bitmap {
        val curPixels = watermark.width.toLong() * watermark.height.toLong()
        val needsScale = curPixels > maxPixels ||
            watermark.width > MAX_WATERMARK_DIM ||
            watermark.height > MAX_WATERMARK_DIM
        if (!needsScale) return watermark

        val capPixels = minOf(maxPixels.toDouble() * 0.75, 64.0 * 64.0).coerceAtLeast(1.0)
        val scale = sqrt(capPixels / curPixels.coerceAtLeast(1L).toDouble()).coerceAtMost(1.0)
        val targetW = (watermark.width * scale).toInt().coerceAtLeast(1)
        val targetH = (watermark.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(watermark, targetW, targetH, true)
    }

    private fun buildBlockGrid(paddedRows: Int, paddedCols: Int, passwordImg: Int): BlockGrid {
        val caH = paddedRows / 2
        val caW = paddedCols / 2
        val blocksY = caH / BLOCK_SIZE
        val blocksX = caW / BLOCK_SIZE
        val blockNum = blocksY * blocksX
        val shufflers = MersenneTwister(passwordImg.toLong()).randomArgsortRows(blockNum, 16)
        return BlockGrid(paddedRows, paddedCols, caH, caW, blocksX, blockNum, shufflers)
    }

    private fun preparePaddedYuv(src: Mat, yuvPadded: Mat): Pair<Int, Int> {
        val bgr = Mat()
        val yuv = Mat()
        try {
            Imgproc.cvtColor(src, bgr, Imgproc.COLOR_RGBA2BGR)
            bgr.convertTo(bgr, CvType.CV_32F)
            Imgproc.cvtColor(bgr, yuv, Imgproc.COLOR_BGR2YUV)
            Core.copyMakeBorder(
                yuv,
                yuvPadded,
                0,
                src.rows() % 2,
                0,
                src.cols() % 2,
                Core.BORDER_CONSTANT,
                Scalar(0.0, 0.0, 0.0)
            )
            return src.rows() to src.cols()
        } finally {
            bgr.release()
            yuv.release()
        }
    }

    private suspend fun embedBits(
        input: Bitmap,
        wmBits: BooleanArray,
        passwordImg: Int,
        passwordWm: Int
    ): Bitmap = coroutineScope {
        ensureActive()
        val src = input.toMat()
        val padded = Mat()
        val channels = ArrayList<Mat>(3)
        try {
            val (origRows, origCols) = preparePaddedYuv(src, padded)
            Core.split(padded, channels)

            val grid = buildBlockGrid(padded.rows(), padded.cols(), passwordImg)
            require(grid.blockNum > wmBits.size) {
                "Image capacity (${grid.blockNum} blocks) is too small for ${wmBits.size} watermark bits"
            }

            val encryptedWm = encryptBits(wmBits, passwordWm)
            for (ch in 0 until 3) {
                ensureActive()
                embedChannel(channels[ch], grid, encryptedWm)
            }

            mergeYuvWithOriginalAlpha(channels, src, origRows, origCols)
        } finally {
            src.release()
            padded.release()
            channels.forEach(Mat::release)
        }
    }

    private fun mergeYuvWithOriginalAlpha(
        channels: List<Mat>,
        src: Mat,
        origRows: Int,
        origCols: Int
    ): Bitmap {
        val merged = Mat()
        val outBgr = Mat()
        val outRgba = Mat()
        val outChannels = ArrayList<Mat>(4)
        val rgbaChannels = ArrayList<Mat>(4)
        var unpadded = Mat()
        try {
            Core.merge(channels, merged)
            Imgproc.cvtColor(merged, outBgr, Imgproc.COLOR_YUV2BGR)
            unpadded = outBgr.submat(0, origRows, 0, origCols)
            Core.max(unpadded, Scalar(0.0, 0.0, 0.0), unpadded)
            Core.min(unpadded, Scalar(255.0, 255.0, 255.0), unpadded)
            unpadded.convertTo(unpadded, CvType.CV_8U)
            Imgproc.cvtColor(unpadded, outRgba, Imgproc.COLOR_BGR2RGBA)

            if (src.channels() == 4) {
                Core.split(src, rgbaChannels)
                Core.split(outRgba, outChannels)
                rgbaChannels[3].copyTo(outChannels[3])
                Core.merge(outChannels, outRgba)
            }
            return outRgba.toBitmap()
        } finally {
            merged.release()
            outBgr.release()
            unpadded.release()
            outRgba.release()
            outChannels.forEach(Mat::release)
            rgbaChannels.forEach(Mat::release)
        }
    }

    private suspend fun embedChannel(
        channelMat: Mat,
        grid: BlockGrid,
        encryptedWm: BooleanArray
    ) = coroutineScope {
        val fullData = FloatArray(grid.rows * grid.cols)
        channelMat.get(0, 0, fullData)
        val subbands = HaarDwt2D.forward(fullData, grid.rows, grid.cols)

        BlockWorkspace().use { ws ->
            for (bIdx in 0 until grid.blockNum) {
                if (bIdx and 0xFF == 0) ensureActive()
                val wmBit = if (encryptedWm[bIdx % encryptedWm.size]) 1.0 else 0.0
                readBlock(subbands.ca, grid, bIdx, ws.buf16)
                embedBlockSvd(ws, grid.shufflers[bIdx], wmBit)
                writeBlock(subbands.ca, grid, bIdx, ws.buf16)
            }
            val reconstructed = HaarDwt2D.inverse(subbands, grid.caH, grid.caW)
            channelMat.put(0, 0, reconstructed)
        }
    }

    private fun embedBlockSvd(
        ws: BlockWorkspace,
        shuf: IntArray,
        wmBit: Double
    ) {
        ws.blockMat.put(0, 0, ws.buf16)
        Core.dct(ws.blockMat, ws.dctMat)
        ws.dctMat.get(0, 0, ws.buf16)
        for (k in 0 until 16) ws.shuf16[k] = ws.buf16[shuf[k]]
        ws.shufMat.put(0, 0, ws.shuf16)

        Core.SVDecomp(ws.shufMat, ws.wMat, ws.uMat, ws.vtMat, Core.SVD_FULL_UV)
        ws.wMat.get(0, 0, ws.sArr)
        ws.sArr[0] = ((floor(ws.sArr[0].toDouble() / D1) + 0.25 + 0.5 * wmBit) * D1).toFloat()
        ws.sArr[1] = ((floor(ws.sArr[1].toDouble() / D2) + 0.25 + 0.5 * wmBit) * D2).toFloat()

        ws.diag.setTo(Scalar.all(0.0))
        for (k in 0 until 4) ws.diag.put(k, k, ws.sArr[k].toDouble())
        Core.gemm(ws.uMat, ws.diag, 1.0, ws.emptyMat, 0.0, ws.tmp1)
        Core.gemm(ws.tmp1, ws.vtMat, 1.0, ws.emptyMat, 0.0, ws.tmp2)
        ws.tmp2.get(0, 0, ws.shuf16)

        for (k in 0 until 16) ws.buf16[shuf[k]] = ws.shuf16[k]
        ws.dctMat.put(0, 0, ws.buf16)
        Core.idct(ws.dctMat, ws.blockMat)
        ws.blockMat.get(0, 0, ws.buf16)
    }

    private suspend fun extractBits(
        input: Bitmap,
        wmSize: Int,
        passwordImg: Int,
        passwordWm: Int,
        useKmeans: Boolean
    ): DoubleArray = coroutineScope {
        ensureActive()
        val src = input.toMat()
        val padded = Mat()
        val channels = ArrayList<Mat>(3)
        try {
            preparePaddedYuv(src, padded)
            Core.split(padded, channels)

            val grid = buildBlockGrid(padded.rows(), padded.cols(), passwordImg)
            require(wmSize in 1 until grid.blockNum) {
                "Requested watermark size ($wmSize bits) exceeds image capacity (${grid.blockNum} blocks)"
            }

            val channelBits = Array(3) { ch ->
                extractChannel(channels[ch], grid)
            }
            aggregateAndDecryptBits(channelBits, wmSize, grid.blockNum, passwordWm, useKmeans)
        } finally {
            src.release()
            padded.release()
            channels.forEach(Mat::release)
        }
    }

    private suspend fun extractChannel(channelMat: Mat, grid: BlockGrid): DoubleArray = coroutineScope {
        val fullData = FloatArray(grid.rows * grid.cols)
        channelMat.get(0, 0, fullData)
        val ca = HaarDwt2D.forward(fullData, grid.rows, grid.cols).ca
        val blockBits = DoubleArray(grid.blockNum)

        BlockWorkspace().use { ws ->
            for (bIdx in 0 until grid.blockNum) {
                if (bIdx and 0xFF == 0) ensureActive()
                readBlock(ca, grid, bIdx, ws.buf16)
                ws.blockMat.put(0, 0, ws.buf16)
                Core.dct(ws.blockMat, ws.dctMat)
                ws.dctMat.get(0, 0, ws.buf16)
                val shuf = grid.shufflers[bIdx]
                for (k in 0 until 16) ws.shuf16[k] = ws.buf16[shuf[k]]
                ws.shufMat.put(0, 0, ws.shuf16)

                Core.SVDecomp(ws.shufMat, ws.wMat, ws.uMat, ws.vtMat)
                ws.wMat.get(0, 0, ws.sArr)
                val w1 = if (ws.sArr[0] % D1 > D1 / 2.0) 1.0 else 0.0
                val w2 = if (ws.sArr[1] % D2 > D2 / 2.0) 1.0 else 0.0
                blockBits[bIdx] = (w1 * 3.0 + w2) / 4.0
            }
        }
        blockBits
    }

    private fun readBlock(ca: FloatArray, grid: BlockGrid, bIdx: Int, buf16: FloatArray) {
        val by = bIdx / grid.blocksX
        val bx = bIdx % grid.blocksX
        for (r in 0 until BLOCK_SIZE) {
            val rowOff = (by * BLOCK_SIZE + r) * grid.caW + bx * BLOCK_SIZE
            System.arraycopy(ca, rowOff, buf16, r * BLOCK_SIZE, BLOCK_SIZE)
        }
    }

    private fun writeBlock(ca: FloatArray, grid: BlockGrid, bIdx: Int, buf16: FloatArray) {
        val by = bIdx / grid.blocksX
        val bx = bIdx % grid.blocksX
        for (r in 0 until BLOCK_SIZE) {
            val rowOff = (by * BLOCK_SIZE + r) * grid.caW + bx * BLOCK_SIZE
            System.arraycopy(buf16, r * BLOCK_SIZE, ca, rowOff, BLOCK_SIZE)
        }
    }

    private fun encryptBits(wmBits: BooleanArray, passwordWm: Int): BooleanArray {
        val wmIndex = IntArray(wmBits.size) { it }
        MersenneTwister(passwordWm.toLong()).shuffle(wmIndex)
        return BooleanArray(wmBits.size) { i -> wmBits[wmIndex[i]] }
    }

    private fun aggregateAndDecryptBits(
        channelBits: Array<DoubleArray>,
        wmSize: Int,
        blockNum: Int,
        passwordWm: Int,
        useKmeans: Boolean
    ): DoubleArray {
        val wmAvg = DoubleArray(wmSize) { i ->
            var sum = 0.0
            var count = 0
            for (ch in 0 until 3) {
                var idx = i
                while (idx < blockNum) {
                    sum += channelBits[ch][idx]
                    count++
                    idx += wmSize
                }
            }
            if (count > 0) sum / count else 0.0
        }
        val processed = if (useKmeans) oneDimKmeans(wmAvg) else wmAvg
        val wmIndex = IntArray(wmSize) { it }
        MersenneTwister(passwordWm.toLong()).shuffle(wmIndex)
        val decrypted = DoubleArray(wmSize)
        for (i in 0 until wmSize) {
            decrypted[wmIndex[i]] = processed[i]
        }
        return decrypted
    }

    private fun oneDimKmeans(inputs: DoubleArray): DoubleArray {
        if (inputs.isEmpty()) return inputs
        var c0 = inputs.min()
        var c1 = inputs.max()
        var threshold = 0.0
        val tol = 1e-6
        for (iter in 0 until 300) {
            threshold = (c0 + c1) / 2.0
            var s0 = 0.0
            var n0 = 0
            var s1 = 0.0
            var n1 = 0
            for (v in inputs) {
                if (v > threshold) {
                    s1 += v
                    n1++
                } else {
                    s0 += v
                    n0++
                }
            }
            val nextC0 = if (n0 > 0) s0 / n0 else c0
            val nextC1 = if (n1 > 0) s1 / n1 else c1
            val diff = abs(nextC0 - c0) + abs(nextC1 - c1)
            c0 = nextC0
            c1 = nextC1
            if (diff < tol) break
        }
        return DoubleArray(inputs.size) { if (inputs[it] > threshold) 1.0 else 0.0 }
    }
}
