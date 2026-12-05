package app.usbdisplay.monitor

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbConstants
import android.os.Bundle
import android.view.*
import android.widget.*
import com.herohan.uvcapp.CameraException
import com.herohan.uvcapp.CameraHelper
import com.herohan.uvcapp.ICameraHelper
import kotlin.math.min

class MonitorActivity : Activity(), TextureView.SurfaceTextureListener {
    private lateinit var screen: TextureView
    private lateinit var panel: LinearLayout
    private lateinit var status: TextView
    private lateinit var retry: Button
    private lateinit var rotate: ImageButton
    private lateinit var quality: ImageButton
    private var modes = emptyList<com.serenegiant.usb.Size>()
    private var fixedKey: String? = null
    private var restoreLandscape = false
    private fun saveFixed(key: String?) {
        fixedKey = key
        getPreferences(MODE_PRIVATE).edit().putString("fixed_mode", key).apply()
    }
    private fun restartPreview() {
        restoreLandscape = landscape
        defaultOnRetry = false
        stopCapture(); connect()
    }
    private fun chooseQuality() {
        if (!live) return
        val options = modes
        val labels = listOf("自动 · ${profile.label}") + options.map { "${it.width}×${it.height} · ${it.fps} fps" }
        android.app.AlertDialog.Builder(this).setTitle("采集清晰度")
            .setSingleChoiceItems(labels.toTypedArray(), options.indexOfFirst { it.modeKey == fixedKey } + 1) { dialog, index ->
                dialog.dismiss()
                if (live && modes === options) {
                    val key = options.getOrNull(index - 1)?.modeKey
                    if (key != fixedKey) { saveFixed(key); restartPreview() }
                }
            }.setNegativeButton("取消", null).show()
    }
    private var profile = CaptureProfile.SMOOTH
    private fun chooseProfile() {
        if (!live) return
        android.app.AlertDialog.Builder(this).setTitle("采集模式")
            .setSingleChoiceItems(CaptureProfile.entries.map { it.label }.toTypedArray(), profile.ordinal) { dialog, which ->
                dialog.dismiss()
                val next = CaptureProfile.entries[which]
                if (profile != next || fixedKey != null) {
                    profile = next
                    saveFixed(null)
                    restartPreview()
                }
            }.setNeutralButton(if (stretchLandscape) "横屏按原比例" else "横屏拉伸铺满") { _, _ ->
                stretchLandscape = !stretchLandscape
                getPreferences(MODE_PRIVATE).edit().putBoolean("stretch_landscape", stretchLandscape).apply()
                zoom = 1f; dx = 0f; dy = 0f; transform()
            }.setNegativeButton("取消", null).show()
    }
    private var stretchLandscape = true
    private var landscape = false
    private val hideRotate = Runnable { rotate.visibility = View.GONE; quality.visibility = View.GONE }
    private fun showRotate() {
        if (!live) return
        rotate.contentDescription = if (landscape) "切换到竖屏" else "切换到横屏"
        rotate.visibility = View.VISIBLE; quality.visibility = View.VISIBLE
        rotate.removeCallbacks(hideRotate)
        rotate.postDelayed(hideRotate, 3000L)
        val before = previewUpdates
        val start = android.os.SystemClock.elapsedRealtime()
        val endAt = ++sampleId
        rotate.postDelayed({
            if (live && rotate.visibility == View.VISIBLE && sampleId == endAt) {
                val elapsed = (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
                val fps = (previewUpdates - before) * 1000 / elapsed
                Toast.makeText(this, "${fw}×${fh} · 预览 ${fps} fps", Toast.LENGTH_SHORT).show()
            }
        }, 1200L)
    }
    private var helper: CameraHelper? = null
    private var selected: Int? = null
    private var defaultOnRetry = false
    private var opened = false
    private var live = false
    private var texture: SurfaceTexture? = null
    private var fw = 16
    private var fh = 9
    private var zoom = 1f
    private var dx = 0f
    private var dy = 0f
    private val timeout = Runnable { if (opened && !live) message("未收到画面，请检查 HDMI 输入后重试", true) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        stretchLandscape = getPreferences(MODE_PRIVATE).getBoolean("stretch_landscape", true)
        if (android.os.Build.VERSION.SDK_INT >= 30) window.setPreferMinimalPostProcessing(true)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        screen = TextureView(this).apply { surfaceTextureListener = this@MonitorActivity; isOpaque = false }
        root.addView(screen)
        panel = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.VERTICAL; setBackgroundColor(0xff101413.toInt()); setPadding(32, 24, 32, 24) }
        panel.addView(TextView(this).apply { setText(R.string.app_name); textSize = 24f; setTextColor(Color.WHITE) })
        status = TextView(this).apply { gravity = Gravity.CENTER; textSize = 16f; setTextColor(0xffb9cbc5.toInt()); setPadding(0, 20, 0, 20) }
        panel.addView(status)
        retry = Button(this).apply { text = "重新连接"; setOnClickListener { stopCapture(); connect() } }
        panel.addView(retry); root.addView(panel)
        rotate = ImageButton(this).apply {
            setImageResource(R.drawable.ic_rotate_screen)
            setBackgroundColor(0xb0202424.toInt())
            visibility = View.GONE
            setOnClickListener {
                landscape = !landscape
                zoom = 1f; dx = 0f; dy = 0f
                requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                transform(); removeCallbacks(hideRotate); hideRotate.run()
            }
        }
        val density = resources.displayMetrics.density
        val side = (48 * density).toInt()
        root.addView(rotate, FrameLayout.LayoutParams(side, side, Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = (16 * density).toInt() })
        quality = ImageButton(this).apply {
            setImageResource(R.drawable.ic_quality)
            setBackgroundColor(0xb0202424.toInt()); contentDescription = "选择采集清晰度"
            visibility = View.GONE
            setOnClickListener { hideRotate.run(); chooseQuality() }
        }
        root.addView(quality, FrameLayout.LayoutParams(side, side, Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = (72 * density).toInt() })
        fixedKey = getPreferences(MODE_PRIVATE).getString("fixed_mode", null)
        setContentView(root)
        gestures()
        screen.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> transform() }
    }

    override fun onStart() { super.onStart(); connect() }
    override fun onStop() { stopCapture(); super.onStop() }
    private fun connect() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            message("需要相机权限才能读取 USB 视频", true)
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1); return
        }
        if (helper != null) return
        message("等待采集卡接入手机 USB 口", false)
        val h = CameraHelper(); helper = h
        h.setStateCallback(object : ICameraHelper.StateCallback {
            fun active(d: UsbDevice) = helper === h && selected == d.deviceId
            override fun onAttach(d: UsbDevice) {
                if (helper !== h || selected != null || (0 until d.interfaceCount).none { d.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_VIDEO }) return
                selected = d.deviceId; message("已识别采集卡，请允许 USB 访问", false); h.selectDevice(d)
            }
            override fun onDeviceOpen(d: UsbDevice, first: Boolean) { if (active(d)) h.openCamera() }
            override fun onCameraOpen(d: UsbDevice) {
                if (!active(d)) return
                val current = h.previewSize
                val supported = h.supportedSizeList.orEmpty()
                modes = fixedModes(supported)
                val fixed = modes.firstOrNull { it.modeKey == fixedKey }
                if (fixedKey != null && (fixed == null || defaultOnRetry)) {
                    saveFixed(null)
                    val note = if (defaultOnRetry) "固定档未能出图，本次使用采集卡默认档" else "当前采集卡不支持已保存的档位，已恢复自动"
                    Toast.makeText(this@MonitorActivity, note, Toast.LENGTH_LONG).show()
                }
                val preferred = if (defaultOnRetry) null else fixed ?: desktopMode(supported, profile)
                
                defaultOnRetry = false
                if (preferred != null && (current == null || current.width != preferred.width || current.height != preferred.height || current.type != preferred.type || current.fps != preferred.fps)) {
                    defaultOnRetry = true
                    h.setPreviewSize(preferred)
                }
                (preferred ?: current)?.let { fw = it.width; fh = it.height }; opened = true
                message("正在等待视频帧", false); transform(); h.startPreview(); texture?.let { h.addSurface(it, false) }
                screen.postDelayed(timeout, 8000)
            }
            override fun onCameraClose(d: UsbDevice) { if (active(d)) reset("视频连接已关闭") }
            override fun onDeviceClose(d: UsbDevice) { if (active(d)) reset("采集卡已断开") }
            override fun onDetach(d: UsbDevice) { if (active(d)) { selected = null; reset("采集卡已拔出，等待重新接入") } }
            override fun onCancel(d: UsbDevice) { if (active(d)) reset("未获得 USB 访问权限") }
            override fun onError(d: UsbDevice, e: CameraException) { if (active(d)) reset("无法打开采集卡，请重新插拔后重试") }
        })
    }
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, permissions, grants)
        if (code == 1 && grants.firstOrNull() == PackageManager.PERMISSION_GRANTED && !isFinishing) connect()
        else message("未获得相机权限。可在系统设置中允许后重试。", true)
    }
    private fun message(s: String, action: Boolean) { status.text = s; retry.visibility = if (action) View.VISIBLE else View.GONE; panel.visibility = View.VISIBLE }
    private fun reset(s: String) {
        opened = false; live = false; landscape = false; screen.removeCallbacks(timeout)
        rotate.removeCallbacks(hideRotate); hideRotate.run(); modes = emptyList()
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); window.decorView.systemUiVisibility = 0
        zoom = 1f; dx = 0f; dy = 0f; transform(); message(s, true)
    }
    private fun stopCapture() {
        val h = helper; helper = null; selected = null
        if (opened) texture?.let { h?.removeSurface(it) }; h?.release(); reset("等待连接")
    }
    override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { texture = t; if (opened) helper?.addSurface(t, false) }
    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) { transform() }
    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { if (opened) helper?.removeSurface(t); texture = null; return true }
    private var previewUpdates = 0L
    private var sampleId = 0L
    override fun onSurfaceTextureUpdated(t: SurfaceTexture) {
        if (!opened) return
        previewUpdates++
        if (live) return
        defaultOnRetry = false
        helper?.previewSize?.let { fw = it.width; fh = it.height; transform() }
        live = true; screen.removeCallbacks(timeout); panel.visibility = View.GONE
        landscape = restoreLandscape; restoreLandscape = false
        requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }
    private fun transform() {
        val w = screen.width.toFloat(); val h = screen.height.toFloat(); if (w <= 0 || h <= 0 || fw <= 0 || fh <= 0) return
        val base = min(w / fw, h / fh)
        val stretch = stretchLandscape && w > h
        val vw = (if (stretch) w else fw * base) * zoom
        val vh = (if (stretch) h else fh * base) * zoom
        val bx = ((vw - w) / 2).coerceAtLeast(0f); val by = ((vh - h) / 2).coerceAtLeast(0f)
        dx = dx.coerceIn(-bx, bx); dy = dy.coerceIn(-by, by)
        screen.setTransform(Matrix().apply { setScale(vw / w, vh / h); postTranslate((w - vw) / 2 + dx, (h - vh) / 2 + dy) })
    }
    private fun gestures() {
        var lastX = 0f; var lastY = 0f
        val pinch = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(d: ScaleGestureDetector): Boolean { lastX = d.focusX; lastY = d.focusY; return true }
            override fun onScale(d: ScaleGestureDetector): Boolean {
                val next = (zoom * d.scaleFactor).coerceIn(1f, 6f); val ratio = next / zoom
                dx = d.focusX - screen.width / 2f - (lastX - screen.width / 2f - dx) * ratio
                dy = d.focusY - screen.height / 2f - (lastY - screen.height / 2f - dy) * ratio
                lastX = d.focusX; lastY = d.focusY; zoom = next; transform(); return true
            }
        }).apply { isQuickScaleEnabled = false }
        val drag = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean { showRotate(); return true }
            override fun onLongPress(e: MotionEvent) { if (!pinch.isInProgress) chooseProfile() }
            override fun onScroll(e: MotionEvent?, now: MotionEvent, x: Float, y: Float): Boolean {
                if (!pinch.isInProgress && now.pointerCount == 1 && zoom > 1f) { dx -= x; dy -= y; transform() }; return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean { zoom = 1f; dx = 0f; dy = 0f; transform(); return true }
        })
        screen.setOnTouchListener { _, e -> pinch.onTouchEvent(e); drag.onTouchEvent(e); true }
    }
}
