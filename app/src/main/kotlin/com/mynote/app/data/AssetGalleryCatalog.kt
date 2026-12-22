package com.mynote.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class HarmonyPalettePreset(
  val id: String,
  val name: String,
  val colors: List<Long>,
)

data class GalleryCoverPreset(
  val id: String,
  val name: String,
  val style: CoverStyle,
  val coverColorHex: Long,
  val paperTemplate: PaperTemplate,
  val decorSvg: String? = null,
)

data class GalleryStickerPreset(
  val id: String,
  val name: String,
  val category: String,
  val svgContent: String,
  val widthDp: Float = 220f,
  val heightDp: Float = 90f,
)

data class GalleryPaperPreset(
  val id: String,
  val name: String,
  val svgContent: String,
)

data class FontStoreItem(
  val id: String,
  val displayName: String,
  val fileName: String,
  val category: String,
  val sampleText: String,
  val downloadUrl: String,
)

/**
 * Curated free design gallery, harmony palettes, learning frames, line-art covers/watermarks,
 * on-demand downloadable TTF font store, and CSV table stamps (Items 13, 15, 19, 34, 35, 37).
 */
object AssetGalleryCatalog {

  val HARMONY_COLOR_PALETTES = listOf(
    HarmonyPalettePreset(
      id = "nordic",
      name = "くすみ北欧",
      colors = listOf(0xFF2B3A42, 0xFF3F6E7A, 0xFFB56576, 0xFF6D597A, 0xFFE5989B),
    ),
    HarmonyPalettePreset(
      id = "cafe",
      name = "カフェモカ",
      colors = listOf(0xFF3E2723, 0xFF6D4C41, 0xFF8D6E63, 0xFFA1887F, 0xFFD7CCC8),
    ),
    HarmonyPalettePreset(
      id = "pastel_study",
      name = "パステル学習",
      colors = listOf(0xFF334155, 0xFF0284C7, 0xFFE11D48, 0xFF059669, 0xFFF59E0B),
    ),
    HarmonyPalettePreset(
      id = "mono_red",
      name = "モノトーン＋赤",
      colors = listOf(0xFF111827, 0xFF4B5563, 0xFF9CA3AF, 0xFFDC2626, 0xFFEA580C),
    ),
    HarmonyPalettePreset(
      id = "forest",
      name = "フォレスト",
      colors = listOf(0xFF1B4332, 0xFF2D6A4F, 0xFF40916C, 0xFF52B788, 0xFFD97706),
    ),
    HarmonyPalettePreset(
      id = "twilight",
      name = "トワイライト",
      colors = listOf(0xFF1E1B4B, 0xFF3730A3, 0xFF7C3AED, 0xFFDB2777, 0xFF0D9488),
    ),
  )

  val GALLERY_COVER_PRESETS = listOf(
    GalleryCoverPreset("cov_band", "定番背表紙バンド", CoverStyle.SPINE_BAND, 0xFF3730A3, PaperTemplate.GRID),
    GalleryCoverPreset("cov_craft", "ナチュラルクラフト", CoverStyle.CRAFT, 0xFF8D6E63, PaperTemplate.RULED),
    GalleryCoverPreset("cov_min_grid", "北欧ミニマル方眼", CoverStyle.MINIMAL_GRID, 0xFF0F766E, PaperTemplate.DOT),
    GalleryCoverPreset("cov_charcoal", "チャコール表紙スタジオ", CoverStyle.SOLID, 0xFF1E293B, PaperTemplate.CORNELL),
    GalleryCoverPreset("cov_sakura", "サクラ study", CoverStyle.SPINE_BAND, 0xFFBE123C, PaperTemplate.TWO_COLUMN),
    GalleryCoverPreset("cov_exam", "集中ダーク方眼", CoverStyle.SOLID, 0xFF0F172A, PaperTemplate.DARK_GRID),
  )

