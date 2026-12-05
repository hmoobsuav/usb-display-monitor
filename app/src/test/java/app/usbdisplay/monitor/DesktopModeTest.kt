package app.usbdisplay.monitor

import com.serenegiant.usb.Size
import org.junit.Assert.*
import org.junit.Test

class DesktopModeTest {
    private fun mode(w: Int, h: Int, vararg fps: Int) = Size(7, w, h, fps.first(), fps.toList())

    @Test fun fixedOptionsKeepExactRatesAndPreferMjpegForDuplicates() {
        val sizes = listOf(Size(5,1920,1080,30,listOf(30,60)), mode(1920,1080,30,30),
            mode(3840,2160,5,15,30), mode(2560,1440,19,20), Size(7,640,480,15,emptyList()))
        val keys = fixedModes(sizes).map { it.modeKey }
        assertEquals(listOf("7:3840:2160:30", "7:2560:1440:20", "5:1920:1080:60", "7:1920:1080:30"), keys)
        assertFalse("7:1920:1080:60" in keys)
    }
    @Test fun fixedOptionsHandleEmptyAndInvalidDescriptors() {
        assertTrue(fixedModes(emptyList()).isEmpty())
        val sizes = listOf(mode(0,720,30), mode(1280,720,0), Size(7,640,480,25,emptyList()))
        assertEquals(listOf("7:640:480:25"), fixedModes(sizes).map { it.modeKey })
    }
    @Test fun choosesFullHdOverSlowFourK() {
        val result = desktopMode(listOf(mode(3840,2160,15), mode(1920,1080,30,60)))!!
        assertEquals(1920, result.width); assertEquals(60, result.fps)
    }
    @Test fun keepsLowLoadFallbackWithoutSixty() {
        val result = desktopMode(listOf(mode(1920,1080,30), mode(1280,720,24,30)))!!
        assertEquals(1280, result.width); assertEquals(30, result.fps)
    }
    @Test fun prefersSixtyEvenWhenOnlyFullHdOffersIt() {
        assertEquals(60, desktopMode(listOf(mode(1280,720,30), mode(1920,1080,60)))!!.fps)
    }
    @Test fun prefersLowerLoadSixtyMode() {
        val result = desktopMode(listOf(mode(1920,1080,60), mode(1280,720,30,60)))!!
        assertEquals(1280, result.width); assertEquals(60, result.fps)
        assertEquals(1280, desktopMode(listOf(mode(1920,1080,24), mode(1280,720,60)))!!.width)
    }
    @Test fun keepsDeviceDefaultWithoutSuitableCandidate() {
        assertNull(desktopMode(emptyList())); assertNull(desktopMode(listOf(mode(1920,1080,15), mode(3840,2160,60))))
    }
    @Test fun detailRaisesResolutionOnlyWithoutLosingRate() {
        val hd = mode(1280,720,60)
        assertEquals(1920, desktopMode(listOf(hd, mode(1920,1080,30,60)), CaptureProfile.DETAIL)!!.width)
        assertEquals(1280, desktopMode(listOf(hd, mode(1920,1080,30)), CaptureProfile.DETAIL)!!.width)
        assertNull(desktopMode(emptyList(), CaptureProfile.DETAIL))
    }
    @Test fun clarityTradesSixtyForFullHdWhenNeeded() {
        val hd = mode(1280, 720, 60)
        val clarity = CaptureProfile.CLARITY
        val selected = desktopMode(listOf(hd, mode(1920, 1080, 30)), clarity)!!
        assertEquals(1920, selected.width)
        assertEquals(30, selected.fps)
        assertEquals(60, desktopMode(listOf(hd, mode(1920, 1080, 30, 60)), clarity)!!.fps)
        assertEquals(1280, desktopMode(listOf(hd, mode(1920, 1080, 15)), clarity)!!.width)
    }
    @Test fun doesNotInventRates() {
        assertEquals(25, desktopMode(listOf(Size(7,1280,720,25, emptyList())))!!.fps)
        assertEquals(30, desktopMode(listOf(mode(1280,720,120,30)))!!.fps)
    }
}
