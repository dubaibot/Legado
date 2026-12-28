package io.legado.app.service

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.View.OnTouchListener
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import com.shuyu.gsyvideoplayer.listener.GSYSampleCallBack
import io.legado.app.R
import io.legado.app.base.BaseService
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.IntentAction
import io.legado.app.constant.NotificationId
import io.legado.app.constant.PreferKey
import io.legado.app.help.MediaHelp
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.glide.ImageLoader
import io.legado.app.help.gsyVideo.FloatingPlayer
import io.legado.app.model.VideoPlay
import io.legado.app.receiver.MediaButtonReceiver
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.utils.activityPendingIntent
import io.legado.app.utils.broadcastPendingIntent
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.servicePendingIntent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import splitties.init.appCtx
import splitties.systemservices.notificationManager
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 视频悬浮窗服务
 */
class VideoPlayService : BaseService() {
    companion object {
        @JvmStatic
        var pause = true
            private set
        private const val APP_ACTION_STOP = "Stop"
    }
    private lateinit var windowManager: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private val mediaSessionCompat by lazy {
        MediaSessionCompat(this, "videoPlayService")
    }
    /** 按下时落在边角的记录：拖动超过阈值后才由窗口接管为缩放，纯点击仍交给内部按钮 */
    private var cornerDown = 0
    private var cornerDownX = 0f
    private var cornerDownY = 0f
    private var cornerDownRawX = 0f
    private var cornerDownParamsX = 0
    private var cornerDownParamsY = 0
    private var cornerDownWidth = 0
    private var resizeMoved = false
    private var suppressDrag = false

