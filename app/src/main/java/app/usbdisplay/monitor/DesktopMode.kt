package app.usbdisplay.monitor

import com.serenegiant.usb.Size
import com.serenegiant.usb.UVCCamera

internal enum class CaptureProfile(val label: String) {
    SMOOTH("流畅优先"), DETAIL("高清高帧"), CLARITY("清晰度优先")
}

internal fun desktopMode(sizes: List<Size>, profile: CaptureProfile = CaptureProfile.SMOOTH): Size? {
    if (profile != CaptureProfile.SMOOTH) {
        val baseline = desktopMode(sizes) ?: return null
        val minFps = if (profile == CaptureProfile.CLARITY) minOf(30, baseline.fps) else baseline.fps
        return sizes.asSequence().filter { it.width in 1..1920 && it.height in 1..1080 }
            .mapNotNull { s ->
                val rates = s.fpsList.orEmpty().ifEmpty { listOf(s.fps) }
                val fps = rates.filter { it in minFps..60 }.maxOrNull() ?: return@mapNotNull null
                Size(s.type, s.width, s.height, fps, rates)
            }.maxWithOrNull(compareBy<Size> { it.width * it.height }.thenBy { it.fps }
                .thenBy { it.type == UVCCamera.UVC_VS_FRAME_MJPEG }) ?: baseline
    }
    // Use only advertised rates. Keep the library's default for unusual devices.
    return sizes.asSequence().filter { it.width in 1..1920 && it.height in 1..1080 }
        .mapNotNull { s ->
            val rates = s.fpsList.orEmpty().ifEmpty { listOf(s.fps) }
            val fps = rates.filter { it in 59..60 }.maxOrNull()
                ?: rates.filter { it in 24..60 }.minByOrNull { kotlin.math.abs(it - 30) }
                ?: return@mapNotNull null
            Size(s.type, s.width, s.height, fps, rates)
        }.maxWithOrNull(compareBy<Size> { it.fps in 59..60 }
            .thenBy { it.width <= 1280 && it.height <= 720 }
            .thenBy { it.type == UVCCamera.UVC_VS_FRAME_MJPEG }
            .thenBy { -kotlin.math.abs(1280 * 720 - it.width * it.height) }
            .thenBy { -kotlin.math.abs(it.fps - 30) })
}
