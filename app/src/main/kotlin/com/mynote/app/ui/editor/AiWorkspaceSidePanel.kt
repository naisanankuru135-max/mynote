package com.mynote.app.ui.editor

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mynote.app.data.AiWorkspaceTab
import com.mynote.app.data.HermesMode

/**
 * C-35 + G-32: Non-modal resizable 4-tab docking AI Side Panel.
 * Tabs:
 * 1) API_CHAT: MyNote Gemini API chat + canvas agent actions + lasso image/OCR + voice input
 * 2) BROWSER_GEMINI: Persistent WebView (https://gemini.google.com/)
 * 3) HERMES: Persistent WebView defaulting to Discord Web (https://discord.com/app) + sidebar CSS toggle,
 *    or Telegram Web (https://web.telegram.org/) / custom Hermes URL
 * 4) MUSE: Persistent WebView (https://muse.ai/)
 * Bottom bar provides external AI switchers (ChatGPT / Claude / Perplexity / NotebookLM).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AiWorkspaceSidePanel(
  editingPage:Int,
  activeTab: AiWorkspaceTab,
  hermesMode: HermesMode,
  hermesCustomUrl: String,
  hermesHideSidebar: Boolean,
  agentLog: List<String>,
  aiBusy: Boolean,
  aiResponseText: String?,
  isSpeechListening: Boolean,
  liveSpeechTranscript: String,
  onSelectTab: (AiWorkspaceTab) -> Unit,
  onSetHermesMode: (HermesMode) -> Unit,
  onToggleHermesHideSidebar: () -> Unit,
  onSendApiPrompt: (String) -> Unit,
  onSendLassoToAi: (String) -> Unit,
  onCopyLassoForBrowserAi: () -> Unit,
  onInsertTextToCanvas: (String, Boolean) -> Unit,
  onToggleSpeechInput: () -> Unit,
  onOpenExternalAiProvider: (String) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {

  var reference by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
  var apiPrompt by androidx.compose.runtime.saveable.rememberSaveable {
    mutableStateOf(if (isSpeechListening && liveSpeechTranscript.isNotBlank()) liveSpeechTranscript else "")
  }
  androidx.compose.runtime.LaunchedEffect(liveSpeechTranscript) {
    if (isSpeechListening && liveSpeechTranscript.isNotBlank()) apiPrompt = liveSpeechTranscript
  }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  val tabWebViews = remember { mutableMapOf<AiWorkspaceTab, WebView>() }

  DisposableEffect(Unit) {
    onDispose {
      tabWebViews.values.forEach { wv ->
        wv.stopLoading()
        wv.loadUrl("about:blank")
        wv.clearHistory()
        wv.removeAllViews()
        wv.destroy()
      }
      tabWebViews.clear()
      webViewRef = null
    }
  }

  Surface(
    shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
    tonalElevation = 8.dp,
    shadowElevation = 10.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxSize(),
  ) {
    Row(modifier = Modifier.fillMaxSize()) {
      Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
        Text("編集中 P.$editingPage　直近の依頼元 ${reference?.let { "P.$it" } ?: "なし"}",style=MaterialTheme.typography.labelSmall)
        // Header + 4-tab bar
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("AI ワークスペース", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
          IconButton(onClick = onCopyLassoForBrowserAi) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "なげなわ画像をコピー", modifier = Modifier.size(16.dp))
          }
          DockTools(onClose)
        }

        PrimaryScrollableTabRow(
          selectedTabIndex = AiWorkspaceTab.entries.indexOf(activeTab).coerceAtLeast(0),
          edgePadding = 6.dp,
        ) {
          AiWorkspaceTab.entries.forEach { tab ->
            Tab(
              selected = activeTab == tab,
              onClick = { onSelectTab(tab) },
              text = { Text(tab.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) },
            )
          }
        }

        // Body per active tab
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          when (activeTab) {
            AiWorkspaceTab.API_CHAT -> {
              Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                  .fillMaxSize()
                  .padding(10.dp),
              ) {
                Row(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                  FilterChip(
                    selected = false,
                    onClick = { reference=editingPage; onSendLassoToAi("この選択範囲のノート内容を分かりやすく解説してください。") },
                    leadingIcon = { Icon(Icons.Filled.CropFree, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    label = { Text("なげなわ解説", style = MaterialTheme.typography.labelSmall) },
                  )
                  FilterChip(
                    selected = false,
                    onClick = { reference=editingPage; onSendApiPrompt("現在開いているページの内容を3行で要約してください") },
                    label = { Text("ページ要約", style = MaterialTheme.typography.labelSmall) },
                  )
                  FilterChip(
                    selected = false,
                    onClick = { reference=editingPage; onSendApiPrompt("次のページを追加して暗記モードに備えて") },
                    label = { Text("キャンバス操作", style = MaterialTheme.typography.labelSmall) },
                  )
                }

                Column(
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                ) {
                  if (aiBusy) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                      Text("AI 応答を生成中...", style = MaterialTheme.typography.bodySmall)
                    }
                  }
                  aiResponseText?.takeIf { it.isNotBlank() }?.let { ans ->
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(modifier = Modifier.padding(10.dp)) {
                        Text(ans, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                          TextButton(onClick = { onInsertTextToCanvas(ans, false) }) {
                            Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("テキスト枠へ", style = MaterialTheme.typography.labelSmall)
                          }
                          TextButton(onClick = { onInsertTextToCanvas(ans, true) }) {
                            Icon(Icons.AutoMirrored.Filled.StickyNote2, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("付箋へ貼付", style = MaterialTheme.typography.labelSmall)
                          }
                        }
                      }
                    }
                  }
                  agentLog.forEach { logLine ->
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = if (logLine.startsWith("あなた:")) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Text(logLine, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                    }
                  }
                }

                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  IconButton(onClick = onToggleSpeechInput, modifier = Modifier.size(34.dp)) {
                    Icon(
                      Icons.Filled.Mic,
                      contentDescription = "音声入力",
                      tint = if (isSpeechListening) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  OutlinedTextField(
                    value = apiPrompt,
                    onValueChange = { apiPrompt = it },
                    placeholder = { Text("質問または操作指示を入力…", style = MaterialTheme.typography.bodySmall) },
                    maxLines = 3,
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(
                    onClick = {
                      val clean = apiPrompt.trim()
                      if (clean.isNotEmpty()) {
                        reference=editingPage
                        onSendApiPrompt(clean)
                        apiPrompt = ""
                      }
                    },
                    enabled = !aiBusy && apiPrompt.isNotBlank(),
                  ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "送信")
                  }
                }
              }
            }

            AiWorkspaceTab.BROWSER_GEMINI, AiWorkspaceTab.HERMES, AiWorkspaceTab.MUSE -> {
              val targetUrl = when (activeTab) {
                AiWorkspaceTab.BROWSER_GEMINI -> "https://gemini.google.com/"
                AiWorkspaceTab.MUSE -> "https://muse.ai/"
                AiWorkspaceTab.HERMES -> when (hermesMode) {
                  HermesMode.DISCORD_WEB -> "https://discord.com/app"
                  HermesMode.TELEGRAM_WEB -> "https://web.telegram.org/"
                  HermesMode.CUSTOM_URL -> hermesCustomUrl.ifBlank { "https://discord.com/app" }
                }
                else -> "https://gemini.google.com/"
              }

              Column(modifier = Modifier.fillMaxSize()) {
                if (activeTab == AiWorkspaceTab.HERMES) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .horizontalScroll(rememberScrollState())
                      .padding(horizontal = 8.dp, vertical = 4.dp),
                  ) {
                    HermesMode.entries.forEach { m ->
                      FilterChip(
                        selected = hermesMode == m,
                        onClick = { onSetHermesMode(m) },
                        label = { Text(m.displayName, style = MaterialTheme.typography.labelSmall) },
                      )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text("左欄隠す", style = MaterialTheme.typography.labelSmall)
                      Spacer(Modifier.width(4.dp))
                      Switch(checked = hermesHideSidebar, onCheckedChange = { onToggleHermesHideSidebar() })
                    }
                    IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(28.dp)) {
                      Icon(Icons.Filled.Refresh, contentDescription = "再読込", modifier = Modifier.size(16.dp))
                    }
                  }
                } else {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                  ) {
                    TextButton(onClick={
                      webViewRef?.let { view ->
                        view.clearHistory()
                        android.net.Uri.parse(targetUrl).host?.let { android.webkit.WebStorage.getInstance().deleteOrigin("https://"+it) }
                        view.reload()
                      }
                    }){ Text("履歴消去") }
                    Text(targetUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onCopyLassoForBrowserAi, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                      Text("選択範囲コピー", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(28.dp)) {
                      Icon(Icons.Filled.Refresh, contentDescription = "再読込", modifier = Modifier.size(16.dp))
                    }
                  }
                }

                val browserContext=androidx.compose.ui.platform.LocalContext.current
                if(panelAddress(targetUrl)=="about:blank") {
                  Text("HTTPSのURLを指定してください", color=MaterialTheme.colorScheme.error)
                } else {
                  TextButton(onClick={
                    runCatching {
                      browserContext.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(targetUrl)))
                    }.onFailure {
                      android.widget.Toast.makeText(browserContext,"ブラウザを開けませんでした",android.widget.Toast.LENGTH_SHORT).show()
                    }
                  }) { Text("ログインが必要な場合はブラウザで続ける") }
                }

                val hideCssJs = remember(hermesHideSidebar, activeTab) {
                  if (activeTab == AiWorkspaceTab.HERMES && hermesHideSidebar) {
                    """
                    (function(){
                      var id='mynote-hermes-css';
                      var st=document.getElementById(id);
                      if(!st){ st=document.createElement('style'); st.id=id; document.head.appendChild(st); }
                      st.textContent='nav[aria-label], div[class*="guilds_"], div[class*="sidebar_"], aside[class*="membersWrap"] { display: none !important; }';
                    })();
                    """.trimIndent()
                  } else {
                    "var st=document.getElementById('mynote-hermes-css'); if(st) st.remove();"
                  }
                }

                val latestActiveTab by rememberUpdatedState(activeTab)
                val latestHideCssJs by rememberUpdatedState(hideCssJs)
                var loadProgress by remember(activeTab) { mutableIntStateOf(100) }

                if (loadProgress in 1..99) {
                  LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                  )
                }

                key(activeTab) {
                  AndroidView(
                    factory = { ctx ->
                      val existing = tabWebViews[activeTab]
                      if (existing != null) {
                        (existing.parent as? ViewGroup)?.removeView(existing)
                        existing.apply {
                          webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                              loadProgress = newProgress
                            }
                          }
                          webViewRef = this
                        }
                      } else {
                        WebView(ctx).apply {
                          CookieManager.getInstance().setAcceptCookie(true)
                          CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                          settings.javaScriptEnabled = true
                          settings.domStorageEnabled = true
                          settings.allowFileAccess = false
                          settings.allowContentAccess = false
                          settings.useWideViewPort = true
                          settings.loadWithOverviewMode = true
                          settings.builtInZoomControls = true
                          settings.displayZoomControls = false
                          settings.cacheMode = WebSettings.LOAD_DEFAULT
                          settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
                          webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                              loadProgress = newProgress
                            }
                          }
                          webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                              val uri=request?.url ?: return true
                              if(uri.scheme!="https" || uri.host.isNullOrBlank()) return true
                              val external=uri.host.equals("accounts.google.com",true) ||
                                uri.path.orEmpty().contains("/oauth",true) ||
                                uri.host!=android.net.Uri.parse(view?.tag as? String ?: "").host
                              if(external && request.isForMainFrame) {
                                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,uri)) }
                                return true
                              }
                              return false
                            }
                            override fun onPageFinished(view: WebView?, url: String?) {
                              super.onPageFinished(view, url)
                              if (latestActiveTab == AiWorkspaceTab.HERMES && url!=null && samePanelSite(view,url)) {
                                view?.evaluateJavascript(latestHideCssJs, null)
                              }
                            }
                          }
                          tag = targetUrl
                          loadUrl(panelAddress(targetUrl))
                          tabWebViews[activeTab] = this
                          webViewRef = this
                        }
                      }
                    },
                    update = { view ->
                      webViewRef = view
                      if (view.tag != targetUrl) {
                        view.tag = targetUrl
                        view.loadUrl(panelAddress(targetUrl))
                      }
                      if (activeTab == AiWorkspaceTab.HERMES && samePanelSite(view,view.url.orEmpty())) {
                        view.evaluateJavascript(hideCssJs, null)
                      }
                    },
                    onRelease = { view ->
                      (view.parent as? ViewGroup)?.removeView(view)
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                  )
                }
              }
            }
          }
        }

        // G-32: External AI provider quick bar
        HorizontalDivider()
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
          Text("外部AI:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
          listOf("ChatGPT", "Claude", "Perplexity", "NotebookLM").forEach { provider ->
            OutlinedButton(
              onClick = { onOpenExternalAiProvider(provider) },
              contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.height(28.dp),
            ) {
              Text(provider, style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
    }
  }
}

private fun panelAddress(value:String):String {
  val uri=android.net.Uri.parse(value)
  return if(uri.scheme=="https" && !uri.host.isNullOrBlank() && uri.userInfo==null &&
      !uri.host.equals("accounts.google.com",true)) value else "about:blank"
}
private fun samePanelSite(view:WebView?,value:String):Boolean {
  val base=view?.tag as? String ?: return false
  val host=android.net.Uri.parse(base).host ?: return false
  return panelAddress(value)!="about:blank" && android.net.Uri.parse(value).host==host &&
    android.net.Uri.parse(view.url.orEmpty()).host==host
}