    private val floatingView by lazy {
        val root = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
                // 双指手势一律由窗口接管，保证在画面任意位置都能伸缩缩放
                if (ev.pointerCount >= 2) return true
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        cornerDown = cornerAt(ev.x, ev.y)
                        cornerDownX = ev.x
                        cornerDownY = ev.y
                        cornerDownRawX = ev.rawX
                        cornerDownParamsX = params.x
                        cornerDownParamsY = params.y
                        cornerDownWidth = params.width
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val slop = resources.displayMetrics.density * 6f
                        if (cornerDown != 0 &&
                            (abs(ev.x - cornerDownX) > slop || abs(ev.y - cornerDownY) > slop)
                        ) {
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> cornerDown = 0
                }
                return false
            }
        }
        LayoutInflater.from(this).inflate(R.layout.floating_video_player, root, true)
        root
    }
    private val playerView by lazy { floatingView.findViewById<FloatingPlayer>(R.id.floatingPlayerView) }
    private var isNew = true
    private var layoutModeOverride = -1
    private var upNotificationJob: Coroutine<*>? = null
    private var animator: SpringAnimation? = null
    private var cover: Bitmap =
        BitmapFactory.decodeResource(appCtx.resources, R.drawable.icon_read_book)
    private var upPlayProgressJob: Job? = null
    private var broadcastReceiver: BroadcastReceiver? = null
    private var resizeStartX = 0f
    private var resizeStartY = 0f
    private var resizeStartWidth = 0
    private var resizeStartHeight = 0
    /** 当前按住的缩放边角（0 无 / 1 右下 / 2 左下 / 3 右上 / 4 左上） */
    private var resizeCorner = 0
    private var pinchStartWidth = 0
    private var pinching = false

    /** 四个边角的可触发区域（dp） */
    private val cornerSizeDp = 32

    private val aspectRatio: Float
        get() = params.height.toFloat() / params.width.coerceAtLeast(1)

    private fun sizeBounds(): Pair<Int, Int> {
        val (screenWidth, screenHeight) = screenBounds()
        val ratio = aspectRatio
        val maxWidth = min(screenWidth, (screenHeight * 3 / 4 / ratio).toInt()).coerceAtLeast(1)
        val minWidth = min(dp(160), maxWidth)
        return minWidth to maxWidth
    }

    /** 按住边角拖动：以对角为锚点，宽度随手势变化，高度保持视频比例 */
    private fun resizeFromCorner(dx: Float) {
        val ratio = aspectRatio
        val (minWidth, maxWidth) = sizeBounds()
        val startWidth = resizeStartWidth
        val startHeight = (startWidth * ratio).toInt()
        val requested = when (resizeCorner) {
            1, 3 -> startWidth + dx
            else -> startWidth - dx
        }.toInt()
        val newWidth = requested.coerceIn(minWidth, maxWidth)
        val newHeight = (newWidth * ratio).toInt()
        params.width = newWidth
        params.height = newHeight
        // 左侧两角固定右边、上侧两角固定底边：按住哪一角，对角保持不动
        if (resizeCorner == 2 || resizeCorner == 4) {
            params.x = resizeStartX.toInt() + (startWidth - newWidth)
        }
        if (resizeCorner == 3 || resizeCorner == 4) {
            params.y = (resizeStartY + (startHeight - newHeight)).toInt()
        }
        clampWindowPosition()
        updateViewPosition()
    }

    /** 双指伸缩：以窗口中心为锚点缩放，[targetWidth] 为目标宽度（px） */
    private fun resizeFromPinch(targetWidth: Int) {
        val ratio = aspectRatio
        val (minWidth, maxWidth) = sizeBounds()
        val newWidth = targetWidth.coerceIn(minWidth, maxWidth)
        val newHeight = (newWidth * ratio).toInt()
        val centerX = params.x + params.width / 2f
        val centerY = params.y + params.height / 2f
        params.width = newWidth
        params.height = newHeight
        params.x = (centerX - newWidth / 2f).toInt()
        params.y = (centerY - newHeight / 2f).toInt()
        clampWindowPosition()
        updateViewPosition()
    }

    private fun cornerAt(x: Float, y: Float): Int {
        val size = dp(cornerSizeDp).toFloat()
        val w = floatingView.width.toFloat()
        val h = floatingView.height.toFloat()
        val nearRight = x >= w - size
        val nearLeft = x <= size
        val nearBottom = y >= h - size
        val nearTop = y <= size
        return when {
            nearRight && nearBottom -> 1
            nearLeft && nearBottom -> 2
            nearRight && nearTop -> 3
            nearLeft && nearTop -> 4
            else -> 0
        }
    }

    private val scaleGestureDetector by lazy {
        ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                cancelAnimator()
                pinching = true
                resizeCorner = 0
                cornerDown = 0
                pinchStartWidth = params.width
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (pinching) resizeFromPinch((pinchStartWidth * detector.scaleFactor).toInt())
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                pinching = false
                startEdgeAnimation()
            }
        })
    }

    private fun screenBounds(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
        }
    }

    private fun clampWindowPosition() {
        val (screenWidth, screenHeight) = screenBounds()
        params.width = params.width.coerceAtMost(screenWidth)
        params.height = params.height.coerceAtMost(screenHeight)
        params.x = params.x.coerceIn(0, max(0, screenWidth - params.width))
        params.y = params.y.coerceIn(0, max(0, screenHeight - params.height))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun updateViewPosition() {
        try {
            windowManager.updateViewLayout(floatingView, params)
        } catch (e: Exception) {
            AppLog.put("VideoPlayService: play", e)
        }
    }

    private fun cancelAnimator() {
        animator?.cancel()
    }

    private val layoutParamsXProperty =
        object : FloatPropertyCompat<WindowManager.LayoutParams>("x") {
            override fun getValue(layoutParams: WindowManager.LayoutParams): Float {
                return layoutParams.x.toFloat()
            }

            override fun setValue(layoutParams: WindowManager.LayoutParams, value: Float) {
                layoutParams.x = value.toInt()
                clampWindowPosition()
                updateViewPosition()
            }
        }

    private fun startEdgeAnimation() {
        val (screenWidth, screenHeight) = screenBounds()
        val viewWidth = floatingView.width
        val viewHeight = floatingView.height
        val currentX = params.x
        val endX = if (viewWidth == screenWidth) {
            0
        } else if (currentX + viewWidth / 2 > screenWidth / 2) {
            max(0, screenWidth - viewWidth - dp(16))
        } else {
            dp(16)
        }
        val currentY = params.y
        val endY = currentY.coerceIn(dp(16), max(dp(16), screenHeight - viewHeight - dp(16)))
        if (endY != currentY) {
            ObjectAnimator.ofInt(currentY, endY).apply {
                duration = 200
                interpolator = DecelerateInterpolator()
                addUpdateListener { animation ->
                    params.y = animation.animatedValue as Int
                    clampWindowPosition()
                    updateViewPosition()
                }
                start()
            }
        }
        animator = SpringAnimation(params, layoutParamsXProperty, endX.toFloat()).apply {
            spring.stiffness = SpringForce.STIFFNESS_LOW  // 低刚度更Q弹
            spring.dampingRatio = SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY  // 中等阻尼
            start()
        }
    }

    override fun onCreate() {
        super.onCreate()
        // R3 Bug修复：Android 12+ 要求 startForegroundService 后5秒内必须调用 startForeground()
        // 否则抛出 ForegroundServiceDidNotStartInTimeException 崩溃
        // 必须在所有耗时操作之前调用，确保5秒内完成
        startForegroundNotification()
        initMediaSession()
        initBroadcastReceiver()
        // P1-5 AppFreeze修复：loadBitmap 的 .get() 在 execute{} 的 IO 线程中执行，不阻塞主线程
        execute {
            ImageLoader
                .loadBitmap(this@VideoPlayService, VideoPlay.getDisplayCover())
                .submit()
                .get()
        }.onSuccess {
            if (it.width > 16 && it.height > 16) {
                cover = it
                upMediaMetadata()
                upVideoPlayNotification()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // P0-2 悬浮窗不展示修复：
        // 之前在 onStartCommand 中检查权限，没权限时 stopSelf() 导致服务83ms就销毁
        // 现在权限检查已移到 Activity.startFloatingWindow() 中预检查
        // Service 收到启动请求说明权限已通过，直接执行
        if (intent == null) return START_NOT_STICKY
        intent.action?.let { action ->
            when (action) {
                IntentAction.pause -> pause()
                IntentAction.resume -> resume()
                IntentAction.prev -> VideoPlay.upDurIndex(-1, playerView)
                IntentAction.next -> VideoPlay.upDurIndex(1, playerView)
                IntentAction.stop -> stop()
            }
            return super.onStartCommand(intent, flags, startId)
        }
        isNew = intent.getBooleanExtra("isNew", true)
        layoutModeOverride = intent.getIntExtra(PreferKey.layoutModeOverride, -1).takeIf { it in 0..1 } ?: -1
        if (isNew) {
            intent.getStringExtra("videoUrl")?.let {
                VideoPlay.videoUrl = it
                VideoPlay.singleUrl = true
            }
            intent.getStringExtra("videoTitle")?.let {
                VideoPlay.videoTitle = it
            }
            val sourceKey = intent.getStringExtra("sourceKey")
            val sourceType = intent.getIntExtra("sourceType", 0)
            val bookUrl = intent.getStringExtra("bookUrl")
            val record = intent.getStringExtra("record")
            VideoPlay.inBookshelf = intent.getBooleanExtra("inBookshelf", true)
            lifecycleScope.launch {
                if (!VideoPlay.initSource(sourceKey, sourceType, bookUrl, record)) {
                    stopSelf()
                    return@launch
                }
                VideoPlay.startPlay(playerView)
                VideoPlay.saveRead()
            }
        } else {
            VideoPlay.clonePlayState(playerView)
            playerView.setSurfaceToPlay()
            playerView.startAfterPrepared()
        }
        setupPlayerView()
        if (floatingView.parent == null) {
            createFloatingWindow()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    @SuppressLint("UnspecifiedImmutableFlag")
    private fun initMediaSession() {
        mediaSessionCompat.setFlags(
            MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
        )
        mediaSessionCompat.setCallback(object : MediaSessionCompat.Callback() {
            override fun onSeekTo(pos: Long) = playerView.seekTo(pos)
            override fun onPlay() = resume()
            override fun onPause() = pause()
            override fun onCustomAction(action: String?, extras: Bundle?) {
                action ?: return
                when (action) {
                    APP_ACTION_STOP -> stop()
                }
            }
            override fun onSkipToPrevious() {
                super.onSkipToPrevious()
                VideoPlay.upDurIndex(-1, playerView)
            }
            override fun onSkipToNext() {
                super.onSkipToNext()
                VideoPlay.upDurIndex(1, playerView)
            }
        })
        mediaSessionCompat.setMediaButtonReceiver(
            broadcastPendingIntent<MediaButtonReceiver>(Intent.ACTION_MEDIA_BUTTON)
        )
        mediaSessionCompat.isActive = true
    }

    private fun upVideoPlayNotification() {
        upNotificationJob = execute {
            try {
                val notification = createNotification()
                notificationManager.notify(NotificationId.VideoPlayService, notification.build())
            } catch (e: Exception) {
                AppLog.put("创建视频播放通知出错,${e.localizedMessage}", e, true)
            }
        }
    }

    override fun startForegroundNotification() {
        try {
            val notification = createNotification()
            startForeground(NotificationId.VideoPlayService, notification.build())
        } catch (e: Exception) {
            AppLog.put("创建视频播放通知出错,${e.localizedMessage}", e, true)
            //创建通知出错不结束服务就会崩溃,服务必须绑定通知
            stopSelf()
        }
    }

    /**
     * 断开耳机监听
     */
    private fun initBroadcastReceiver() {
        broadcastReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (AudioManager.ACTION_AUDIO_BECOMING_NOISY == intent.action) {
                    pause()
                }
            }
        }
        val intentFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        registerReceiver(broadcastReceiver, intentFilter)
    }

    /**
     * 暂停播放
     */
    private fun pause(fromCB: Boolean = false) {
        try {
            pause = true
            upPlayProgressJob?.cancel()
            if (!fromCB) {
                playerView.onVideoPause()
            }
            upMediaSessionPlaybackState(PlaybackStateCompat.STATE_PAUSED)
            upVideoPlayNotification()
        } catch (e: Exception) {
            e.printOnDebug()
        }
    }

    /**
     * 恢复播放
     */
    @SuppressLint("WakelockTimeout")
    private fun resume(fromCB: Boolean = false) {
        try {
            pause = false
            if (!fromCB) {
                playerView.onVideoResume()
            }
            upPlayProgress()
            upVideoPlayNotification()
        } catch (e: Exception) {
            e.printOnDebug()
            stop()
        }
    }

    /**
     * 每隔0.5秒发送播放进度
     */
    private fun upPlayProgress() {
        upPlayProgressJob?.cancel()
        upPlayProgressJob = lifecycleScope.launch {
            while (isActive) {
                upMediaSessionPlaybackState(PlaybackStateCompat.STATE_PLAYING)
                pause = false
                delay(500)
            }
        }
    }

    private fun upMediaSessionPlaybackState(state: Int) {
        mediaSessionCompat.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(MediaHelp.MEDIA_SESSION_ACTIONS)
                .setState(state, playerView.getCurrentPositionWhenPlaying(), 1f)
                .addCustomAction(
                    APP_ACTION_STOP,
                    getString(R.string.stop),
                    R.drawable.ic_stop_black_24dp
                )
                .build()
        )
    }

    private fun createNotification(): NotificationCompat.Builder {
        val nTitle = getString(R.string.audio_play_t) + ": $VideoPlay.videoTitle"
        val nSubtitle = getString(R.string.audio_play_s)
        // 播放控制不放入通知栏：仅保留最小化前台通知（Android 前台服务必需），
        // 移除播放控制按钮与 MediaStyle，播放控制由播放器界面与悬浮窗承载
        return NotificationCompat.Builder(this@VideoPlayService, AppConst.channelIdReadAloud)
            .setSmallIcon(R.drawable.ic_volume_up)
            .setSubText(getString(R.string.video))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentTitle(nTitle)
            .setContentText(nSubtitle)
            .setContentIntent(
                activityPendingIntent<VideoPlayerActivity>("activity") {
                    putExtra("isNew", false)
                    putExtra(PreferKey.layoutModeOverride, 1)
                }
            )
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
    }

    @OptIn(UnstableApi::class)
    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    private fun createFloatingWindow() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val (screenWidth, screenHeight) = screenBounds()
        val videoWidth = playerView.currentVideoWidth
        val videoHeight = playerView.currentVideoHeight
        val windowWidth = if (videoHeight > videoWidth * 1.2) {
            screenWidth / 2 //竖屏时为屏幕的1/2
        } else {
            screenWidth * 3 / 4 //默认为屏幕3/4宽
        }
        val aspectRatio = if (videoWidth > 0 && videoHeight > 0) {
            videoHeight.toFloat() / videoWidth
        } else {
            9f / 16f
        }
        val maxHeight = screenHeight * 3 / 4
        val maxWidthForAspect = (maxHeight / aspectRatio).toInt()
        val boundedWidth = min(windowWidth, min(screenWidth, maxWidthForAspect))
        val windowHeight = (boundedWidth * aspectRatio).toInt().coerceAtLeast(1)
        // 设置窗口参数
        params = WindowManager.LayoutParams(
            boundedWidth,
            windowHeight,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.TOP
            x = dp(16).coerceAtMost(max(0, screenWidth - boundedWidth))
            y = (screenHeight / 10).coerceAtMost(max(0, screenHeight - windowHeight))
        }
        floatingView.setOnTouchListener(FloatingTouchListener())
        windowManager.addView(floatingView, params)

    }

    inner class FloatingTouchListener : OnTouchListener {
        private var initialTouchX = 0f
        private var initialTouchY = 0f
        private var initialX = 0
        private var initialY = 0
        private var isClick = true

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, event: MotionEvent): Boolean {
            // 双指伸缩优先；缩放进行中不再当作拖动处理
            if (event.pointerCount >= 2) {
                scaleGestureDetector.onTouchEvent(event)
                isClick = false
                resizeCorner = 0
                suppressDrag = true
                return true
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (suppressDrag) return true
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isClick = true
                    pinching = false
                    suppressDrag = false
                    resizeMoved = false
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    initialX = params.x
                    initialY = params.y
                    cancelAnimator()
                    // 按住四个边角任意一处即可缩放窗口，无需额外的拖放图标
                    resizeCorner = cornerAt(event.x, event.y)
                    if (resizeCorner != 0) {
                        resizeStartX = event.rawX
                        resizeStartY = params.y.toFloat()
                        resizeStartWidth = params.width
                        resizeStartHeight = params.height
                    }
                }

                MotionEvent.ACTION_MOVE -> {
                    // 按下点在边角且已被根布局接管：此时才初始化缩放基准
                    if (resizeCorner == 0 && cornerDown != 0) {
                        resizeCorner = cornerDown
                        resizeStartX = cornerDownRawX
                        resizeStartY = cornerDownParamsY.toFloat()
                        resizeStartWidth = cornerDownWidth
                        resizeStartHeight = params.height
                        isClick = false
                    }
                    val deltaX = event.rawX - (if (cornerDown != 0) cornerDownRawX else initialTouchX)
                    val deltaY = event.rawY - initialTouchY
                    if (resizeCorner != 0) {
                        isClick = false
                        resizeMoved = true
                        resizeFromCorner(deltaX)
                        return true
                    }
                    if (abs(deltaX) > 20 || abs(deltaY) > 20) {
                        isClick = false
                        params.x = (initialX + deltaX).toInt()
                        params.y = (initialY + deltaY).toInt()
                        clampWindowPosition()
                        updateViewPosition()
                        cancelAnimator()
                    } else {
                        isClick = true
                    }
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    // 第二根手指按下：结束边角缩放，交给双指伸缩
                    resizeCorner = 0
                    cornerDown = 0
                    isClick = false
                    return true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasResizing = resizeMoved
                    resizeCorner = 0
                    cornerDown = 0
                    if (suppressDrag) {
                        // 双指伸缩结束后的抬指：不再当作点击或拖动
                        suppressDrag = false
                        pinching = false
                    } else if (wasResizing) {
                        startEdgeAnimation()
                    } else if (isClick) {
                        playerView.showControlUi()
                    } else {
                        startEdgeAnimation()
                    }
                }
            }
            return false
        }
    }


    private fun setupPlayerView() {
        floatingView.findViewById<TextView>(R.id.title)?.text = VideoPlay.videoTitle.orEmpty()
        playerView.fullscreenB.setOnClickListener {
            toggleFullScreen()
        }
        playerView.backButton.setOnClickListener { stop() }
        if (playerView.isInPlayingState) {
            upMediaMetadata()
            upPlayProgress()
        }
        playerView.setVideoAllCallBack(object : GSYSampleCallBack() {
            override fun onPrepared(url: String?, vararg objects: Any?) {
                upMediaMetadata()
                upPlayProgress()
                upVideoPlayNotification()
                //根据实际视频比例再次调整悬浮窗高度,来适配竖屏视频。如果是全屏切换过来的时候不会触发
                val videoWidth = playerView.currentVideoWidth
                val videoHeight = playerView.currentVideoHeight
                val (screenWidth, screenHeight) = screenBounds()
                if (videoWidth > 0 && videoHeight > 0) {
                    val parentWidth = if (videoHeight > videoWidth * 1.2) {
                        VideoPlay.isPortraitVideo = true
                        screenWidth / 2 //竖屏时为屏幕的1/2
                    } else {
                        VideoPlay.isPortraitVideo = false
                        params.width
                    }
                    val aspectRatio = videoHeight.toFloat() / videoWidth.toFloat()
                    params.width = min(parentWidth, screenWidth)
                    val maxHeight = screenHeight * 3 / 4
                    if (params.width * aspectRatio > maxHeight) {
                        params.width = (maxHeight / aspectRatio).toInt()
                    }
                    params.height = (params.width * aspectRatio).toInt()
                    clampWindowPosition()
                    updateViewPosition()
                }
            }
            override fun onAutoComplete(url: String?, vararg objects: Any?) {
                if (!VideoPlay.upDurIndex(1, playerView)) {
                    stop()
                }
            }
            override fun onClickStartIcon(url: String?, vararg objects: Any?) {
                resume(true)
            }
            override fun onClickResume(url: String?, vararg objects: Any?) {
                resume(true)
            }
            override fun onClickStop(url: String?, vararg objects: Any?) {
                pause(true)
            }
        })
    }

    private fun stop() {
        stopSelf()
        pause = true
    }

    private fun toggleFullScreen() {
        VideoPlay.savePlayState(playerView)
        val fullscreenIntent = Intent(this, VideoPlayerActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("isNew", false)
            putExtra(PreferKey.layoutModeOverride, 1)
        }
        playerView.needDestroy = false
        VideoPlay.layoutMode = 1
        startActivity(fullscreenIntent)
    }


    private fun upMediaMetadata() {
        val metadata = MediaMetadataCompat.Builder()
            .putBitmap(MediaMetadataCompat.METADATA_KEY_ART, cover)
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, VideoPlay.videoTitle ?: "null")
            .putText(MediaMetadataCompat.METADATA_KEY_ARTIST, VideoPlay.book?.name ?: "视频播放")
            .putText(MediaMetadataCompat.METADATA_KEY_ALBUM, VideoPlay.book?.author ?: "null")
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, playerView.getDuration())
            .build()
        mediaSessionCompat.setMetadata(metadata)
    }

    override fun onDestroy() {
        super.onDestroy()
        VideoPlay.saveRead()
        try {
            if (::windowManager.isInitialized && floatingView.parent != null) {
                windowManager.removeView(floatingView)
            }
            mediaSessionCompat.release()
            unregisterReceiver(broadcastReceiver)
            upMediaSessionPlaybackState(PlaybackStateCompat.STATE_STOPPED)
            upNotificationJob?.invokeOnCompletion {
                notificationManager.cancel(NotificationId.VideoPlayService)
            }
            playerView.release()
        } catch (e: Exception) {
            AppLog.put("VideoPlayService: release", e)
        }
    }

}
