package com.hwt.desktop

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

/** 构建时输出多分辨率 Windows ICO，和窗口图标共用绘制代码。 */
fun main(args: Array<String>) {
    val sizes = listOf(16, 24, 32, 48, 64, 128, 256)
    val images = sizes.map { size ->
        ByteArrayOutputStream().apply { ImageIO.write(brand(size), "png", this) }.toByteArray()
    }
    var offset = 6 + images.size * 16
    val out = ByteBuffer.allocate(offset + images.sumOf { it.size }).order(ByteOrder.LITTLE_ENDIAN)
    out.putShort(0).putShort(1).putShort(images.size.toShort())
    for ((index, image) in images.withIndex()) {
        val size = sizes[index].toByte()
        out.put(size).put(size).putShort(0).putShort(1).putShort(32).putInt(image.size).putInt(offset)
        offset += image.size
    }
    images.forEach { out.put(it) }
    File(args.single()).writeBytes(out.array())
}