  val LEARNING_STICKER_PRESETS = listOf(
    GalleryStickerPreset(
      id = "stk_ribbon",
      name = "見出しリボン枠",
      category = "見出し",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 60"><rect x="6" y="8" width="228" height="44" rx="10" fill="#E0E7FF" stroke="#3730A3" stroke-width="3"/><rect x="6" y="8" width="16" height="44" rx="4" fill="#3730A3"/></svg>""",
      widthDp = 260f,
      heightDp = 64f,
    ),
    GalleryStickerPreset(
      id = "stk_point",
      name = "重要ポイント枠",
      category = "学習枠",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 260 120"><rect x="6" y="16" width="248" height="98" rx="10" fill="#FEF2F2" stroke="#DC2626" stroke-width="2.5"/><rect x="20" y="4" width="96" height="24" rx="6" fill="#DC2626"/></svg>""",
      widthDp = 280f,
      heightDp = 128f,
    ),
    GalleryStickerPreset(
      id = "stk_compare",
      name = "比較2カラム枠",
      category = "図解",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 180"><rect x="6" y="6" width="148" height="168" rx="8" fill="#EFF6FF" stroke="#1D4ED8" stroke-width="2"/><rect x="166" y="6" width="148" height="168" rx="8" fill="#ECFDF5" stroke="#047857" stroke-width="2"/></svg>""",
      widthDp = 340f,
      heightDp = 190f,
    ),
    GalleryStickerPreset(
      id = "stk_badge_01",
      name = "番号バッジ枠",
      category = "見出し",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 80 80"><circle cx="40" cy="40" r="32" fill="#0F766E" stroke="#134E4A" stroke-width="3"/></svg>""",
      widthDp = 56f,
      heightDp = 56f,
    ),
    GalleryStickerPreset(
      id = "stk_curve_dash",
      name = "曲線破線パス",
      category = "線画デコ",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 300 90"><path d="M10 70 Q90 10 150 50 T290 25" fill="none" stroke="#64748B" stroke-width="3" stroke-dasharray="10 8" stroke-linecap="round"/></svg>""",
      widthDp = 300f,
      heightDp = 90f,
    ),
    GalleryStickerPreset(
      id = "stk_botanical_line",
      name = "線画リーフデコ",
      category = "線画デコ",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 180 180"><path d="M90 165 Q90 85 90 20 M90 120 Q45 95 35 60 Q75 68 90 110 M90 85 Q135 60 145 30 Q108 38 90 78" fill="none" stroke="#334155" stroke-width="3" stroke-linecap="round"/></svg>""",
      widthDp = 180f,
      heightDp = 180f,
    ),
  )

  val GALLERY_PAPER_PRESETS = listOf(
    GalleryPaperPreset(
      id = "paper_weekly",
      name = "週間プランナー",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 794 1123"><rect x="28" y="28" width="738" height="1067" rx="12" fill="none" stroke="#94A3B8" stroke-width="2"/><line x1="28" y1="180" x2="766" y2="180" stroke="#94A3B8" stroke-width="2"/><line x1="28" y1="332" x2="766" y2="332" stroke="#94A3B8" stroke-width="2"/><line x1="28" y1="484" x2="766" y2="484" stroke="#94A3B8" stroke-width="2"/><line x1="28" y1="636" x2="766" y2="636" stroke="#94A3B8" stroke-width="2"/><line x1="28" y1="788" x2="766" y2="788" stroke="#94A3B8" stroke-width="2"/><line x1="28" y1="940" x2="766" y2="940" stroke="#94A3B8" stroke-width="2"/><line x1="210" y1="28" x2="210" y2="1095" stroke="#CBD5E1" stroke-width="2"/></svg>""",
    ),
    GalleryPaperPreset(
      id = "paper_vocab",
      name = "単語帳・暗記シート",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 794 1123"><line x1="340" y1="40" x2="340" y2="1080" stroke="#F87171" stroke-width="2"/><line x1="690" y1="40" x2="690" y2="1080" stroke="#CBD5E1" stroke-width="2"/><rect x="40" y="90" width="714" height="44" fill="none" stroke="#E2E8F0" stroke-width="1.5"/><rect x="40" y="134" width="714" height="44" fill="none" stroke="#E2E8F0" stroke-width="1.5"/><rect x="40" y="178" width="714" height="44" fill="none" stroke="#E2E8F0" stroke-width="1.5"/><rect x="40" y="222" width="714" height="44" fill="none" stroke="#E2E8F0" stroke-width="1.5"/><rect x="40" y="266" width="714" height="44" fill="none" stroke="#E2E8F0" stroke-width="1.5"/><rect x="40" y="310" width="714" height="44" fill="none" stroke="#E2E8F0" stroke-width="1.5"/></svg>""",
    ),
    GalleryPaperPreset(
      id = "paper_3col_read",
      name = "3列音読・対訳表",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 794 1123"><line x1="264" y1="40" x2="264" y2="1080" stroke="#94A3B8" stroke-width="2"/><line x1="528" y1="40" x2="528" y2="1080" stroke="#94A3B8" stroke-width="2"/><line x1="24" y1="90" x2="770" y2="90" stroke="#64748B" stroke-width="2.5"/></svg>""",
    ),
    GalleryPaperPreset(
      id = "paper_genkou",
      name = "原稿・小論文マス目",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 794 1123"><rect x="48" y="64" width="698" height="994" fill="none" stroke="#10B981" stroke-width="2.5"/><line x1="118" y1="64" x2="118" y2="1058" stroke="#6EE7B7" stroke-width="1.5"/><line x1="188" y1="64" x2="188" y2="1058" stroke="#6EE7B7" stroke-width="1.5"/><line x1="258" y1="64" x2="258" y2="1058" stroke="#6EE7B7" stroke-width="1.5"/><line x1="328" y1="64" x2="328" y2="1058" stroke="#6EE7B7" stroke-width="1.5"/><line x1="398" y1="64" x2="398" y2="1058" stroke="#6EE7B7" stroke-width="1.5"/><line x1="468" y1="64" x2="468" y2="1058" stroke="#6EE7B7" stroke-width="1.5"/><line x1="538" y1="64" x2="538" y2="1058" stroke="#6EE7B7" stroke-width="1.5"/><line x1="608" y1="64" x2="608" y2="1058" stroke="#6EE7B7" stroke-width="1.5"/><line x1="678" y1="64" x2="678" y2="1058" stroke="#6EE7B7" stroke-width="1.5"/></svg>""",
    ),
  )

