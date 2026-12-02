package com.mynote.app.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mynote.app.data.AppSettings
import com.mynote.app.data.FreeMediaProvider
import com.mynote.app.data.FreeMediaResult
import com.mynote.app.data.FreeMediaSearchClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ticket G-27: Bottom sheet to search free photos and GIFs (Wikimedia Commons / GIPHY /
 * Unsplash / Pixabay / Pexels) and insert directly onto the canvas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FreeMediaSearchSheet(
  settings: AppSettings,
  onInsertMediaBytes: (ByteArray, caption: String) -> Unit,
  onSaveProviderKey: (FreeMediaProvider, String) -> Unit,
  onDismiss: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  var provider by remember { mutableStateOf(FreeMediaProvider.WIKIMEDIA) }
  var query by remember { mutableStateOf("") }
  var isSearching by remember { mutableStateOf(false) }
  var isDownloading by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var results by remember { mutableStateOf<List<FreeMediaResult>>(emptyList()) }
  var showKeyInput by remember { mutableStateOf(false) }
  var keyInput by remember(provider) {
    mutableStateOf(
      when (provider) {
        FreeMediaProvider.GIPHY -> settings.mediaSearchGiphyKey
        FreeMediaProvider.UNSPLASH -> settings.mediaSearchUnsplashKey
        FreeMediaProvider.PIXABAY -> settings.mediaSearchPixabayKey
        FreeMediaProvider.PEXELS -> settings.mediaSearchPexelsKey
        FreeMediaProvider.WIKIMEDIA -> ""
      },
    )
  }

  fun currentKey(): String = when (provider) {
    FreeMediaProvider.GIPHY -> keyInput.ifBlank { settings.mediaSearchGiphyKey }
    FreeMediaProvider.UNSPLASH -> keyInput.ifBlank { settings.mediaSearchUnsplashKey }
    FreeMediaProvider.PIXABAY -> keyInput.ifBlank { settings.mediaSearchPixabayKey }
    FreeMediaProvider.PEXELS -> keyInput.ifBlank { settings.mediaSearchPexelsKey }
    FreeMediaProvider.WIKIMEDIA -> ""
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 380.dp, max = 640.dp)
        .padding(horizontal = 18.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("フリー素材・GIF 検索", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (provider.requiresApiKey) {
          TextButton(onClick = { showKeyInput = !showKeyInput }) {
            Text(if (showKeyInput) "キー欄を隠す" else "APIキー設定")
          }
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
      ) {
        FreeMediaProvider.entries.forEach { p ->
          FilterChip(
            selected = provider == p,
            onClick = {
              provider = p
              errorText = null
            },
            label = { Text(p.displayName) },
          )
        }
      }

      if (showKeyInput && provider.requiresApiKey) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            label = { Text("${provider.displayName} API キー") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = {
              onSaveProviderKey(provider, keyInput.trim())
              showKeyInput = false
            },
          ) { Text("保存") }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          label = { Text("検索キーワード (例: biology, geometry, celebrate)") },
          singleLine = true,
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = {
            scope.launch {
              isSearching = true
              errorText = null
              FreeMediaSearchClient.search(provider, query, currentKey())
                .onSuccess { results = it }
                .onFailure { errorText = it.message }
              isSearching = false
            }
          },
          enabled = !isSearching && query.isNotBlank(),
        ) {
          Text("検索")
        }
      }

      errorText?.let {
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
      }

      if (isSearching || isDownloading) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Text(if (isDownloading) "画像をダウンロードして挿入中…" else "素材を検索中…", style = MaterialTheme.typography.bodySmall)
        }
      }

      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
      ) {
        items(results, key = { "${it.provider}_${it.id}" }) { item ->
          FreeMediaResultCard(
            item = item,
            onClick = {
              scope.launch {
                isDownloading = true
                FreeMediaSearchClient.downloadBytes(item.downloadUrl)
                  .onSuccess { bytes ->
                    onInsertMediaBytes(bytes, item.title)
                    onDismiss()
                  }
                  .onFailure { errorText = it.message }
                isDownloading = false
              }
            },
          )
        }
      }
      Spacer(Modifier.height(8.dp))
    }
  }
}

@Composable
private fun FreeMediaResultCard(
  item: FreeMediaResult,
  onClick: () -> Unit,
) {
  val thumb by produceState<Bitmap?>(initialValue = null, item.previewUrl) {
    value = withContext(Dispatchers.IO) {
      FreeMediaSearchClient.downloadBytes(item.previewUrl).getOrNull()?.let { bytes ->
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
      }
    }
  }
  Surface(
    tonalElevation = 2.dp,
    shape = RoundedCornerShape(10.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick),
  ) {
    Column(modifier = Modifier.padding(6.dp)) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .height(92.dp)
          .clip(RoundedCornerShape(8.dp)),
      ) {
        if (thumb != null) {
          Image(
            bitmap = thumb!!.asImageBitmap(),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
          )
        } else {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
      }
      Spacer(Modifier.height(4.dp))
      Text(item.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (item.attribution.isNotBlank()) {
        Text(
          item.attribution,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
