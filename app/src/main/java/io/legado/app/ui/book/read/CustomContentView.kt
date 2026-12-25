package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.net.URLConnection

class CustomContentBridge(
    private val handler: Handler,
    private val contextProvider: () -> String,
    private val onNext: () -> Unit,
    private val onPrev: () -> Unit,
    private val onToggleMenu: () -> Unit,
    private val onToast: (String) -> Unit,
    private val onOpenLink: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    @Volatile
    private var destroyed = false

    fun destroy() {
        destroyed = true
    }

    private fun post(action: () -> Unit) {
        if (destroyed) return
        handler.post { if (!destroyed) action() }
    }

    @JavascriptInterface
    fun getContext(): String = if (destroyed) "{}" else contextProvider()

    @JavascriptInterface
    fun next() {
        post(onNext)
    }

    @JavascriptInterface
    fun prev() {
        post(onPrev)
    }

    @JavascriptInterface
    fun toggleMenu() {
        post(onToggleMenu)
    }

    @JavascriptInterface
    fun toast(message: String?) {
        if (destroyed || message.isNullOrBlank()) return
        val text = message.take(300)
        post { onToast(text) }
    }

    @JavascriptInterface
    fun openLink(url: String?) {
        if (destroyed || url.isNullOrBlank() || url.length > 2048) return
        val uri = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        post { onOpenLink(uri.toString()) }
    }

    @JavascriptInterface
    fun log(level: String?, message: String?) {
        if (destroyed) return
        val safeLevel = level?.takeIf { it in setOf("debug", "info", "warn", "error") } ?: "info"
        val text = message.orEmpty().take(1000)
        val priority = when (safeLevel) {
            "error" -> Log.ERROR
            "warn" -> Log.WARN
            "debug" -> Log.DEBUG
            else -> Log.INFO
        }
        Log.println(priority, TAG, text)
        if (safeLevel == "error" && text.isNotBlank()) {
            post { onError(text) }
        }
    }

    companion object {
        private const val TAG = "CustomContentView"
    }
}

