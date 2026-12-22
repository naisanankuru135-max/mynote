package com.mynote.app.ui.home

import com.mynote.app.data.canPreview

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mynote.app.data.*
import kotlinx.coroutines.delay

internal enum class ShelfTab { HOME, LIBRARY, STUDY }

// Device-local, bounded history. Renaming, starring and sync must not change reading order.
internal fun history(context: Context) = context.getSharedPreferences("recent_reading", 0)

internal fun recordRead(context: Context, id: String) {
  val prefs = history(context)
  val now = System.currentTimeMillis()
  val edit = prefs.edit()
  prefs.all.entries.filter { it.key != id }.sortedByDescending { it.value as? Long ?: 0L }
    .drop(49).forEach { edit.remove(it.key) }
  edit.putLong(id, now).apply()
}

internal fun homeOrder(notes: List<NotebookMeta>, folders: List<NotebookFolder>, reads: Map<String, *>): List<NotebookMeta> {
  val parents = folders.associateBy { it.id }
  return notes.filter { it.canShowCover(parents) }.sortedWith(compareByDescending<NotebookMeta> { reads[it.id] as? Long ?: 0L }.thenByDescending { it.updatedAtMs })
}

internal fun NotebookMeta.canShowCover(parents: Map<String, NotebookFolder>) = canPreview(parents)

internal fun since(ms: Long): String = when (val minutes = ms.coerceAtLeast(0L) / 60000L) {
  0L -> "たった今"
  in 1..59 -> "${minutes}分前"
  in 60..1439 -> "${minutes / 60}時間前"
  else -> "${minutes / 1440}日前"
}

@Composable
internal fun ShelfNavigation(tab: ShelfTab, due: Int, select: (ShelfTab) -> Unit) {
  NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
    ShelfTab.entries.forEach { item ->
      val (text, icon) = when (item) {
        ShelfTab.HOME -> "ホーム" to Icons.Default.Home
        ShelfTab.LIBRARY -> "ライブラリ" to Icons.AutoMirrored.Filled.LibraryBooks
        ShelfTab.STUDY -> "学習" to Icons.Default.School
      }
      NavigationBarItem(selected = item == tab, onClick = { select(item) }, icon = {
        if (item == ShelfTab.STUDY && due > 0) BadgedBox(badge = {
          Badge(Modifier.semantics { contentDescription = "復習が${due}件" }) { Text(if (due > 99) "99+" else due.toString()) }
        }) { Icon(icon, null) } else Icon(icon, null)
      }, label = { Text(text, maxLines = 1) })
    }
  }
}

