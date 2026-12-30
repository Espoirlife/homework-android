package com.hwt.teacher.ui

import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

/** CameraX ImageProxy → ZXing 解码（无 GMS 依赖，全设备可用）。 */
object ScanDecoder {
    private val hints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
    )

    // MultiFormatReader 非线程安全，单分析线程内复用即可
    private val reader = MultiFormatReader().apply { setHints(hints) }

    fun decode(image: ImageProxy): String? {
        return try {
            val plane = image.planes[0]
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val width = image.width
            val height = image.height
            val luminance: ByteArray
            val dataWidth: Int
            if (pixelStride == 1 && rowStride == width) {
                val buffer = plane.buffer
                luminance = ByteArray(buffer.remaining())
                buffer.get(luminance)
                dataWidth = width
            } else {
                // 部分设备 Y 平面带行填充或非 1 像素步长，需按 rowStride 逐行拷贝
                val buffer = plane.buffer.duplicate()
                dataWidth = rowStride / pixelStride
                luminance = ByteArray(dataWidth * height)
                val row = ByteArray(rowStride)
                for (y in 0 until height) {
                    buffer.position(y * rowStride)
                    buffer.get(row, 0, minOf(rowStride, buffer.remaining()))
                    if (pixelStride == 1) {
                        System.arraycopy(row, 0, luminance, y * dataWidth, minOf(width, dataWidth))
                    } else {
                        for (x in 0 until width) luminance[y * dataWidth + x] = row[x * pixelStride]
                    }
                }
            }
            val source = PlanarYUVLuminanceSource(luminance, dataWidth, height, 0, 0, width, height, false)
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (e: Exception) {
            reader.reset()
            null
        }
    }
}