@SuppressLint("SetJavaScriptEnabled")
class CustomContentView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    interface Callback {
        fun onNextChapter()
        fun onPrevChapter()
        fun onToggleMenu()
        fun onToast(message: String)
        fun onOpenLink(url: String)
        fun onError(message: String)
    }

    var callback: Callback? = null

    @Volatile
    private var contextJson: String = "{}"
    private var currentCode: String? = null
    private var pageReady = false
    private var pendingContextJson: String? = null
    private var loadedContextJson: String? = null
    private var lastAppliedContextJson: String? = null
    private var destroyed = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bridge = CustomContentBridge(
        handler = mainHandler,
        contextProvider = { contextJson },
        onNext = { callback?.onNextChapter() },
        onPrev = { callback?.onPrevChapter() },
        onToggleMenu = { callback?.onToggleMenu() },
        onToast = { callback?.onToast(it) },
        onOpenLink = { callback?.onOpenLink(it) },
        onError = { callback?.onError(it) },
    )
    private val gson = Gson()
    private val webView = WebView(context).apply {
        setBackgroundColor(Color.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.domStorageEnabled = false
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.setSupportMultipleWindows(false)
        settings.setGeolocationEnabled(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        addJavascriptInterface(bridge, "Android")
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?,
            ): Boolean = false
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean = true

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean = true

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val uri = request?.url ?: return null
                return when (uri.scheme?.lowercase()) {
                    "content", "file" -> openLocalResource(uri)
                    else -> null
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                pageReady = true
                val pending = pendingContextJson
                if (pending != null && pending != loadedContextJson) {
                    loadedContextJson = pending
                    evaluateUpdate(pending)
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                pageReady = false
                currentCode = null
                callback?.onError("渲染进程已退出")
                return true
            }
        }
    }

    init {
        visibility = GONE
        addView(
            webView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun render(code: String, nextContextJson: String) {
        if (destroyed) return
        if (code.isBlank()) {
            hide()
            return
        }
        if (visibility != VISIBLE) visibility = VISIBLE
        contextJson = nextContextJson
        if (currentCode != code) {
            loadPage(code, nextContextJson)
            return
        }
        if (pageReady && nextContextJson == lastAppliedContextJson) return
        lastAppliedContextJson = nextContextJson
        pendingContextJson = nextContextJson
        if (pageReady) {
            loadedContextJson = nextContextJson
            evaluateUpdate(nextContextJson)
        }
    }

    fun hide() {
        if (destroyed) return
        visibility = GONE
        currentCode = null
        pageReady = false
        pendingContextJson = null
        loadedContextJson = null
        lastAppliedContextJson = null
        runCatching { webView.stopLoading() }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        bridge.destroy()
        callback = null
        runCatching {
            webView.stopLoading()
            webView.removeJavascriptInterface("Android")
            webView.destroy()
        }
    }

    private fun openLocalResource(uri: Uri): WebResourceResponse? {
        return runCatching {
            val mime = when (uri.scheme?.lowercase()) {
                "content" -> context.contentResolver.getType(uri)
                else -> null
            } ?: guessMime(uri)
            val stream = when (uri.scheme?.lowercase()) {
                "content" -> context.contentResolver.openInputStream(uri)
                else -> uri.path?.let { File(it).inputStream() }
            } ?: return null
            WebResourceResponse(mime, null, stream)
        }.getOrNull()
    }

    private fun guessMime(uri: Uri): String {
        val name = uri.lastPathSegment.orEmpty()
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)?.let { return it }
        }
        return URLConnection.guessContentTypeFromName(name) ?: "application/octet-stream"
    }

    private fun loadPage(code: String, nextContextJson: String) {
        currentCode = code
        pageReady = false
        pendingContextJson = nextContextJson
        loadedContextJson = nextContextJson
        lastAppliedContextJson = nextContextJson
        webView.loadDataWithBaseURL(
            BASE_URL,
            buildHtml(code, nextContextJson),
            "text/html",
            "UTF-8",
            null,
        )
    }

    private fun buildHtml(code: String, nextContextJson: String): String {
        val runtime = runCatching {
            context.applicationContext.assets.open(RUNTIME_ASSET)
                .bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault(fallbackRuntime())
        val boot = JsonObject().apply {
            addProperty("code", code)
            val parsed = runCatching { JsonParser.parseString(nextContextJson) }.getOrNull()
            if (parsed != null && parsed.isJsonObject) {
                add("context", parsed)
            } else {
                add("context", JsonObject())
            }
        }
        val bootJson = escapeForInlineScript(gson.toJson(boot))
        return runtime.replace("__RD_BOOT_SCRIPT__", "window.__RD_BOOT__ = $bootJson;")
    }

    private fun evaluateUpdate(nextContextJson: String) {
        val js = "window.__RD_update(${escapeForScript(nextContextJson)});"
        webView.evaluateJavascript(js, null)
    }

    private fun escapeForInlineScript(json: String): String = json
        .replace("</", "<\\/")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

    private fun escapeForScript(json: String): String = json
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")

    private fun fallbackRuntime(): String = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src data: content: file: http: https:; font-src data:; connect-src 'none'; media-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'">
<style>html,body{margin:0;padding:0;background:var(--rd-bg,transparent);color:var(--rd-text,#222);}#rd-root{width:100%;box-sizing:border-box;}#rd-root *{box-sizing:border-box;}</style>
<style id="rd-user-css"></style>
<script>__RD_BOOT_SCRIPT__</script>
<script>
(function () {
  "use strict";
  var boot = window.__RD_BOOT__ || {};
  var bridge = window.Android || null;
  var context = boot.context || {};
  var listeners = { data: [], theme: [], error: [] };
  var user = { css: "", html: "", js: "" };
  function clone(v) { if (v == null) return null; try { return JSON.parse(JSON.stringify(v)); } catch (e) { return v; } }
  function emit(type, payload) {
    var list = listeners[type] || [];
    for (var i = 0; i < list.length; i++) { try { list[i](clone(payload)); } catch (e) { reportError(e); } }
  }
  function reportError(error) {
    var message = error && error.message ? error.message : String(error || "未知错误");
    emit("error", { message: message });
    try { if (bridge && bridge.log) bridge.log("error", message); } catch (e) {}
  }
  function escapeHtml(v) {
    return String(v == null ? "" : v).replace(/[&<>"']/g, function (ch) {
      if (ch === "&") return "&amp;";
      if (ch === "<") return "&lt;";
      if (ch === ">") return "&gt;";
      if (ch === '"') return "&quot;";
      return "&#39;";
    });
  }
  function replaceToken(text, token, value) {
    return text.replace(new RegExp("\\{\\{\\s*" + token + "\\s*\\}\\}", "g"), function () { return value; });
  }
  function applyTemplate(template, asHtml) {
    var vals = {
      book: context.book == null ? "" : String(context.book),
      author: context.author == null ? "" : String(context.author),
      chapter: context.chapter == null ? "" : String(context.chapter),
      title: context.title == null ? "" : String(context.title),
      index: context.index == null ? "" : String(context.index),
      total: context.total == null ? "" : String(context.total),
      content: context.content == null ? "" : String(context.content),
      images: Array.isArray(context.images) ? context.images.map(function (src) {
        return '<img src="' + escapeHtml(String(src == null ? "" : src).trim()) + '" alt="">';
      }).join("\n") : ""
    };
    var result = template || "";
    var textTokens = ["book", "author", "chapter", "title", "index", "total"];
    for (var i = 0; i < textTokens.length; i++) {
      var token = textTokens[i];
      var value = asHtml ? escapeHtml(vals[token]) : vals[token];
      result = replaceToken(result, token, value);
    }
    result = replaceToken(result, "images", vals.images);
    result = replaceToken(result, "content", vals.content);
    return result;
  }
  function extractBlocks(code, tag) {
    var regex = new RegExp("<" + tag + "\\b([^>]*)>([\\s\\S]*?)<\\/" + tag + ">", "gi");
    var blocks = [];
    var rest = code.replace(regex, function (_, attrs, body) { blocks.push(body); return ""; });
    return { blocks: blocks, rest: rest };
  }
  function applyTheme() {
    var theme = context.theme || {};
    var root = document.documentElement;
    if (theme.background) root.style.setProperty("--rd-bg", String(theme.background));
    if (theme.text) root.style.setProperty("--rd-text", String(theme.text));
    if (theme.accent) root.style.setProperty("--rd-accent", String(theme.accent));
    root.classList.toggle("rd-night", !!theme.night);
  }
  function applyContent() {
    var styleEl = document.getElementById("rd-user-css");
    if (styleEl) styleEl.textContent = applyTemplate(user.css, false);
    var root = document.getElementById("rd-root");
    if (root) root.innerHTML = applyTemplate(user.html, true);
  }
  function callBridge(name, args) {
    try {
      if (!bridge || typeof bridge[name] !== "function") return false;
      return bridge[name].apply(bridge, args || []) !== false;
    } catch (e) { reportError(e); return false; }
  }
  window.__RD = {
    getContext: function () { return clone(context) || {}; },
    on: function (event, callback) {
      if (!listeners[event] || typeof callback !== "function") return function () {};
      listeners[event].push(callback);
      return function () {
        var index = listeners[event].indexOf(callback);
        if (index >= 0) listeners[event].splice(index, 1);
      };
    },
    next: function () { return callBridge("next", []); },
    prev: function () { return callBridge("prev", []); },
    toast: function (message) { return callBridge("toast", [String(message == null ? "" : message)]); },
    openLink: function (url) { return callBridge("openLink", [String(url || "")]); },
    toggleMenu: function () { return callBridge("toggleMenu", []); },
    reportError: function (error) { reportError(error); }
  };
  window.__RD_update = function (next) {
    if (!next || typeof next !== "object") return;
    context = next;
    applyTheme();
    applyContent();
    emit("data", context);
    emit("theme", context.theme || {});
  };
  window.onerror = function (message, source, line, column, error) {
    reportError(error || { message: message + " (" + line + ":" + column + ")" });
    return false;
  };
  window.addEventListener("unhandledrejection", function (event) {
    reportError(event ? event.reason : "未处理的 Promise 异常");
  });
  document.addEventListener("click", function (event) {
    var node = event.target;
    if (!node || node.tagName !== "A") return;
    var href = node.getAttribute("href") || "";
    if (!href) return;
    event.preventDefault();
    window.__RD.openLink(href);
  }, false);
  function init() {
    var code = boot.code || "";
    var style = extractBlocks(code, "style");
    code = style.rest;
    var script = extractBlocks(code, "script");
    user.css = style.blocks.join("\n");
    user.js = script.blocks.join("\n");
    user.html = script.rest;
    applyTheme();
    applyContent();
    if (user.js) {
      try {
        var scriptEl = document.createElement("script");
        scriptEl.textContent = user.js;
        document.head.appendChild(scriptEl);
      } catch (e) { reportError(e); }
    }
    emit("data", context);
    emit("theme", context.theme || {});
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init);
  else init();
})();
</script>
</head>
<body>
<div id="rd-root"></div>
</body>
</html>"""

    companion object {
        private const val RUNTIME_ASSET = "web/book-content/runtime.html"
        private const val BASE_URL = "file:///android_asset/"
    }
}
