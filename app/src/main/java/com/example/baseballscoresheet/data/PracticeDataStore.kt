package com.example.baseballscoresheet.data

import com.example.baseballscoresheet.util.SecurityUtils
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class PracticeDataStore(
    private val store: JsonFileStore,
    private val migrationStore: PracticeMigrationStore,
    private val ioDispatcher: CoroutineDispatcher
) {
    private val mutex = Mutex()
    private val practicePlansFile = store.file("practice_plans.json")
    private val practicePresetsFile = store.file("practice_presets.json")
    private val rotationStationTemplatesFile = store.file("rotation_station_templates.json")
    private val drillNotesFile = store.file("drill_notes.json")
    private val drillNotesSeedVersionFile = store.file("drill_notes_seed_version.txt")

    private val _practicePlans = MutableStateFlow<List<PracticePlan>>(emptyList())
    val practicePlans: StateFlow<List<PracticePlan>> = _practicePlans.asStateFlow()

    private val _practicePresets = MutableStateFlow<List<PracticePreset>>(emptyList())
    val practicePresets: StateFlow<List<PracticePreset>> = _practicePresets.asStateFlow()

    private val _rotationStationTemplates = MutableStateFlow<List<RotationStationTemplate>>(emptyList())
    val rotationStationTemplates: StateFlow<List<RotationStationTemplate>> = _rotationStationTemplates.asStateFlow()

    private val _drillNotes = MutableStateFlow<List<DrillNote>>(emptyList())
    val drillNotes: StateFlow<List<DrillNote>> = _drillNotes.asStateFlow()

    fun loadAll() {
        _practicePlans.value = store.readList(practicePlansFile)
        _practicePresets.value = store.readList(practicePresetsFile)
        _rotationStationTemplates.value = store.readList(rotationStationTemplatesFile)
        _drillNotes.value = store.readList(drillNotesFile)
    }

    suspend fun ensureDefaultsAndMigrations() = withContext(ioDispatcher) {
        mutex.withLock {
            migrateDefaultDrillNotesIfNeeded()
            if (_practicePresets.value.isEmpty()) {
                insertDefaultPracticePresets()
            }
            if (_rotationStationTemplates.value.isEmpty()) {
                insertDefaultRotationStationTemplates()
            }
            migratePracticeDefaultsIfNeeded()
        }
    }

    suspend fun insertPracticePlan(
        plan: PracticePlan,
        currentMyTeamSeasonId: () -> Long?
    ) = withContext(ioDispatcher) {
        mutex.withLock {
            val existing = _practicePlans.value.find { it.id == plan.id }
            val resolvedPlan = if (existing == null && plan.seasonId == null) {
                plan.copy(seasonId = currentMyTeamSeasonId())
            } else {
                plan
            }
            val current = _practicePlans.value.filter { it.id != resolvedPlan.id } + resolvedPlan
            val sorted = current.sortedByDescending { it.date }
            _practicePlans.value = sorted
            store.writeList(practicePlansFile, sorted)
        }
    }

    suspend fun deletePracticePlan(planId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _practicePlans.value.filter { it.id != planId }
            if (current.size == _practicePlans.value.size) return@withLock
            _practicePlans.value = current
            store.writeList(practicePlansFile, current)
        }
    }

    suspend fun insertPracticePreset(preset: PracticePreset) = withContext(ioDispatcher) {
        mutex.withLock {
            val existingIndex = _practicePresets.value.indexOfFirst { it.id == preset.id }
            val updated = if (existingIndex >= 0) {
                _practicePresets.value.toMutableList().apply { set(existingIndex, preset) }
            } else {
                _practicePresets.value + preset
            }
            _practicePresets.value = updated
            store.writeList(practicePresetsFile, updated)
        }
    }

    suspend fun deletePracticePreset(presetId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _practicePresets.value.filter { it.id != presetId }
            if (current.size == _practicePresets.value.size) return@withLock
            _practicePresets.value = current
            store.writeList(practicePresetsFile, current)
        }
    }

    suspend fun resetPracticePresetsToDefault() = withContext(ioDispatcher) {
        mutex.withLock {
            insertDefaultPracticePresets()
        }
    }

    suspend fun insertRotationStationTemplate(template: RotationStationTemplate) = withContext(ioDispatcher) {
        mutex.withLock {
            val existingIndex = _rotationStationTemplates.value.indexOfFirst { it.id == template.id }
            val updated = if (existingIndex >= 0) {
                _rotationStationTemplates.value.toMutableList().apply { set(existingIndex, template) }
            } else {
                _rotationStationTemplates.value + template
            }
            _rotationStationTemplates.value = updated
            store.writeList(rotationStationTemplatesFile, updated)
        }
    }

    suspend fun deleteRotationStationTemplate(templateId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _rotationStationTemplates.value.filter { it.id != templateId }
            if (current.size == _rotationStationTemplates.value.size) return@withLock
            _rotationStationTemplates.value = current
            store.writeList(rotationStationTemplatesFile, current)
        }
    }

    suspend fun resetRotationStationTemplatesToDefault() = withContext(ioDispatcher) {
        mutex.withLock {
            insertDefaultRotationStationTemplates()
        }
    }

    private fun deleteUnusedDrillImageFiles(removedPaths: List<String>, remainingNotes: List<DrillNote>) {
        if (removedPaths.isEmpty()) return
        val stillUsed = remainingNotes.flatMap { it.imageUris }.toSet()
        val drillImagesDir = store.file("drill_images")
        removedPaths.distinct().forEach { path ->
            if (path !in stillUsed && !path.startsWith("content://")) {
                runCatching {
                    val f = java.io.File(path)
                    val isInsideDir = SecurityUtils.isWithinDirectory(drillImagesDir, f) &&
                        f.canonicalFile != drillImagesDir.canonicalFile
                    if (isInsideDir && f.exists() && f.isFile) {
                        f.delete()
                    }
                }
            }
        }
    }

    suspend fun insertDrillNote(note: DrillNote): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val prev = _drillNotes.value.find { it.id == note.id }
            val current = _drillNotes.value.filter { it.id != note.id } + note
            val sorted = sortDrillNotes(current)
            val saved = store.writeList(drillNotesFile, sorted)
            if (saved) {
                _drillNotes.value = sorted
                if (prev != null) {
                    val removed = prev.imageUris.filter { it !in note.imageUris }
                    deleteUnusedDrillImageFiles(removed, sorted)
                }
            }
            saved
        }
    }

    suspend fun deleteDrillNote(noteId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val removedNote = _drillNotes.value.find { it.id == noteId } ?: return@withLock
            val current = _drillNotes.value.filter { it.id != noteId }
            if (store.writeList(drillNotesFile, current)) {
                _drillNotes.value = current
                deleteUnusedDrillImageFiles(removedNote.imageUris, current)
            }
        }
    }

    suspend fun toggleDrillFavorite(noteId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            val current = _drillNotes.value.map {
                if (it.id == noteId) it.copy(isFavorite = !it.isFavorite) else it
            }
            val sorted = sortDrillNotes(current)
            _drillNotes.value = sorted
            store.writeList(drillNotesFile, sorted)
        }
    }

    suspend fun removeDivisionReference(divisionId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            var changed = false
            val updated = _practicePlans.value.map { pp ->
                if (divisionId in pp.divisionIds) {
                    changed = true
                    pp.copy(divisionIds = pp.divisionIds.filterNot { it == divisionId })
                } else pp
            }
            if (changed) {
                _practicePlans.value = updated
                store.writeList(practicePlansFile, updated)
            }
        }
    }

    suspend fun removeSeasonReference(seasonId: Long) = withContext(ioDispatcher) {
        mutex.withLock {
            var changed = false
            val updated = _practicePlans.value.map { pp ->
                if (pp.seasonId == seasonId) {
                    changed = true
                    pp.copy(seasonId = null)
                } else pp
            }
            if (changed && store.writeList(practicePlansFile, updated)) {
                _practicePlans.value = updated
            }
        }
    }

    suspend fun replacePracticeFromBackup(
        practicePlans: List<PracticePlan>,
        practicePresets: List<PracticePreset>,
        rotationStationTemplates: List<RotationStationTemplate>
    ): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val prevPlans = _practicePlans.value
            val prevPresets = _practicePresets.value
            val prevTemplates = _rotationStationTemplates.value
            val ok = store.writeList(practicePlansFile, practicePlans) &&
                store.writeList(practicePresetsFile, practicePresets) &&
                store.writeList(rotationStationTemplatesFile, rotationStationTemplates)
            if (ok) {
                _practicePlans.value = practicePlans
                _practicePresets.value = practicePresets
                _rotationStationTemplates.value = rotationStationTemplates
            } else {
                store.writeList(practicePlansFile, prevPlans)
                store.writeList(practicePresetsFile, prevPresets)
                store.writeList(rotationStationTemplatesFile, prevTemplates)
            }
            ok
        }
    }

    suspend fun replaceDrillNotesFromBackup(drillNotes: List<DrillNote>): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            val ok = store.writeList(drillNotesFile, drillNotes)
            if (ok) {
                _drillNotes.value = drillNotes
            }
            ok
        }
    }

    private fun sortDrillNotes(notes: List<DrillNote>): List<DrillNote> {
        return notes.sortedWith(
            compareByDescending<DrillNote> { it.isFavorite }.thenByDescending { it.createdAt }
        )
    }

    private fun insertDefaultRotationStationTemplates() {
        val defaults = buildDefaultRotationStationTemplates()
        _rotationStationTemplates.value = defaults
        store.writeList(rotationStationTemplatesFile, defaults)
    }

    private fun insertDefaultPracticePresets() {
        val defaults = buildDefaultPracticePresets()
        _practicePresets.value = defaults
        store.writeList(practicePresetsFile, defaults)
    }

    private fun migrateDefaultDrillNotesIfNeeded() {
        val currentVersion = try {
            if (drillNotesSeedVersionFile.exists()) {
                drillNotesSeedVersionFile.readText().trim().toIntOrNull() ?: 0
            } else 0
        } catch (_: Exception) {
            0
        }
        val currentNotes = _drillNotes.value
        if (currentNotes.isEmpty()) {
            val seeded = sortDrillNotes(DefaultDrillNotes.all())
            _drillNotes.value = seeded
            store.writeList(drillNotesFile, seeded)
            try {
                store.writeTextAtomically(drillNotesSeedVersionFile, DefaultDrillNotes.SEED_VERSION.toString())
            } catch (_: Exception) {
            }
            return
        }
        if (currentVersion < DefaultDrillNotes.SEED_VERSION) {
            val existingIds = currentNotes.map { it.id }.toSet()
            val existingTitles = currentNotes.map { it.title.trim() }.toSet()
            val toAdd = DefaultDrillNotes.all().filter { note ->
                note.id !in existingIds && note.title.trim() !in existingTitles
            }
            if (toAdd.isNotEmpty()) {
                val merged = sortDrillNotes(currentNotes + toAdd)
                _drillNotes.value = merged
                store.writeList(drillNotesFile, merged)
            }
            try {
                store.writeTextAtomically(drillNotesSeedVersionFile, DefaultDrillNotes.SEED_VERSION.toString())
            } catch (_: Exception) {
            }
        }
    }

    private fun migratePracticeDefaultsIfNeeded() {
        val currentVersion = migrationStore.getVersion()
        val targetVersion = 4
        if (currentVersion >= targetVersion) return

        // v3未適用端末のみ、定番メニューの旧デフォルトをスリム版へ整理（ユーザー独自カスタムは保持）
        if (currentVersion < 3) {
            val legacyDefaultPresetTitles = setOf(
                "W-UP・体操", "キャッチボール", "トス＆ペッパー", "内野・外野別ノック",
                "シートノック", "打撃・走塁ローテーション", "守備・走塁ローテーション", "3班ローテーション",
                "シートバッティング", "紅白戦・2班分け", "給水・小休憩", "給水・熱中症対策休憩",
                "軽食・モグモグ休憩", "昼食・休憩", "練習試合", "クールダウン・整備"
            )
            val newDefaults = buildDefaultPracticePresets()
            val newDefaultTitles = newDefaults.map { it.title }.toSet()
            val customPresets = _practicePresets.value.filter {
                it.title !in legacyDefaultPresetTitles && it.title !in newDefaultTitles
            }
            var nextPresetId = (newDefaults.maxOfOrNull { it.id } ?: 0L) + 1L
            val mergedPresets = newDefaults + customPresets.map { it.copy(id = nextPresetId++) }
            _practicePresets.value = mergedPresets
            store.writeList(practicePresetsFile, mergedPresets)
        }

        // v4: ローテーション用ステーションテンプレートから単体・パート練習および旧デフォルトを除外し、純粋なローテーション種目11件へ整理（ユーザー独自カスタムは保持）
        val legacyAndNonRotationTemplateTitles = setOf(
            "トスバッティング", "ティースタンド打撃", "ロングティー", "バント練習",
            "素振り・体幹トレーニング", "内野ゴロノック", "外野フライ捕球", "ボール回し・中継プレー",
            "捕球姿勢・ハンドリング", "キャッチボール応用", "ベースランニング・リード",
            "内野ノック（三・遊→一塁）", "内野クロス・外野ノック", "手ノック（二・遊・三⇒一塁）",
            "連続・応用ノック", "ロングT（テニス/J球/ソフト）", "フリーバッティング（3球勝負等）",
            "特打・U2置T・Tボール打撃", "バント駆け抜け・帰塁・助走", "ケース走塁 / 内野連携走塁",
            "投手練習・立ち投げ", "捕手練習（ブロッキング等）", "内野パート・投内連携",
            "外野パート", "U2基礎MIX / 課題別パート"
        )
        val newDefaultTemplates = buildDefaultRotationStationTemplates()
        val newDefaultTemplateTitles = newDefaultTemplates.map { it.title }.toSet()
        val customTemplates = _rotationStationTemplates.value.filter {
            it.title !in legacyAndNonRotationTemplateTitles && it.title !in newDefaultTemplateTitles
        }
        var nextTemplateId = (newDefaultTemplates.maxOfOrNull { it.id } ?: 0L) + 1L
        val mergedTemplates = newDefaultTemplates + customTemplates.map { it.copy(id = nextTemplateId++) }
        _rotationStationTemplates.value = mergedTemplates
        store.writeList(rotationStationTemplatesFile, mergedTemplates)

        migrationStore.setVersion(targetVersion)
    }

    private fun buildDefaultRotationStationTemplates(): List<RotationStationTemplate> = listOf(
        // 守備ローテーション・MIX用テンプレート
        RotationStationTemplate(1L, "ゴロ基礎・捕球基礎", "守備", "内野・空きスペース", "狙い：基本姿勢の確立、捕球時のハンドリング習得"),
        RotationStationTemplate(2L, "自分でショーバン", "守備", "内野・空きスペース", "狙い：バウンドのリズムでショートバウンド捕球"),
        RotationStationTemplate(3L, "イージーノック", "守備", "内野", "三・遊2ヶ所→一塁（1バウンド送球徹底）等。狙い：実打への対応、1歩目の判断力、前で捕りすぐ動く"),
        RotationStationTemplate(4L, "フライ練習（ペッパー/J球/穴あき）", "守備", "外野・内野", "通常ペッパー1周後トライアングルゾーンへ移行等。狙い：空間認識能力、1歩目の判断、落下点へ素早く入り声掛け徹底"),
        RotationStationTemplate(5L, "外野ノック（打球判断・カット）", "守備", "外野", "狙い：打球判断（前or後・ノーバンor1バウンド）、カットまでの正確な送球"),
        // 攻撃（打撃）ローテーション・MIX用テンプレート
        RotationStationTemplate(6L, "バッティング（穴あき/プラ下投げ）", "攻撃", "一塁側・ネット", "1〜2ヶ所実施。狙い：タイミングを取って自分のフォームで強く振る、バットコントロール・芯で捉える正確性"),
        RotationStationTemplate(7L, "バッティング（テニス：上/下投げ）", "攻撃", "外野・ネット", "上投げ、または下投げ/上投げ（2ヶ所）。狙い：タイミングを合わせて強振（空振りOK・遠くへ飛ばす）、ミートの瞬間を見る対応力"),
        RotationStationTemplate(8L, "バッティング（ソフト/ソフト置きT）", "攻撃", "三塁側・ネット", "狙い：重たい球を遠くに飛ばす、強いスイングで振り抜く、ショートの頭狙い・三塁線にグリップを出す"),
        RotationStationTemplate(9L, "置きT（J球）", "攻撃", "ネット前", "狙い：スイング軌道や体重移動、確実に芯で捉える感覚、センター方向へライナー"),
        RotationStationTemplate(10L, "J号球上投げ（10球制）", "攻撃", "本塁・ネット", "狙い：実戦的な打撃、強い打球・方向・飛距離の習得"),
        // 走塁ローテーション・MIX用テンプレート
        RotationStationTemplate(11L, "走塁練習・走塁基礎", "走塁", "各塁", "バント駆け抜け、オーバーラン、リード・バック・スタート、一塁牽制・ヘッスラ帰塁、助走、第二リード・盗塁。狙い：次の塁を狙う姿勢の習得")
    )

    private fun buildDefaultPracticePresets(): List<PracticePreset> = listOf(
        // 1. 基本ルーティン
        PracticePreset(1L, "集合・ミーティング・W-up", "+ 集合・MTG・W-up (20分)", 20, "全体", notes = "MG/MT/MTG、ウォーミングアップ、リズムトレーニング。狙い：練習前の意識統一・身体づくり"),
        PracticePreset(2L, "キャッチボール（CB）", "+ キャッチボール (15分)", 15, "全体", notes = "通常キャッチボール。狙い：送球・捕球の基本確認"),
        PracticePreset(3L, "ボール回し（BM）", "+ ボール回し (10分)", 10, "守備", notes = "塁間ボール回し。狙い：正確な送球・捕球リズムの習得"),
        PracticePreset(4L, "片付け・C-down", "+ 片付け・C-down (15分)", 15, "全体", notes = "クールダウン・解散。狙い：疲労回復・道具管理"),
        // 2. ローテーション（1つに集約：各ステーションはテンプレから選択）
        PracticePreset(5L, "ローテーション練習（基礎・MIX）", "🔄 ローテーション (10分×3)", 10, "守備・攻撃", PracticeItemType.ROTATION, 3, 2, notes = "3〜4ヶ所で守備・打撃・走塁を組み合わせて実施（各箇所は攻撃・守備テンプレから選択）"),
        // 3. 単体守備・ノック
        PracticePreset(6L, "シートノック", "🛡️ シートノック (25分)", 25, "守備", notes = "通常シートノック、内野シートノック（ランナー付）。狙い：振り逃げ・ベースカバー・フライ処理など実戦守備の確認"),
        PracticePreset(7L, "ケースノック", "🛡️ ケースノック (25分)", 25, "守備", notes = "ランナー付ケース想定。狙い：状況判断、セカンド牽制のサイン確認など"),
        PracticePreset(8L, "内外野ノック / 外野ノック", "🛡️ 内外野ノック (20分)", 20, "守備", notes = "2ヶ所・内野クロス等。狙い：打球判断（前or後・ノーバンor1バウンド）、カットまでの正確な送球"),
        PracticePreset(9L, "手ノック / 複数箇所ノック", "🛡️ 手・複数箇所ノック (15分)", 15, "守備", notes = "三・遊⇒一塁、2〜3ヶ所ノック。狙い：捕球から送球までの反復数確保"),
        PracticePreset(10L, "連続・応用ノック", "🛡️ 連続・応用ノック (15分)", 15, "守備", notes = "アメリカン・ぐるぐる・ランダムノック。狙い：フットワーク・持久力・反応速度の向上"),
        // 4. 単体打撃
        PracticePreset(11L, "ロングT", "⚔️ ロングT (20分)", 20, "攻撃", notes = "テニス・J球・ソフト（3ヶ所等 ※合間に投手立ち投げ・捕手練習並行）。狙い：飛距離アップ・強いスイングの反復"),
        PracticePreset(12L, "フリーバッティング", "⚔️ フリー打撃 (30分)", 30, "攻撃", notes = "2ヶ所フリーB、ストライク3球勝負。狙い：実戦に近い球筋での打撃対応"),
        // 5. 単体走塁
        PracticePreset(13L, "走塁・ケース走塁", "🏃 走塁・ケース走塁 (20分)", 20, "守備・走塁", notes = "スライディング、1・3塁/2・3塁/前進守備ケース。狙い：リード・Go/Not Go判断・フライライナーバック"),
        PracticePreset(14L, "ベーラン / ベーランリレー", "🏃 ベーラン・リレー (10分)", 10, "走塁", notes = "通常ベースランニング、リレー形式。狙い：走力強化・ベースワークの習得"),
        // 6. パート練習
        PracticePreset(15L, "パート練習（投・捕・内・外）", "🎯 パート練習 (20分)", 20, "パート", notes = "投手立ち投げ・捕手ブロッキング・内野投内連携・外野パート・U2基礎MIX/課題別パート"),
        // 7. 実戦形式
        PracticePreset(16L, "シートバッティング（シーバ）", "⚔️ シート打撃 (40分)", 40, "守備・攻撃・試合", notes = "通常・紅白戦・5球制・ローテーション形式（投1・打1・ネクスト1・トス/素振り3・守6）"),
        PracticePreset(17L, "紅白戦・ミニゲーム", "👥 紅白戦・ミニゲーム (60分)", 60, "試合", PracticeItemType.TWO_TEAM, 1, 0, notes = "通常・トス/T/プラボール紅白戦、ポイント制、U5ミニゲーム"),
        PracticePreset(18L, "練習試合", "🏆 練習試合 (120分)", 120, "試合"),
        // 8. 休憩
        PracticePreset(19L, "給水・小休憩", "☕ 給水 (5分)", 5, "休憩"),
        PracticePreset(20L, "給水・熱中症対策休憩", "🥤 給水タイム (10分)", 10, "休憩"),
        PracticePreset(21L, "軽食・モグモグ休憩", "🍉 軽食 (15分)", 15, "休憩"),
        PracticePreset(22L, "昼食・休憩", "🍱 昼食 (60分)", 60, "休憩")
    )
}
