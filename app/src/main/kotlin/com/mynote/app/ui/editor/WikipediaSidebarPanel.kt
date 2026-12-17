package com.mynote.app.ui.editor

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mynote.app.data.WikiLang
import com.mynote.app.data.WikipediaApiClient
import com.mynote.app.data.WikipediaArticleSummary
import kotlinx.coroutines.launch

/**
 * C-36: Non-Modal Dedicated Wikipedia 3rd Sidebar.
 * Features reader-optimized mobile WebView (`*.m.wikipedia.org` with chrome/edit clutter hidden),
 * multi-language switching, instant search from Lasso OCR or PDF text, and 1-tap cited excerpt/figure paste.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WikipediaSidebarPanel(
  pageNumber: Int = 1,
  initialQuery: String,
  onInsertCitedText: (title: String, excerpt: String, pageUrl: String) -> Unit,
  onInsertCitedImage: (bytes: ByteArray, caption: String) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  var lang by remember { mutableStateOf(WikiLang.JA) }
  var query by remember(initialQuery) { mutableStateOf(initialQuery) }
  var targetUrl by remember {
    mutableStateOf(
      if (initialQuery.isNotBlank()) WikipediaApiClient.buildMobileSearchUrl(WikiLang.JA, initialQuery)
      else "https://ja.m.wikipedia.org/",
    )
  }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
  var summary by remember { mutableStateOf<WikipediaArticleSummary?>(null) }
  var isBusy by remember { mutableStateOf(false) }
  var loadProgress by remember { mutableIntStateOf(100) }

  val context = androidx.compose.ui.platform.LocalContext.current
  var reading by remember { mutableStateOf(false) }
  var languages by remember { mutableStateOf(false) }
  var lookup by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
  var problem by remember { mutableStateOf<String?>(null) }
  val focus = androidx.compose.ui.platform.LocalFocusManager.current
  fun runLookup(term: String, chosenLang: WikiLang = lang) {
    val clean = term.trim()
    if (clean.isEmpty()) return
    focus.clearFocus()
    lookup?.cancel()
    problem = null
    suggestions = emptyList()
    summary = null
    targetUrl = WikipediaApiClient.buildMobileArticleUrl(chosenLang, clean)
    lookup = scope.launch {
      isBusy = true
      val hits = WikipediaApiClient.searchTitles(chosenLang, clean).getOrNull()
      if (!coroutineContext[kotlinx.coroutines.Job]!!.isActive) return@launch
      suggestions = hits.orEmpty()
      val result = WikipediaApiClient.fetchSummary(chosenLang, hits?.firstOrNull() ?: clean).getOrNull()
      if (!coroutineContext[kotlinx.coroutines.Job]!!.isActive) return@launch
      summary = result
      if (result != null) targetUrl = result.pageUrl
      else problem = if (hits != null && hits.isEmpty()) "記事が見つかりません。別の言葉で検索してください" else "概要を取得できませんでした。再検索"
      isBusy = false
    }
  }

  LaunchedEffect(initialQuery) {
    if (initialQuery.isNotBlank()) {
      runLookup(initialQuery, lang)
    }
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .fillMaxHeight(),
    shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 10.dp,
    shadowElevation = 12.dp,
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        androidx.compose.material3.TextButton(onClick = { reading = !reading }, modifier = Modifier.weight(1f)) {
          Text(if (reading) "検索と概要を表示" else "本文を広く表示")
        }
        if (isBusy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        DockTools(onClose)
      }
      Text("出典　${summary?.title ?: query}（Wikipedia） → ${pageNumber}ページ", maxLines = 2, style = MaterialTheme.typography.labelSmall)

      if (!reading) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          androidx.compose.foundation.layout.Box {
            androidx.compose.material3.TextButton(onClick = { languages = true }) {
              Text(lang.code.uppercase() + " ▾")
            }
            androidx.compose.material3.DropdownMenu(expanded = languages, onDismissRequest = { languages = false }) {
              WikiLang.entries.forEach { wl ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(wl.label) }, onClick = {
                  languages = false
                  lang = wl
                  if (query.isNotBlank()) runLookup(query, wl)
                  else {
                    lookup?.cancel()
                    isBusy = false
                    problem = null
                    suggestions = emptyList()
                    summary = null
                    targetUrl = "https://${wl.code}.m.wikipedia.org/"
                  }
                })
              }
            }
          }
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("記事を検索") },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { runLookup(query) }),
            modifier = Modifier.weight(1f),
          )
          FilledTonalButton(enabled = query.isNotBlank(), onClick = { runLookup(query, lang) }) {
            Icon(Icons.Default.Search, contentDescription = "検索", modifier = Modifier.size(18.dp))
          }
        }
        problem?.let { androidx.compose.material3.TextButton(onClick = { runLookup(query) }) { Text(it) } }
        if (suggestions.isNotEmpty()) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            suggestions.take(4).forEach { hit ->
              AssistChip(
                onClick = {
                  query = hit
                  runLookup(hit, lang)
                },
                label = { Text(hit, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) },
              )
            }
          }
        }

        summary?.let { s ->
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .padding(8.dp)
                .heightIn(max = 110.dp)
                .verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(s.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
              Text(s.extract.ifBlank { "概要はありません。記事本文をご覧ください。" }, style = MaterialTheme.typography.bodySmall)
            }
          }
        }

      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!reading) FilledTonalButton(
          enabled = summary != null && summary!!.extract.isNotBlank(),
          onClick = {
            summary?.let { s ->
              onInsertCitedText(s.title, s.extract, s.pageUrl)
            }
          },
        ) {
          Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("出典付きで貼付", style = MaterialTheme.typography.labelSmall)
        }
        OutlinedButton(
          onClick = {
            webViewRef?.evaluateJavascript("(window.getSelection ? window.getSelection().toString() : '')") { raw ->
              val selected = raw?.trim()?.trim('"')
                ?.replace("\\n", "\n")
                ?.replace("\\\"", "\"")
                .orEmpty()
              val title = webViewRef?.title ?: summary?.title ?: query.ifBlank { "Wikipedia" }
              val url = webViewRef?.url ?: summary?.pageUrl ?: targetUrl
              if (selected.isNotBlank() && selected != "null") {
                onInsertCitedText(title, selected, url)
              } else android.widget.Toast.makeText(context, "本文を長押しして抜粋する範囲を選んでください", android.widget.Toast.LENGTH_SHORT).show()
            }
          },
        ) {
          Text("選択文を引用", style = MaterialTheme.typography.labelSmall)
        }
        if (!reading && summary?.thumbnailUrl != null) {
          OutlinedButton(
            onClick = {
              val s = summary ?: return@OutlinedButton
              val thumbUrl = s.thumbnailUrl ?: return@OutlinedButton
              scope.launch {
                isBusy = true
                WikipediaApiClient.downloadImageBytes(thumbUrl).onSuccess { bytes ->
                  onInsertCitedImage(bytes, "Wikipedia: ${s.title} (${s.pageUrl})")
                }.onFailure {
                  android.widget.Toast.makeText(context, "画像を取得できませんでした。接続を確認してください", android.widget.Toast.LENGTH_SHORT).show()
                }
                isBusy = false
              }
            },
          ) {
            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("図版を貼付", style = MaterialTheme.typography.labelSmall)
          }
        }
      }

      HorizontalDivider()

      if (loadProgress in 1..99) {
        LinearProgressIndicator(
          progress = { loadProgress / 100f },
          modifier = Modifier.fillMaxWidth().height(2.dp),
        )
      }

      AndroidView(
        factory = { ctx ->
          WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            webChromeClient = object : WebChromeClient() {
              override fun onProgressChanged(view: WebView?, newProgress: Int) {
                loadProgress = newProgress
              }
            }
            webViewClient = object : WebViewClient() {
              override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
              override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                // Clean reading mode CSS injection hiding Wiki chrome banners & edit buttons
                view?.evaluateJavascript(
                  """
                  (function(){
                    var css = '.header-container,.mw-editsection,.page-actions-menu,#footer,.banner-container,.minerva-header{display:none!important;} body{padding:6px!important;}';
                    var st = document.createElement('style'); st.innerHTML = css; document.head.appendChild(st);
                  })();
                  """.trimIndent(),
                  null,
                )
              }
            }
            tag = targetUrl
            loadUrl(targetUrl)
            webViewRef = this
          }
        },
        update = { wv ->
          webViewRef = wv
          if (wv.tag != targetUrl) {
            wv.tag = targetUrl
            wv.loadUrl(targetUrl)
          }
        },
        onRelease = { wv ->
          wv.stopLoading()
          wv.loadUrl("about:blank")
          wv.clearHistory()
          wv.removeAllViews()
          wv.destroy()
          if (webViewRef === wv) webViewRef = null
        },
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
      )
    }
  }
}