@Composable
internal fun NotebookHome(
  notes: List<NotebookMeta>, folders: List<NotebookFolder>, sections: List<String>,
  open: (NotebookMeta) -> Unit, pin: (NotebookMeta) -> Unit,
  library: () -> Unit, favorites: () -> Unit, file: (NotebookMeta) -> java.io.File?,
  preview: suspend (NotebookMeta) -> android.graphics.Bitmap?, notices: (@Composable () -> Unit)?,
) {
  val context = LocalContext.current
  val cover: suspend (NotebookMeta) -> androidx.compose.ui.graphics.ImageBitmap? = { note ->
    when (note.coverStyle) {
      CoverStyle.FIRST_PAGE_THUMBNAIL -> preview(note)?.asImageBitmap()
      CoverStyle.PHOTO -> file(note)?.let { com.mynote.app.ui.editor.UiBitmapCache.loadFileBitmap(it, 300) }
      else -> null
    }
  }
  val reads = remember(context, notes) { history(context).all }
  val ordered = remember(notes, folders, reads) { homeOrder(notes, folders, reads) }
  val latest = ordered.firstOrNull()
  val stars = remember(notes, ordered) { val visible = ordered.mapTo(mutableSetOf()) { it.id }; notes.filter { it.isPinned && it.id in visible } }
  val single = ordered.size == 1 && "続きから" in sections
  val recent = remember(ordered, sections) {
    ordered.asSequence().drop(if ("続きから" in sections) 1 else 0).take(12).toList()
  }
  LazyColumn(Modifier.fillMaxSize().testTag("drive_shelf_grid"),
    contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    if (latest == null || sections.none { it != "お知らせ" }) item {
      if (notes.isEmpty()) com.mynote.app.ui.editor.PaperSample(com.mynote.app.data.PaperTemplate.GRID,
        com.mynote.app.data.PaperTexture.PLAIN,0xffffffffL)
      Text(when {
        notes.isEmpty() -> "右下の＋ → 方眼にすぐ書く\n資料を使う場合は ＋ → PDFを取り込む"
        latest == null -> "ロックしたノートはライブラリから開けます。"
        else -> "ホームの項目は右上の設定から再表示できます。"
      }, Modifier.padding(vertical = 16.dp))
    }
    if(ordered.isNotEmpty())item("smart-folders"){com.mynote.app.ui.editor.SavedWorkSets(ordered,open);SmartShelves(ordered,open)}
    for (section in sections) when (section) {
      "続きから" -> if (latest != null) item("resume") {
        Column {
          Heading("続きから", Modifier.padding(vertical = 10.dp))
          val now by produceState(System.currentTimeMillis(), latest.id) {
            while (true) { delay(60000); value = System.currentTimeMillis() }
          }
          val read = reads[latest.id] as? Long
          val pages = latest.pageIds.size
          val index = latest.lastViewedPageIndex.coerceIn(0, (pages-1).coerceAtLeast(0))
          Surface(onClick = { open(latest) }, modifier = Modifier.fillMaxWidth().testTag("continue_note"),
            color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(20.dp)) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720
              Cover(latest, if (wide) Modifier.size(90.dp, 116.dp) else Modifier.size(62.dp, 82.dp), cover)
              Column(Modifier.weight(1f, fill = false).widthIn(max = 520.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(latest.title, Modifier.weight(1f).padding(end = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                  Text(if (latest.mode == NotebookMode.PAGED && pages > 0) "${index+1} / $pages" else latest.mode.displayName,
                    style = MaterialTheme.typography.labelMedium)
                }
                folders.firstOrNull { it.id == latest.folderId }?.let {
                  Text(it.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
                if (latest.mode == NotebookMode.PAGED && pages > 1) LinearProgressIndicator(
                  progress = { (index+1f)/pages }, modifier = Modifier.fillMaxWidth().height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(since(now - (read ?: latest.updatedAtMs)) + if (read == null && now - latest.updatedAtMs >= 60000L) "に更新" else "",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                  Text("開く →", style = MaterialTheme.typography.labelLarge)
                }
              }
              FavoriteKey(latest, pin)
            }
          }
        }
      }
      "ピン留め" -> if (latest != null) item("favorites") {
        ShelfRow("お気に入り", cover, if (single) emptyList() else stars, open, pin, favorites, true, if (single) (if (latest.isPinned) "「続きから」のノートを登録中です。" else "「続きから」の ☆ で登録できます。") else if ("最近使ったノート" in sections) "最近使ったノートの ☆ を押すと、ここに並びます。" else "ライブラリで ☆ を押すと、ここに並びます。")
      }
      "最近使ったノート" -> if (recent.isNotEmpty()) item("recent") {
        ShelfRow(section, cover, recent, open, pin, library, false, "")
      }
      "お知らせ" -> if (notices != null) item("notices") { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { notices() } }
    }
  }
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) {
  Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun ShelfRow(title: String, cover: suspend (NotebookMeta) -> androidx.compose.ui.graphics.ImageBitmap?, books: List<NotebookMeta>, open: (NotebookMeta) -> Unit,
  pin: (NotebookMeta) -> Unit, all: () -> Unit, compact: Boolean, hint: String) {
  Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Heading(title, Modifier.weight(1f).padding(vertical = 8.dp))
      if (books.isNotEmpty()) TextButton(all, Modifier.semantics { contentDescription = "${title}をすべて見る" }) { Text("すべて見る") }
    }
    val reads = history(LocalContext.current)
    if (books.isEmpty()) {
      Text(hint, Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    } else BoxWithConstraints(Modifier.fillMaxWidth()) {
      val columns = (maxWidth.value / 116).toInt().coerceIn(3, 7)
      val width = ((maxWidth - 10.dp * (columns-1)) / columns).coerceIn(154.dp, 198.dp)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(books, key = { it.id }) { note ->
          run {
            Surface(onClick = { open(note) }, shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.width(width)) {
              Column {
                Cover(note, Modifier.fillMaxWidth().height(if (compact) 72.dp else 96.dp), cover)
                Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                  Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                    Text(note.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text((if (reads.contains(note.id)) "" else "未閲覧 · ") + java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.getDefault()).format(java.util.Date(note.updatedAtMs)),
                      style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  FavoriteKey(note, pin)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FavoriteKey(note: NotebookMeta, pin: (NotebookMeta) -> Unit) {
  IconToggleButton(note.isPinned, { pin(note) }, Modifier.size(48.dp)) {
    Icon(if (note.isPinned) Icons.Default.Star else Icons.Default.StarBorder,
      note.title + if (note.isPinned) "をお気に入りから外す" else "をお気に入りに追加",
      Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
  }
}

@Composable
internal fun PageCover(sample: androidx.compose.ui.graphics.ImageBitmap?, modifier: Modifier, locked: Boolean = false, pending: Boolean = false) {
  val colors = MaterialTheme.colorScheme
  Box(modifier.background(colors.surfaceContainerHigh), contentAlignment = Alignment.Center) {
    if (locked) Icon(Icons.Default.Lock, "保護中", Modifier.size(22.dp), tint = colors.onSurfaceVariant)
    else if (sample != null) {
      Image(sample, null, Modifier.aspectRatio(sample.width.toFloat() / sample.height)
        .border(1.dp, colors.outlineVariant), contentScale = ContentScale.Fit)
    } else {
      if (pending) Icon(Icons.Default.Description, "読み込み中", Modifier.size(22.dp), tint = colors.onSurfaceVariant)
      else Text("プレビューなし", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 2)
    }
  }
}

@Composable
private fun Cover(note: NotebookMeta, modifier: Modifier, preview: suspend (NotebookMeta) -> androidx.compose.ui.graphics.ImageBitmap?) {
  if (note.coverStyle == CoverStyle.FIRST_PAGE_THUMBNAIL) {
    key(note.id, note.updatedAtMs, note.isLocked) {
      var pending by remember { mutableStateOf(true) }
      var attempt by remember{mutableIntStateOf(0)}
      val sample by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null,attempt) {
        pending=true
        if (!note.isLocked) value = runCatching{preview(note)}.getOrNull()
        pending = false
      }
      if(sample==null&&!note.isLocked&&!pending) Box(modifier,contentAlignment=Alignment.Center){
        androidx.compose.material3.TextButton({attempt++}){Text("表紙を再読込")}
      } else PageCover(sample, modifier, note.isLocked, pending)
    }
    return
  }
  val paper = if (note.coverStyle == CoverStyle.CRAFT) Color(0xffc7a57e) else Color(note.coverColorHex)
  Box(modifier.clip(RoundedCornerShape(4.dp, 10.dp, 10.dp, 4.dp)).background(paper)) {
    Canvas(Modifier.matchParentSize()) {
      val step = if (note.coverStyle == CoverStyle.CRAFT) 4.dp.toPx() else 12.dp.toPx()
      if (note.coverStyle in listOf(CoverStyle.CRAFT, CoverStyle.MINIMAL_GRID)) {
        var y = step
        while (y < size.height) {
          drawLine(Color.White.copy(alpha = .22f), androidx.compose.ui.geometry.Offset(0f,y), androidx.compose.ui.geometry.Offset(size.width,y))
          y += step
        }
        if (note.coverStyle == CoverStyle.MINIMAL_GRID) {
          var x = step
          while (x < size.width) {
            drawLine(Color.White.copy(alpha = .22f), androidx.compose.ui.geometry.Offset(x,0f), androidx.compose.ui.geometry.Offset(x,size.height))
            x += step
          }
        }
      }
      drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .16f), Color.Transparent, Color.White.copy(alpha = .06f))))
    }
    if (note.coverStyle == CoverStyle.SPINE_BAND) Box(Modifier.width(7.dp).fillMaxHeight().background(Color.Black.copy(alpha = .18f)))
    Box(Modifier.align(Alignment.Center).fillMaxWidth(.52f).height(20.dp).background(Color.White.copy(alpha = .92f), RoundedCornerShape(3.dp)),
      contentAlignment = Alignment.Center) {
      Text(if (note.hasPdf) "PDF" else when (note.mode) {
        NotebookMode.INFINITE -> "∞"
        NotebookMode.DOCUMENT -> "Aa"
        else -> note.pageIds.size.takeIf { it > 0 }?.let { "${it}p" } ?: "—"
      }, color = Color(0xff273240), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
    if (!note.isLocked && note.coverStyle == CoverStyle.PHOTO) {
      key(note.id, note.updatedAtMs, note.coverStyle) {
        var pending by remember { mutableStateOf(true) }
      val sample by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null) {
          delay(200)
          value = preview(note)
        }
        sample?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
      }
    }
  }
}
