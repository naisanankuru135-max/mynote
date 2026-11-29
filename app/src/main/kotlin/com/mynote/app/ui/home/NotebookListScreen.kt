package com.mynote.app.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mynote.app.data.AppSettings
import com.mynote.app.data.COVER_COLOR_PRESETS
import com.mynote.app.data.FileNotebookRepository
import com.mynote.app.data.NotebookMeta
import com.mynote.app.data.NotebookMode
import com.mynote.app.data.NotebookRepository
import com.mynote.app.data.PaperTemplate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookListScreen(
  repository: NotebookRepository,
  onOpenNotebook: (String) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: NotebookListViewModel = viewModel(
    factory = NotebookListViewModel.Factory(repository),
  ),
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  var showCreateDialog by remember { mutableStateOf(false) }
  var showSettingsDialog by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<NotebookMeta?>(null) }
  var pinUnlockTarget by remember { mutableStateOf<NotebookMeta?>(null) }

  val pdfPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.importPdf(context, uri, onOpenNotebook)
    }
  }

  val backupImportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.importBackupZip(context, uri)
    }
  }

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearStatusMessage()
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("MyNote", fontWeight = FontWeight.Bold)
            Text(
              text = "ローカルファースト・自分専用デジタルノート",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) }) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = "PDFを読み込む")
          }
          IconButton(onClick = { backupImportLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }) {
            Icon(Icons.Default.FolderZip, contentDescription = "バックアップを復元")
          }
          IconButton(onClick = { showSettingsDialog = true }) {
            Icon(Icons.Default.Settings, contentDescription = "設定")
          }
        },
      )
    },
    floatingActionButton = {
      if (uiState.filter != NotebookFilter.TRASH) {
        ExtendedFloatingActionButton(
          onClick = { showCreateDialog = true },
          icon = { Icon(Icons.Default.Add, contentDescription = null) },
          text = { Text("新規ノート") },
        )
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedTextField(
        value = uiState.searchQuery,
        onValueChange = viewModel::onSearchQueryChange,
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
          if (uiState.searchQuery.isNotEmpty()) {
            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
              Icon(Icons.Default.Close, contentDescription = "クリア")
            }
          }
        },
        placeholder = { Text("ノート名・タグで検索...") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        NotebookFilter.entries.forEach { filter ->
          FilterChip(
            selected = uiState.filter == filter,
            onClick = { viewModel.onFilterSelected(filter) },
            label = { Text(filter.label) },
          )
        }
        if (uiState.filter == NotebookFilter.TRASH && uiState.notebooks.isNotEmpty()) {
          TextButton(onClick = viewModel::emptyTrash) {
            Text("ゴミ箱を空にする", color = MaterialTheme.colorScheme.error)
          }
        }
      }

      when {
        uiState.isLoading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        uiState.notebooks.isEmpty() -> {
          EmptyNotebookShelf(
            isTrash = uiState.filter == NotebookFilter.TRASH,
            onQuickCreatePaged = {
              viewModel.createNotebook(
                title = "講義・学習ノート",
                mode = NotebookMode.PAGED,
                template = PaperTemplate.GRID,
                coverColorHex = COVER_COLOR_PRESETS[0],
                onCreated = onOpenNotebook,
              )
            },
            onQuickCreateInfinite = {
              viewModel.createNotebook(
                title = "無限マインドマップ",
                mode = NotebookMode.INFINITE,
                template = PaperTemplate.DOT,
                coverColorHex = COVER_COLOR_PRESETS[1],
                onCreated = onOpenNotebook,
              )
            },
            onImportPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
          )
        }
        else -> {
          LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 185.dp),
            contentPadding = PaddingValues(bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(uiState.notebooks, key = { it.id }) { meta ->
              NotebookCard(
                meta = meta,
                inTrash = uiState.filter == NotebookFilter.TRASH,
                onClick = {
                  if (uiState.filter != NotebookFilter.TRASH) {
                    if (meta.isLocked && uiState.settings.pinHashSha256 != null) {
                      pinUnlockTarget = meta
                    } else {
                      onOpenNotebook(meta.id)
                    }
                  }
                },
                onTogglePin = { viewModel.togglePin(meta.id) },
                onToggleLock = { viewModel.toggleLock(meta.id) },
                onRename = { renameTarget = meta },
                onMoveToTrash = { viewModel.moveToTrash(meta.id) },
                onRestore = { viewModel.restoreFromTrash(meta.id) },
                onDeletePermanently = { viewModel.deletePermanently(meta.id) },
              )
            }
          }
        }
      }
    }
  }

  if (showCreateDialog) {
    CreateNotebookDialog(
      onDismiss = { showCreateDialog = false },
      onCreate = { title, mode, template, colorHex ->
        showCreateDialog = false
        viewModel.createNotebook(title, mode, template, colorHex, onOpenNotebook)
      },
    )
  }

  if (showSettingsDialog) {
    AppSettingsDialog(
      settings = uiState.settings,
      onDismiss = { showSettingsDialog = false },
      onSave = { updated ->
        showSettingsDialog = false
        viewModel.saveSettings(updated)
      },
    )
  }

  renameTarget?.let { target ->
    RenameNotebookDialog(
      currentTitle = target.title,
      onDismiss = { renameTarget = null },
      onConfirm = { newTitle ->
        renameTarget = null
        viewModel.renameNotebook(target.id, newTitle)
      },
    )
  }

  pinUnlockTarget?.let { target ->
    PinUnlockDialog(
      notebookTitle = target.title,
      onDismiss = { pinUnlockTarget = null },
      onVerify = { pin ->
        if (viewModel.verifyPin(pin)) {
          pinUnlockTarget = null
          onOpenNotebook(target.id)
          true
        } else {
          false
        }
      },
    )
  }
}