  val FONT_STORE_ITEMS = listOf(
    FontStoreItem("f_klee", "Klee One (教科書・手書き風)", "KleeOne-Regular.ttf", "日本語手書き", "美しい教科書風の日本語", "https://raw.githubusercontent.com/google/fonts/main/ofl/kleeone/KleeOne-Regular.ttf"),
    FontStoreItem("f_zen_kure", "Zen Kurenaido (クレナイ手書き)", "ZenKurenaido-Regular.ttf", "日本語手書き", "柔らかいペン字ノート", "https://raw.githubusercontent.com/google/fonts/main/ofl/zenkurenaido/ZenKurenaido-Regular.ttf"),
    FontStoreItem("f_yomogi", "Yomogi (よもぎ手書き)", "Yomogi-Regular.ttf", "日本語手書き", "かわいいノート手書き文字", "https://raw.githubusercontent.com/google/fonts/main/ofl/yomogi/Yomogi-Regular.ttf"),
    FontStoreItem("f_kiwi", "Kiwi Maru (まる文字)", "KiwiMaru-Regular.ttf", "日本語手書き", "見やすい丸みフォント", "https://raw.githubusercontent.com/google/fonts/main/ofl/kiwimaru/KiwiMaru-Regular.ttf"),
    FontStoreItem("f_caveat", "Caveat (英語手書き)", "Caveat-Regular.ttf", "英語手書き", "Stylish Handwritten Notes", "https://raw.githubusercontent.com/google/fonts/main/ofl/caveat/static/Caveat-Regular.ttf"),
    FontStoreItem("f_kalam", "Kalam (フェルトペン風)", "Kalam-Regular.ttf", "英語手書き", "Clean Marker English", "https://raw.githubusercontent.com/google/fonts/main/ofl/kalam/Kalam-Regular.ttf"),
    FontStoreItem("f_patrick", "Patrick Hand", "PatrickHand-Regular.ttf", "英語手書き", "Tidy Flashcard Script", "https://raw.githubusercontent.com/google/fonts/main/ofl/patrickhand/PatrickHand-Regular.ttf"),
    FontStoreItem("f_architect", "Architects Daughter", "ArchitectsDaughter-Regular.ttf", "英語手書き", "Architecture Neat Print", "https://raw.githubusercontent.com/google/fonts/main/ofl/architectsdaughter/ArchitectsDaughter-Regular.ttf"),
    FontStoreItem("f_noto_sans_b", "Noto Sans JP Bold", "NotoSansJP-Bold.ttf", "実用定番", "くっきり見出しゴシック", "https://fonts.gstatic.com/s/notosansjp/v57/-F6jfjtqLzI2JPCgQBnw7HFyzSD-AsregP8VFPYk75s.ttf"),
    FontStoreItem("f_noto_serif_b", "Noto Serif JP Bold", "NotoSerifJP-Bold.ttf", "実用定番", "論文・見出し明朝体", "https://fonts.gstatic.com/s/notoserifjp/v34/xn71YHs72GKoTvER4Gn3b5eMRtWGkp6o7MjQ2bzWPebA.ttf"),
    FontStoreItem("f_biz_gothic", "BIZ UDPGothic (UD書体)", "BIZUDPGothic-Regular.ttf", "実用定番", "読み間違いしにくいUDゴシック", "https://raw.githubusercontent.com/google/fonts/main/ofl/bizudpgothic/BIZUDPGothic-Regular.ttf"),
    FontStoreItem("f_biz_mincho", "BIZ UDPMincho (UD明朝)", "BIZUDPMincho-Regular.ttf", "実用定番", "長文精読向けUD明朝", "https://raw.githubusercontent.com/google/fonts/main/ofl/bizudpmincho/BIZUDPMincho-Regular.ttf"),
    FontStoreItem("f_mplus", "M PLUS 1p", "MPLUS1p-Regular.ttf", "実用定番", "すっきりモダン本文", "https://raw.githubusercontent.com/google/fonts/main/ofl/mplus1p/MPLUS1p-Regular.ttf"),
    FontStoreItem("f_shippori", "しっぽり明朝", "ShipporiMincho-Regular.ttf", "実用定番", "品のある見出し・本文明朝", "https://raw.githubusercontent.com/google/fonts/main/ofl/shipporimincho/ShipporiMincho-Regular.ttf"),
    FontStoreItem("f_jb_mono", "JetBrains Mono", "JetBrainsMono-Regular.ttf", "実用定番", "fun code(x) = x * 2", "https://raw.githubusercontent.com/google/fonts/main/ofl/jetbrainsmono/fonts/ttf/JetBrainsMono-Regular.ttf"),
  )

