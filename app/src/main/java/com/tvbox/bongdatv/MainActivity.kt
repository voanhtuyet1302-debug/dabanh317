package com.tvbox.bongdatv

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray
import org.json.JSONTokener

data class MatchItem(
    val title: String,
    val timeInfo: String,
    val category: String, // "LIVE", "UPCOMING", "SCHEDULE"
    val url: String
)

class MainActivity : AppCompatActivity() {

    private val prefsName = "bongda_tv_prefs"
    private val keyBaseUrl = "base_url"
    private val defaultBaseUrl = "https://xoilaczsz.cc/"

    private val allMatches = mutableListOf<MatchItem>()
    private val displayedMatches = mutableListOf<MatchItem>()

    private lateinit var adapter: MatchAdapter
    private lateinit var statusText: TextView
    private lateinit var hiddenWebView: WebView
    private var currentTab = "LIVE"
    private val tabButtons = mutableMapOf<String, Button>()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#101418"))
            setPadding(36, 28, 36, 24)
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val appTitle = TextView(this).apply {
            text = "BÓNG ĐÁ TV"
            setTextColor(Color.parseColor("#4CAF50"))
            textSize = 22f
            setPadding(0, 0, 28, 0)
        }
        headerRow.addView(appTitle)

        val btnLive = createTvButton("Đang diễn ra") { selectTab("LIVE") }
        val btnUpcoming = createTvButton("Sắp diễn ra") { selectTab("UPCOMING") }
        val btnSchedule = createTvButton("Lịch trình") { selectTab("SCHEDULE") }
        val btnReload = createTvButton("Tải lại") { loadMatchesFromWeb() }
        val btnDomain = createTvButton("Đổi tên miền") { showChangeDomainDialog() }

        tabButtons["LIVE"] = btnLive
        tabButtons["UPCOMING"] = btnUpcoming
        tabButtons["SCHEDULE"] = btnSchedule

        headerRow.addView(btnLive)
        headerRow.addView(btnUpcoming)
        headerRow.addView(btnSchedule)
        headerRow.addView(btnReload)
        headerRow.addView(btnDomain)

        statusText = TextView(this).apply {
            text = "Đang kết nối và tải danh sách trận đấu..."
            setTextColor(Color.parseColor("#FFD54F"))
            textSize = 15f
            setPadding(4, 16, 4, 14)
        }

