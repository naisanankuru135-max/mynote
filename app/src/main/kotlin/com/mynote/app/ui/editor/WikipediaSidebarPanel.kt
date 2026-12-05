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

  fun runLookup(term: String, chosenLang: WikiLang = lang) {
    val clean = term.trim()
    if (clean.isEmpty()) return
    targetUrl = WikipediaApiClient.buildMobileArticleUrl(chosenLang, clean)
    scope.launch {
      isBusy = true
      WikipediaApiClient.searchTitles(chosenLang, clean).onSuccess { hits ->
        suggestions = hits
        val bestTitle = hits.firstOrNull() ?: clean
        WikipediaApiClient.fetchSummary(chosenLang, bestTitle).onSuccess { sum ->
          summary = sum
          targetUrl = sum.pageUrl
        }
      }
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
      .width(345.dp)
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
        Icon(Icons.Default.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text(
          "Wikipedia 事典",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        if (isBusy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
          Icon(Icons.Default.Close, contentDescription = "閉じる", modifier = Modifier.size(18.dp))
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        WikiLang.entries.take(4).forEach { wl ->
          FilterChip(
            selected = lang == wl,
            onClick = {
              lang = wl
              if (query.isNotBlank()) runLookup(query, wl)
              else targetUrl = "https://${wl.code}.m.wikipedia.org/"
            },
            label = { Text(wl.code.uppercase(), style = MaterialTheme.typography.labelSmall) },
          )
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("記事を検索") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        FilledTonalButton(onClick = { runLookup(query, lang) }) {
          Icon(Icons.Default.Search, contentDescription = "検索", modifier = Modifier.size(18.dp))
        }
      }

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
            Text(s.extract.ifBlank { "(記事の概要を取得中)" }, style = MaterialTheme.typography.bodySmall)
          }
        }
      }

      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalButton(
          enabled = summary != null && summary!!.extract.isNotBlank(),
          onClick = {
            summary?.let { s ->
              onInsertCitedText(s.title, s.extract, s.pageUrl)
            }
          },
        ) {
          Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("要点を貼付", style = MaterialTheme.typography.labelSmall)
        }
        OutlinedButton(
          onClick = {
            webViewRef?.evaluateJavascript("(window.getSelection ? window.getSelection().toString() : '')") { raw ->
              val selected = raw?.trim()?.trim('"')
                ?.replace("\\n", "\n")
                ?.replace("\\\"", "\"")
                .orEmpty()
              val textToInsert = selected.ifBlank { summary?.extract.orEmpty() }
              val title = summary?.title ?: query.ifBlank { "Wikipedia" }
              val url = webViewRef?.url ?: summary?.pageUrl ?: targetUrl
              if (textToInsert.isNotBlank()) {
                onInsertCitedText(title, textToInsert, url)
              }
            }
          },
        ) {
          Text("選択文を抜粋", style = MaterialTheme.typography.labelSmall)
        }
        if (summary?.thumbnailUrl != null) {
          OutlinedButton(
            onClick = {
              val s = summary ?: return@OutlinedButton
              val thumbUrl = s.thumbnailUrl ?: return@OutlinedButton
              scope.launch {
                isBusy = true
                WikipediaApiClient.downloadImageBytes(thumbUrl).onSuccess { bytes ->
                  onInsertCitedImage(bytes, "Wikipedia: ${s.title} (${s.pageUrl})")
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