@Composable
private fun EmptyNotebookShelf(
  isTrash: Boolean,
  onQuickCreatePaged: () -> Unit,
  onQuickCreateInfinite: () -> Unit,
  onImportPdf: () -> Unit,
) {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.padding(24.dp),
    ) {
      Text(
        text = if (isTrash) "ゴミ箱は空です" else "まだノートがありません",
        style = MaterialTheme.typography.titleMedium,
      )
      if (!isTrash) {
        Text(
          text = "ページ形式のノート・無限キャンバス・PDF注釈ノートをすぐに始められます。",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(onClick = onQuickCreatePaged) {
            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("方眼ノート")
          }
          OutlinedButton(onClick = onQuickCreateInfinite) {
            Icon(Icons.Default.AllInclusive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("無限キャンバス")
          }
          OutlinedButton(onClick = onImportPdf) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("PDF読込")
          }
        }
      }
    }
  }
}

@Composable
private fun NotebookCard(
  meta: NotebookMeta,
  inTrash: Boolean,
  onClick: () -> Unit,
  onTogglePin: () -> Unit,
  onToggleLock: () -> Unit,
  onRename: () -> Unit,
  onMoveToTrash: () -> Unit,
  onRestore: () -> Unit,
  onDeletePermanently: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val dateLabel = remember(meta.updatedAtMs) {
    SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(meta.updatedAtMs))
  }

  ElevatedCard(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(92.dp)
          .background(Color(meta.coverColorHex))
          .padding(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Surface(
            color = Color.Black.copy(alpha = 0.28f),
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = if (meta.hasPdf) "PDF" else meta.mode.displayName,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }

          Row {
            if (!inTrash) {
              if (meta.isLocked) {
                Icon(
                  Icons.Default.Lock,
                  contentDescription = "ロック中",
                  tint = Color.White,
                  modifier = Modifier
                    .padding(end = 4.dp)
                    .size(18.dp),
                )
              }
              IconButton(onClick = onTogglePin, modifier = Modifier.size(28.dp)) {
                Icon(
                  imageVector = if (meta.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                  contentDescription = "ピン留め",
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            Box {
              IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(28.dp)) {
                Icon(
                  imageVector = Icons.Default.MoreVert,
                  contentDescription = "メニュー",
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
              }
              DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
              ) {
                if (inTrash) {
                  DropdownMenuItem(
                    text = { Text("復元") },
                    leadingIcon = { Icon(Icons.Default.RestoreFromTrash, contentDescription = null) },
                    onClick = {
                      menuExpanded = false
                      onRestore()
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("完全削除") },
                    leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null) },
                    onClick = {
                      menuExpanded = false
                      onDeletePermanently()
                    },
                  )
                } else {
                  DropdownMenuItem(
                    text = { Text("名前を変更") },
                    leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) },
                    onClick = {
                      menuExpanded = false
                      onRename()
                    },
                  )
                  DropdownMenuItem(
                    text = { Text(if (meta.isLocked) "ロック解除" else "PINロック") },
                    leadingIcon = {
                      Icon(if (meta.isLocked) Icons.Default.LockOpen else Icons.Default.Lock, contentDescription = null)
                    },
                    onClick = {
                      menuExpanded = false
                      onToggleLock()
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("ゴミ箱へ移動") },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                    onClick = {
                      menuExpanded = false
                      onMoveToTrash()
                    },
                  )
                }
              }
            }
          }
        }
      }

      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = meta.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${if (meta.hasPdf) "PDF注釈" else meta.template.displayName}・${meta.pageIds.size.coerceAtLeast(1)}P",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = dateLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun CreateNotebookDialog(
  onDismiss: () -> Unit,
  onCreate: (String, NotebookMode, PaperTemplate, Long) -> Unit,
) {
  var title by remember { mutableStateOf("新しいノート") }
  var mode by remember { mutableStateOf(NotebookMode.PAGED) }
  var template by remember { mutableStateOf(PaperTemplate.GRID) }
  var coverColor by remember { mutableLongStateOf(COVER_COLOR_PRESETS.first()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("新規ノート作成") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("ノートタイトル") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Text("ノート形式", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          NotebookMode.entries.forEach { m ->
            FilterChip(
              selected = mode == m,
              onClick = { mode = m },
              label = { Text(m.displayName) },
            )
          }
        }

        Text("用紙テンプレート", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PaperTemplate.entries.forEach { t ->
            FilterChip(
              selected = template == t,
              onClick = { template = t },
              label = { Text(t.displayName) },
            )
          }
        }

        Text("表紙カラー", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          COVER_COLOR_PRESETS.forEach { hex ->
            val selected = coverColor == hex
            Box(
              modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(hex))
                .border(
                  width = if (selected) 3.dp else 1.dp,
                  color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                  shape = CircleShape,
                )
                .clickable { coverColor = hex },
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { onCreate(title, mode, template, coverColor) }) {
        Text("作成して開く")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

@Composable
private fun AppSettingsDialog(
  settings: AppSettings,
  onDismiss: () -> Unit,
  onSave: (AppSettings) -> Unit,
) {
  var apiKey by remember(settings) { mutableStateOf(settings.geminiApiKey) }
  var model by remember(settings) { mutableStateOf(settings.geminiModel) }
  var newPin by remember { mutableStateOf("") }
  var clearPin by remember { mutableStateOf(false) }
  var syncDark by remember(settings) { mutableStateOf(settings.syncSmartInversionWithOs) }
  var stylusOnly by remember(settings) { mutableStateOf(settings.stylusOnlyDrawing) }
  var laserMs by remember(settings) { mutableFloatStateOf(settings.laserDurationMs.toFloat()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("MyNote 設定") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedTextField(
          value = apiKey,
          onValueChange = { apiKey = it.trim() },
          label = { Text("Gemini API キー（AI機能用）") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = model,
          onValueChange = { model = it.trim() },
          label = { Text("Gemini モデル名") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = newPin,
          onValueChange = { if (it.length <= 12 && it.all(Char::isDigit)) newPin = it },
          label = {
            Text(if (settings.pinHashSha256 != null) "PIN変更（4〜12桁・空欄で維持）" else "新規PIN設定（4〜12桁）")
          },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (settings.pinHashSha256 != null) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("設定済みPINを削除", modifier = Modifier.weight(1f))
            Switch(checked = clearPin, onCheckedChange = { clearPin = it })
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("スマート反転をOSダークモードに連動", modifier = Modifier.weight(1f))
          Switch(checked = syncDark, onCheckedChange = { syncDark = it })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("スタイラスのみで描画（指は移動専用）", modifier = Modifier.weight(1f))
          Switch(checked = stylusOnly, onCheckedChange = { stylusOnly = it })
        }

        Column {
          Text("レーザーポインター残光時間: ${(laserMs / 1000f * 10).roundToInt() / 10f}秒")
          Slider(value = laserMs, onValueChange = { laserMs = it }, valueRange = 500f..4000f)
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val nextPinHash = when {
            clearPin -> null
            newPin.length >= 4 -> FileNotebookRepository.hashPin(newPin)
            else -> settings.pinHashSha256
          }
          onSave(
            settings.copy(
              geminiApiKey = apiKey,
              geminiModel = model.ifBlank { "gemini-2.5-flash" },
              pinHashSha256 = nextPinHash,
              syncSmartInversionWithOs = syncDark,
              stylusOnlyDrawing = stylusOnly,
              laserDurationMs = laserMs.toLong(),
            ),
          )
        },
      ) { Text("保存") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

@Composable
private fun PinUnlockDialog(
  notebookTitle: String,
  onDismiss: () -> Unit,
  onVerify: (String) -> Boolean,
) {
  var pin by remember { mutableStateOf("") }
  var error by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("PINロック解除: $notebookTitle") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = pin,
          onValueChange = {
            if (it.length <= 12 && it.all(Char::isDigit)) {
              pin = it
              error = false
            }
          },
          label = { Text("4〜12桁のPIN") },
          visualTransformation = PasswordVisualTransformation(),
          isError = error,
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (error) {
          Text("PINが一致しません", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { if (!onVerify(pin)) error = true }) { Text("開く") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}

@Composable
private fun RenameNotebookDialog(
  currentTitle: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var text by remember(currentTitle) { mutableStateOf(currentTitle) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("ノート名を変更") },
    text = {
      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(text) }) { Text("保存") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("キャンセル") }
    },
  )
}