        val recyclerView = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, 3)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            clipToPadding = false
        }

        adapter = MatchAdapter(displayedMatches) { match ->
            val intent = Intent(this, PlayerActivity::class.java).apply {
                putExtra("MATCH_URL", match.url)
                putExtra("BASE_URL", getBaseUrl())
            }
            startActivity(intent)
        }
        recyclerView.adapter = adapter

        hiddenWebView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 1)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString =
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    // Đợi JavaScript trên trang render xong danh sách trận đấu rồi quét lại sau 2.5s và 5s
                    view?.postDelayed({ extractMatchesJs() }, 2500)
                    view?.postDelayed({
                        if (allMatches.isEmpty()) extractMatchesJs()
                    }, 5500)
                }
            }
        }

        root.addView(headerRow)
        root.addView(statusText)
        root.addView(recyclerView)
        root.addView(hiddenWebView)
        setContentView(root)

        updateTabVisuals()
        btnLive.requestFocus()
        loadMatchesFromWeb()
    }

    private fun getBaseUrl(): String {
        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        return prefs.getString(keyBaseUrl, defaultBaseUrl) ?: defaultBaseUrl
    }

    private fun saveBaseUrl(newUrl: String) {
        var formatted = newUrl.trim()
        if (!formatted.startsWith("http://") && !formatted.startsWith("https://")) {
            formatted = "https://$formatted"
        }
        if (!formatted.endsWith("/")) {
            formatted += "/"
        }
        getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .edit()
            .putString(keyBaseUrl, formatted)
            .apply()
    }

    private fun showChangeDomainDialog() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(getBaseUrl())
            setSelection(text.length)
            setPadding(32, 24, 32, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("Nhập địa chỉ trang web bóng đá")
            .setView(input)
            .setPositiveButton("Lưu & Tải lại") { _, _ ->
                val entered = input.text.toString()
                if (entered.isNotBlank()) {
                    saveBaseUrl(entered)
                    loadMatchesFromWeb()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun createTvButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            isFocusable = true
            isFocusableInTouchMode = false
            setTextColor(Color.WHITE)
            background = buildRoundedBg("#263238", "#37474F")
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 14 }
            layoutParams = lp
            setPadding(26, 12, 26, 12)

            setOnFocusChangeListener { _, _ -> updateTabVisuals() }
            setOnClickListener { onClick() }
        }
    }

    private fun updateTabVisuals() {
        val allBtns = mutableListOf<Pair<String?, Button>>()
        tabButtons.forEach { (k, b) -> allBtns.add(k to b) }

        val header = statusText.parent as? LinearLayout
        val row = header?.getChildAt(0) as? LinearLayout
        if (row != null) {
            for (i in 0 until row.childCount) {
                val child = row.getChildAt(i)
                if (child is Button && !tabButtons.containsValue(child)) {
                    allBtns.add(null to child)
                }
            }
        }

        for ((tabKey, btn) in allBtns) {
            val isFocused = btn.hasFocus()
            val isSelectedTab = tabKey != null && tabKey == currentTab
            btn.background = when {
                isFocused -> buildRoundedBg("#E53935", "#FFFFFF")
                isSelectedTab -> buildRoundedBg("#2E7D32", "#81C784")
                else -> buildRoundedBg("#263238", "#37474F")
            }
        }
    }

    private fun buildRoundedBg(fillHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 14f
            setColor(Color.parseColor(fillHex))
            setStroke(3, Color.parseColor(strokeHex))
        }
    }

    private fun loadMatchesFromWeb() {
        val url = getBaseUrl()
        statusText.text = "Đang đồng bộ danh sách trận đấu từ $url ..."
        allMatches.clear()
        displayedMatches.clear()
        adapter.notifyDataSetChanged()
        hiddenWebView.loadUrl(url)
    }

    private fun extractMatchesJs() {
        val js = """
            (function() {
                var results = [];
                var seen = {};
                var anchors = document.querySelectorAll('a[href]');
                for (var i = 0; i < anchors.length; i++) {
                    var a = anchors[i];
                    var href = a.href || '';
                    if (!href || href.indexOf('javascript:') === 0 || href.slice(-1) === '#') continue;

                    var card = a.closest('[class*="match"], [class*="grid"], [class*="item"], li, article') || a;
                    var rawText = (card.innerText || a.innerText || '').replace(/\s+/g, ' ').trim();
                    if (rawText.length < 6 || rawText.length > 260) continue;

                    var lowerHref = href.toLowerCase();
                    var lowerText = rawText.toLowerCase();
                    var cardHtml = (card.innerHTML || '').toLowerCase();

                    var looksLikeMatch =
                        lowerHref.indexOf('truc-tiep') !== -1 ||
                        lowerHref.indexOf('/match') !== -1 ||
                        lowerHref.indexOf('/live') !== -1 ||
                        lowerHref.indexOf('-vs-') !== -1 ||
                        /\b\d{1,2}:\d{2}\b/.test(lowerText) ||
                        (a.closest('[class*="match"]') !== null);

                    if (!looksLikeMatch || seen[href]) continue;
                    seen[href] = true;

                    var category = 'SCHEDULE';
                    var isLive =
                        lowerText.indexOf('live') !== -1 ||
                        lowerText.indexOf('đang đá') !== -1 ||
                        lowerText.indexOf('trực tiếp') !== -1 ||
                        lowerText.indexOf('hiệp 1') !== -1 ||
                        lowerText.indexOf('hiệp 2') !== -1 ||
                        lowerText.indexOf('ht') !== -1 ||
                        cardHtml.indexOf('is-live') !== -1 ||
                        cardHtml.indexOf('status-live') !== -1 ||
                        cardHtml.indexOf('icon-live') !== -1;

                    var timeMatch = rawText.match(/\b(\d{1,2}:\d{2})(\s+\d{1,2}[\/\-]\d{1,2})?\b/);
                    var timeStr = timeMatch ? timeMatch[0] : '';

                    if (isLive) {
                        category = 'LIVE';
                    } else if (
                        lowerText.indexOf('sắp') !== -1 ||
                        lowerText.indexOf('hôm nay') !== -1 ||
                        timeStr !== ''
                    ) {
                        category = 'UPCOMING';
                    }

                    results.push({
                        title: rawText,
                        timeInfo: isLive ? 'ĐANG TRỰC TIẾP' : (timeStr !== '' ? ('Giờ đấu: ' + timeStr) : 'Lịch thi đấu'),
                        category: category,
                        url: href
                    });
                }
                return JSON.stringify(results);
            })();
        """.trimIndent()

        hiddenWebView.evaluateJavascript(js) { rawResult ->
            if (rawResult.isNullOrBlank() || rawResult == "null") return@evaluateJavascript
            try {
                val jsonString = JSONTokener(rawResult).nextValue() as? String ?: return@evaluateJavascript
                val arr = JSONArray(jsonString)
                val parsed = mutableListOf<MatchItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    parsed.add(
                        MatchItem(
                            title = obj.optString("title", "Trận đấu"),
                            timeInfo = obj.optString("timeInfo", ""),
                            category = obj.optString("category", "SCHEDULE"),
                            url = obj.optString("url", "")
                        )
                    )
                }
                if (parsed.isNotEmpty()) {
                    allMatches.clear()
                    allMatches.addAll(parsed)
                    selectTab(currentTab)
                } else {
                    statusText.text = "Chưa tìm thấy trận đấu trên ${getBaseUrl()} (Bấm Tải lại hoặc Đổi tên miền nếu trang đổi địa chỉ)"
                }
            } catch (e: Exception) {
                statusText.text = "Lỗi đọc danh sách trận đấu: ${e.message}"
            }
        }
    }

    private fun selectTab(tab: String) {
        currentTab = tab
        updateTabVisuals()
        displayedMatches.clear()

        when (tab) {
            "LIVE" -> {
                val liveList = allMatches.filter { it.category == "LIVE" }
                if (liveList.isNotEmpty()) {
                    displayedMatches.addAll(liveList)
                    statusText.text = "Đang diễn ra: ${liveList.size} trận trực tiếp"
                } else if (allMatches.isNotEmpty()) {
                    displayedMatches.addAll(allMatches)
                    statusText.text = "Hiện chưa có trận gắn nhãn Live riêng — đang hiển thị toàn bộ ${allMatches.size} trận"
                }
            }
            "UPCOMING" -> {
                val upcomingList = allMatches.filter { it.category == "UPCOMING" }
                displayedMatches.addAll(if (upcomingList.isNotEmpty()) upcomingList else allMatches)
                statusText.text = "Sắp diễn ra: ${displayedMatches.size} trận"
            }
            else -> {
                displayedMatches.addAll(allMatches)
                statusText.text = "Lịch trình tổng hợp: ${displayedMatches.size} trận"
            }
        }
        adapter.notifyDataSetChanged()
    }

    inner class MatchAdapter(
        private val items: List<MatchItem>,
        private val onClick: (MatchItem) -> Unit
    ) : RecyclerView.Adapter<MatchAdapter.MatchVH>() {

        inner class MatchVH(
            val container: LinearLayout,
            val badgeView: TextView,
            val titleView: TextView
        ) : RecyclerView.ViewHolder(container)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MatchVH {
            val badge = TextView(parent.context).apply {
                textSize = 13f
                setPadding(0, 0, 0, 8)
            }
            val title = TextView(parent.context).apply {
                setTextColor(Color.WHITE)
                textSize = 16f
                maxLines = 4
            }
            val box = LinearLayout(parent.context).apply {
                orientation = LinearLayout.VERTICAL
                isFocusable = true
                isFocusableInTouchMode = false
                background = buildRoundedBg("#1C242B", "#2C3842")
                setPadding(24, 20, 24, 20)
                val lp = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(12, 12, 12, 12)
                }
                layoutParams = lp

                setOnFocusChangeListener { v, hasFocus ->
                    v.background = if (hasFocus) {
                        buildRoundedBg("#1565C0", "#FFFFFF")
                    } else {
                        buildRoundedBg("#1C242B", "#2C3842")
                    }
                    v.scaleX = if (hasFocus) 1.03f else 1.0f
                    v.scaleY = if (hasFocus) 1.03f else 1.0f
                }

                addView(badge)
                addView(title)
            }
            return MatchVH(box, badge, title)
        }

        override fun onBindViewHolder(holder: MatchVH, position: Int) {
            val item = items[position]
            holder.badgeView.text = if (item.category == "LIVE") "● ${item.timeInfo}" else item.timeInfo
            holder.badgeView.setTextColor(
                if (item.category == "LIVE") Color.parseColor("#FF5252") else Color.parseColor("#81C784")
            )
            holder.titleView.text = item.title
            holder.container.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size
    }

    override fun onDestroy() {
        hiddenWebView.destroy()
        super.onDestroy()
    }
}