  val BUILTIN_CSV_TABLE_STAMPS: List<CsvTableStamp> by lazy {
    listOfNotNull(
      parseCsvToTableStamp("週間時間割表", "時限,月,火,水,木,金\n1限,,,,,\n2限,,,,,\n3限,,,,,\n4限,,,,,"),
      parseCsvToTableStamp("英単語テスト枠", "No.,単語,意味,理解度\n1,,,\n2,,,\n3,,,\n4,,,\n5,,,"),
      parseCsvToTableStamp("2対象比較表", "観点,対象A,対象B\n定義,,\nメリット,,\n注意点,,"),
      parseCsvToTableStamp("統計・評価チェック表", "項目,結果,評価,メモ\n課題1,,,\n課題2,,,\n総合,,,"),
    )
  }

  /**
   * Parses RFC-4180-style CSV (including quoted commas) into a rectangular [CsvTableStamp].
   */
  fun parseCsvToTableStamp(name: String, csvText: String): CsvTableStamp? {
    val lines = csvText.replace("\r\n", "\n").replace('\r', '\n')
      .split('\n')
      .filter { it.isNotBlank() }
    if (lines.isEmpty()) return null

    val parsedRows = lines.map { parseCsvLine(it) }
    val cols = parsedRows.maxOfOrNull { it.size }?.coerceIn(1, 12) ?: return null
    val rows = parsedRows.size.coerceIn(1, 20)
    val cells = buildList {
      for (r in 0 until rows) {
        val row = parsedRows[r]
        for (c in 0 until cols) {
          add(row.getOrNull(c).orEmpty().trim())
        }
      }
    }
    return CsvTableStamp(
      name = name.trim().ifBlank { "表スタンプ" },
      rows = rows,
      cols = cols,
      cells = cells,
    )
  }

