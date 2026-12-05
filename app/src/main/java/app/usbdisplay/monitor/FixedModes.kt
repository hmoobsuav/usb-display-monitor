package app.usbdisplay.monitor

import com.serenegiant.usb.Size
import com.serenegiant.usb.UVCCamera

internal val Size.modeKey get() = "$type:$width:$height:$fps"

internal fun fixedModes(sizes: List<Size>): List<Size> = sizes
    .filter { it.width > 0 && it.height > 0 }
    .flatMap { s ->
        val rates = s.fpsList.orEmpty().ifEmpty { listOf(s.fps) }.filter { it >= 20 }
        rates.distinct().map { Size(s.type, s.width, s.height, it, rates) }
    }.sortedWith(compareByDescending<Size> { it.width.toLong() * it.height }
        .thenByDescending { it.width }.thenByDescending { it.fps }
        .thenByDescending { it.type == UVCCamera.UVC_VS_FRAME_MJPEG }.thenBy { it.type })
    .distinctBy { Triple(it.width, it.height, it.fps) }
