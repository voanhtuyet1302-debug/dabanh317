package com.tvbox.bongdatv

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

class PlayerActivity : AppCompatActivity() {

    private var exoPlayer: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var webView: WebView
    private lateinit var loadingText: TextView

    @Volatile
    private var nativeStreamStarted = false

    private val desktopUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Giữ sáng màn hình TV suốt trận và ẩn toàn bộ thanh hệ thống
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        val matchUrl = intent.getStringExtra("MATCH_URL")
        val baseOrigin = (intent.getStringExtra("BASE_URL") ?: "https://xoilaczsz.cc/").trimEnd('/')
        if (matchUrl.isNullOrBlank()) {
            finish()
            return
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        playerView = PlayerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            useController = true
            controllerAutoShow = false
            visibility = View.GONE
        }

        loadingText = TextView(this).apply {
            text = "Đang mở luồng video trực tiếp (đã tắt bình luận chữ)..."
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.INVISIBLE
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString = desktopUserAgent
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString() ?: return null
                    val lower = reqUrl.lowercase()
                    if (!nativeStreamStarted && (lower.contains(".m3u8") || lower.contains(".flv"))) {
                        nativeStreamStarted = true
                        val referer = request.requestHeaders["Referer"] ?: matchUrl
                        runOnUiThread {
                            playDirectStream(reqUrl, referer, baseOrigin)
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    // Tự động kích hoạt nút Play trên trình phát để trang gọi luồng video ngay
                    view?.postDelayed({ triggerAutoPlayJs() }, 1500)
                    view?.postDelayed({ triggerAutoPlayJs() }, 3500)

                    // Dự phòng sau 7 giây nếu luồng phát nằm trong iframe đóng:
                    // Xóa toàn bộ khung chat chữ, banner và chỉ hiển thị đúng khung hình video 100% màn hình
                    view?.postDelayed({
                        if (!nativeStreamStarted) {
                            isolateVideoElementOnly()
                        }
                    }, 7000)
                }
            }
        }

        root.addView(webView)
        root.addView(playerView)
        root.addView(loadingText)
        setContentView(root)

        webView.loadUrl(matchUrl)
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun triggerAutoPlayJs() {
        if (nativeStreamStarted) return
        val js = """
            (function() {
                var playSelectors = [
                    '.vjs-big-play-button',
                    '.jw-icon-display',
                    '.dplayer-play-icon',
                    '.art-state',
                    '[class*="play-btn"]',
                    'button[aria-label*="Play"]'
                ];
                playSelectors.forEach(function(sel) {
                    var btn = document.querySelector(sel);
                    if (btn) btn.click();
                });
                var videos = document.querySelectorAll('video');
                videos.forEach(function(v) {
                    v.muted = false;
                    var p = v.play();
                    if (p && p.catch) p.catch(function(){});
                });
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    @OptIn(UnstableApi::class)
    private fun playDirectStream(streamUrl: String, referer: String, origin: String) {
        // Ngắt hẳn WebView ngầm để loại bỏ 100% khung chat chữ và tiết kiệm RAM cho đầu TV Box
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.visibility = View.GONE
        loadingText.visibility = View.GONE
        playerView.visibility = View.VISIBLE
        playerView.requestFocus()

        val headers = mapOf(
            "Referer" to referer,
            "Origin" to origin
        )

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(desktopUserAgent)
            .setDefaultRequestProperties(headers)
            .setAllowCrossProtocolRedirects(true)

        exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .also { player ->
                playerView.player = player
                player.setMediaItem(MediaItem.fromUri(streamUrl))
                player.prepare()
                player.playWhenReady = true
            }
    }

    private fun isolateVideoElementOnly() {
        val isolateJs = """
            (function() {
                var style = document.createElement('style');
                style.innerHTML = `
                    header, footer, nav, aside,
                    [class*="chat"], [id*="chat"],
                    [class*="comment"], [id*="comment"],
                    [class*="banner"], [class*="ads"], [id*="ads"] {
                        display: none !important;
                        width: 0 !important;
                        height: 0 !important;
                    }
                    html, body {
                        margin: 0 !important;
                        padding: 0 !important;
                        background: #000 !important;
                        overflow: hidden !important;
                    }
                `;
                document.head.appendChild(style);

                var target = document.querySelector(
                    'video, iframe[src*="player"], iframe[src*="live"], iframe[src*="embed"], .player-container iframe, #player'
                );
                if (target) {
                    document.body.innerHTML = '';
                    target.style.position = 'fixed';
                    target.style.top = '0';
                    target.style.left = '0';
                    target.style.width = '100vw';
                    target.style.height = '100vh';
                    target.style.zIndex = '999999';
                    target.style.border = 'none';
                    target.style.background = '#000';
                    document.body.appendChild(target);
                }
            })();
        """.trimIndent()
        webView.evaluateJavascript(isolateJs, null)
        loadingText.visibility = View.GONE
        webView.visibility = View.VISIBLE
    }

    override fun onStop() {
        super.onStop()
        exoPlayer?.release()
        exoPlayer = null
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