  private fun parseCsvLine(line: String): List<String> {
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val ch = line[i]
      when {
        ch == '"' -> {
          if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
            cur.append('"')
            i++
          } else {
            inQuotes = !inQuotes
          }
        }
        ch == ',' && !inQuotes -> {
          out.add(cur.toString())
          cur.clear()
        }
        else -> cur.append(ch)
      }
      i++
    }
    out.add(cur.toString())
    return out
  }

  suspend fun downloadFont(item: FontStoreItem, fontDir: File): Result<File> =
    withContext(Dispatchers.IO) {
      fontDir.mkdirs()
      val target = File(fontDir, item.fileName)
      if (target.exists() && target.length() > 10_000L) {
        return@withContext Result.success(target)
      }
      val tmp = File(fontDir, "${item.fileName}.tmp")
      var conn: HttpURLConnection? = null
      try {
        conn = (URL(item.downloadUrl).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 10_000
          readTimeout = 25_000
        }
        if (conn.responseCode !in 200..299) {
          return@withContext Result.failure(IllegalStateException("HTTP ${conn.responseCode}"))
        }
        conn.inputStream.buffered().use { inp ->
          tmp.outputStream().use { out -> inp.transferLimited(out,32L*MIB) }
        }
        if (tmp.length() < 10_000L) {
          tmp.delete()
          return@withContext Result.failure(IllegalStateException("フォントデータが不完全です"))
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
          tmp.copyTo(target, overwrite = true)
          tmp.delete()
        }
        Result.success(target)
      } catch (e: Exception) {
        tmp.delete()
        if(e is kotlinx.coroutines.CancellationException)throw e
        Result.failure(e)
      } finally {
        conn?.disconnect()
      }
    }

  data class PaperGradientPreset(
    val id: String,
    val name: String,
    val startColorHex: Long,
    val endColorHex: Long,
    val angleDeg: Float = 135f,
  )

  val PAPER_PASTEL_COLORS = listOf(
    "ピュア白" to 0xFFFFFEFBL,
    "クリーム" to 0xFFFDF6E3L,
    "セージ" to 0xFFECFDF5L,
    "ブルーミスト" to 0xFFEFF6FFL,
    "ラベンダー" to 0xFFF5F3FFL,
    "さくら" to 0xFFFFF1F2L,
    "クラフト" to 0xFFF3E1C8L,
    "チャコール" to 0xFF1E293BL,
  )

  val PAPER_GRADIENT_PRESETS = listOf(
    PaperGradientPreset("grad_dawn", "朝焼けピンク", 0xFFFFF7EDL, 0xFFFCE7F3L, 135f),
    PaperGradientPreset("grad_mint", "ミントの空", 0xFFECFDF5L, 0xFFE0F2FEL, 135f),
    PaperGradientPreset("grad_lavender", "ラベンダー霞", 0xFFF5F3FFL, 0xFFE0E7FFL, 120f),
    PaperGradientPreset("grad_cream", "クリーム陽だまり", 0xFFFFFBEBL, 0xFFFEF3C7L, 180f),
    PaperGradientPreset("grad_blue_mist", "淡ブルーグラデ", 0xFFF8FAFFL, 0xFFDBEAFEL, 150f),
    PaperGradientPreset("grad_night", "ミッドナイト", 0xFF1E293BL, 0xFF0F172AL, 135f),
  )

  val PAPER_DECO_STICKERS = listOf(
    GalleryStickerPreset(
      id = "deco_botanical",
      name = "線画ボタニカル",
      category = "線画デコ",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 220 280"><path d="M110 265 C108 190 112 110 110 24 M110 205 C65 182 48 145 55 112 C86 128 102 158 110 192 M110 155 C155 132 174 96 168 62 C136 78 120 108 110 142 M110 102 C78 86 68 60 72 34 C94 48 104 72 110 92" fill="none" stroke="#475569" stroke-width="2.5" stroke-linecap="round"/></svg>""",
      widthDp = 220f,
      heightDp = 280f,
    ),
    GalleryStickerPreset(
      id = "deco_corner_flora",
      name = "角飾りフレーム",
      category = "フレーム",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200"><path d="M12 180 L12 24 Q12 12 24 12 L180 12 M30 140 Q32 32 140 30" fill="none" stroke="#64748B" stroke-width="2.5" stroke-linecap="round"/><circle cx="32" cy="32" r="10" fill="none" stroke="#047857" stroke-width="2.2"/></svg>""",
      widthDp = 200f,
      heightDp = 200f,
    ),
    GalleryStickerPreset(
      id = "deco_washi_mint",
      name = "マステ見出し帯",
      category = "マステ",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 360 54"><polygon points="6,6 350,4 344,24 354,48 8,50 14,26" fill="#A7F3D0" stroke="#059669" stroke-width="1.5"/></svg>""",
      widthDp = 360f,
      heightDp = 54f,
    ),
    GalleryStickerPreset(
      id = "deco_stardust",
      name = "星屑アクセント",
      category = "線画デコ",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 260 120"><circle cx="44" cy="40" r="14" fill="none" stroke="#6366F1" stroke-width="2"/><path d="M135 20 L142 42 L164 49 L142 56 L135 78 L128 56 L106 49 L128 42 Z" fill="none" stroke="#4F46E5" stroke-width="2"/><circle cx="215" cy="74" r="8" fill="#C7D2FE"/></svg>""",
      widthDp = 260f,
      heightDp = 120f,
    ),
    GalleryStickerPreset(
      id = "deco_wave_border",
      name = "ウェーブボーダー",
      category = "ボーダー",
      svgContent = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 60"><path d="M0 30 Q25 8 50 30 T100 30 T150 30 T200 30 T250 30 T300 30 T350 30 T400 30" fill="none" stroke="#94A3B8" stroke-width="2.5" stroke-linecap="round"/></svg>""",
      widthDp = 400f,
      heightDp = 60f,
    ),
  )
}
