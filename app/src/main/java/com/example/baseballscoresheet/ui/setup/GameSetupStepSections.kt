package com.example.baseballscoresheet.ui.setup

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import com.example.baseballscoresheet.ui.icons.outlined.CameraAlt
import com.example.baseballscoresheet.ui.icons.outlined.History
import com.example.baseballscoresheet.ui.icons.outlined.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.baseballscoresheet.data.GameLineup
import com.example.baseballscoresheet.data.GameSetupRuleState
import com.example.baseballscoresheet.data.Player
import com.example.baseballscoresheet.data.Team
import com.example.baseballscoresheet.data.TeamDivision
import com.example.baseballscoresheet.data.TournamentRuleLogic
import com.example.baseballscoresheet.theme.AppSpacing
import com.example.baseballscoresheet.ui.components.AppInputFieldShape
import com.example.baseballscoresheet.ui.components.DateInputField
import com.example.baseballscoresheet.ui.components.DivisionSingleSelectRow
import com.example.baseballscoresheet.ui.components.FlatSectionCard
import com.example.baseballscoresheet.ui.components.LocationNameField
import com.example.baseballscoresheet.ui.components.NeutralTag
import com.example.baseballscoresheet.ui.components.OpponentTeamField
import com.example.baseballscoresheet.ui.components.TimeInputField
import com.example.baseballscoresheet.ui.components.TournamentNameField
import com.example.baseballscoresheet.ui.toPositionJapanese

@Composable
internal fun GameSetupStep1BasicContent(
    formatType: Int,
    onFormatTypeChange: (Int) -> Unit,
    myTeamDivisions: List<TeamDivision>,
    selectedDivisionId: Long?,
    onSelectDivision: (Long?) -> Unit,
    tournamentName: String,
    onTournamentNameChange: (String) -> Unit,
    tournamentSuggestions: List<String>,
    currentRuleState: GameSetupRuleState,
    appliedTournamentRuleName: String?,
    rulesExpanded: Boolean,
    onToggleRulesExpanded: () -> Unit,
    onRuleStateChange: (GameSetupRuleState) -> Unit,
    gameDate: String,
    onGameDateChange: (String) -> Unit,
    startTime: String,
    onStartTimeChange: (String) -> Unit,
    optionalDetailsExpanded: Boolean,
    onToggleOptionalDetails: () -> Unit,
    location: String,
    onLocationChange: (String) -> Unit,
    locationSuggestions: List<String>,
    memo: String,
    onMemoChange: (String) -> Unit,
    memoSuggestions: List<String>,
    memoExpanded: Boolean,
    onMemoExpandedChange: (Boolean) -> Unit,
    selectableTeams: List<Team>,
    myTeamId: Long?,
    visitorTeamName: String,
    visitorTeamAbbr: String,
    visitorTeamId: Long?,
    onVisitorNameChange: (String) -> Unit,
    onVisitorAbbrChange: (String) -> Unit,
    onSelectVisitorTeam: (Team) -> Unit,
    homeTeamName: String,
    homeTeamAbbr: String,
    homeTeamId: Long?,
    onHomeNameChange: (String) -> Unit,
    onHomeAbbrChange: (String) -> Unit,
    onSelectHomeTeam: (Team) -> Unit,
    onSwapTeams: () -> Unit
) {
    // ── 1. 試合・大会基本情報カード ──
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Text(
                text = "試合・大会",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                FilterChip(
                    selected = formatType == 0,
                    onClick = { onFormatTypeChange(0) },
                    label = { Text("通常(9人)", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = formatType == 1,
                    onClick = { onFormatTypeChange(1) },
                    label = { Text("Tボール(10人)", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = formatType == 2,
                    onClick = { onFormatTypeChange(2) },
                    label = { Text("トスボール(10人)", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                )
            }

            if (myTeamDivisions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    Text(
                        text = "部門・クラス（自チーム）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DivisionSingleSelectRow(
                        divisions = myTeamDivisions,
                        selectedDivisionId = selectedDivisionId,
                        onSelect = onSelectDivision
                    )
                }
            }

            TournamentNameField(
                value = tournamentName,
                onValueChange = onTournamentNameChange,
                suggestions = tournamentSuggestions,
                label = "大会名（任意・ルール自動反映）",
                placeholder = "例: 春季大会 1回戦、練習試合"
            )

            GameSetupRulesSection(
                ruleState = currentRuleState,
                appliedTournamentRuleName = appliedTournamentRuleName,
                expanded = rulesExpanded,
                onToggleExpanded = onToggleRulesExpanded,
                onRuleStateChange = onRuleStateChange
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                DateInputField(
                    value = gameDate,
                    onValueChange = onGameDateChange,
                    label = "試合日",
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
                TimeInputField(
                    value = startTime,
                    onValueChange = onStartTimeChange,
                    label = "開始時刻",
                    onClear = { onStartTimeChange("") },
                    compact = true,
                    modifier = Modifier.weight(1f)
                )
            }

            GameSetupOptionalLocationMemoSection(
                expanded = optionalDetailsExpanded,
                onToggle = onToggleOptionalDetails,
                location = location,
                onLocationChange = onLocationChange,
                locationSuggestions = locationSuggestions,
                memo = memo,
                onMemoChange = onMemoChange,
                memoSuggestions = memoSuggestions,
                memoExpanded = memoExpanded,
                onMemoExpandedChange = onMemoExpandedChange
            )
        }
    }

    // ── 2. 対戦チーム・先攻/後攻カード ──
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "対戦チーム",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedButton(
                    onClick = onSwapTeams,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text(
                        text = "先攻/後攻を入れ替え",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            OpponentTeamField(
                label = "先攻 (ビジター) チーム名",
                placeholder = "未入力なら「先攻チーム」",
                value = visitorTeamName,
                onValueChange = onVisitorNameChange,
                teams = selectableTeams.filter { it.id != homeTeamId },
                onSelectTeam = onSelectVisitorTeam
            )
            if (visitorTeamId != myTeamId) {
                OutlinedTextField(
                    value = visitorTeamAbbr,
                    onValueChange = onVisitorAbbrChange,
                    label = { Text("先攻チーム 短縮名（任意・スコアボード用）") },
                    placeholder = { Text("未入力時は先頭3文字") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OpponentTeamField(
                label = "後攻 (ホーム) チーム名",
                placeholder = "未入力なら「後攻チーム」",
                value = homeTeamName,
                onValueChange = onHomeNameChange,
                teams = selectableTeams.filter { it.id != visitorTeamId },
                onSelectTeam = onSelectHomeTeam
            )
            if (homeTeamId != myTeamId) {
                OutlinedTextField(
                    value = homeTeamAbbr,
                    onValueChange = onHomeAbbrChange,
                    label = { Text("後攻チーム 短縮名（任意・スコアボード用）") },
                    placeholder = { Text("未入力時は先頭3文字") },
                    singleLine = true,
                    shape = AppInputFieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "スタメン未設定のまま「仮で即開始」しても自動で仮オーダーを作成します。試合中でも打者・投手をタップして名前や背番号を追記できます。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(AppSpacing.md)
        )
    }
}

@Composable
internal fun GameSetupStep2MyTeamContent(
    sideLabel: String,
    teamName: String,
    lineup: List<GameLineup>,
    allPlayers: List<Player>,
    onOpenSourcePicker: () -> Unit,
    onOcrImport: () -> Unit,
    onOpenSimulator: () -> Unit,
    onCreateTempOrder: () -> Unit,
    onOpenPlayerManager: () -> Unit
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$sideLabel：$teamName",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                NeutralTag(
                    text = if (lineup.isNotEmpty()) "${lineup.size}名設定済" else "未設定",
                    accent = lineup.isNotEmpty()
                )
            }

            // 3本柱のスタメン作成方法
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                SetupPillarButton(
                    icon = Icons.Outlined.History,
                    label = "過去・プラン",
                    onClick = onOpenSourcePicker,
                    modifier = Modifier.weight(1f)
                )
                SetupPillarButton(
                    icon = Icons.Outlined.CameraAlt,
                    label = "写真OCR",
                    onClick = onOcrImport,
                    modifier = Modifier.weight(1f)
                )
                SetupPillarButton(
                    icon = Icons.Outlined.Edit,
                    label = "手動編集",
                    onClick = onOpenSimulator,
                    modifier = Modifier.weight(1f)
                )
            }

            // 既存の補助操作（仮オーダー作成・選手登録・助っ人編集）を維持
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                TextButton(
                    onClick = onCreateTempOrder,
                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("仮オーダー作成", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = onOpenPlayerManager,
                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("選手登録", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
                if (lineup.isNotEmpty()) {
                    TextButton(
                        onClick = onOpenSimulator,
                        contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Text("助っ人編集", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                }
            }

            LineupPreviewSection(
                teamName = teamName,
                lineup = lineup,
                allPlayers = allPlayers
            )
        }
    }
}

@Composable
internal fun GameSetupStep3OpponentAndStartContent(
    opponentSideLabel: String,
    opponentTeamName: String,
    opponentLineup: List<GameLineup>,
    allPlayers: List<Player>,
    opponentOrderMode: Int,
    onOpponentOrderModeChange: (Int) -> Unit,
    onCreateOpponentTempOrder: () -> Unit,
    onOpponentOcrImport: () -> Unit,
    onOpponentOpenSimulator: () -> Unit,
    onOpponentLoadFromPastGame: () -> Unit,
    onOpponentOpenPlayerManager: () -> Unit,
    hasFastTranscribe: Boolean,
    useFastTranscribeMode: Boolean,
    onUseFastTranscribeModeChange: (Boolean) -> Unit,
    // 最終確認サマリー用
    gameDate: String,
    startTime: String,
    tournamentName: String,
    ruleState: GameSetupRuleState,
    visitorTeamName: String,
    homeTeamName: String,
    visitorLineupCount: Int,
    homeLineupCount: Int
) {
    FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$opponentSideLabel：$opponentTeamName のオーダー",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(AppSpacing.sm))
                NeutralTag(
                    text = if (opponentLineup.isNotEmpty()) "${opponentLineup.size}名設定済" else "仮オーダー推奨",
                    accent = opponentLineup.isNotEmpty()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                OrderModeOptionCard(
                    selected = opponentOrderMode == 0,
                    title = "仮オーダーで即スタート（試合中に変更可）",
                    subtitle = "未設定時は自動で「${opponentTeamName.take(4)}#1〜」を生成します",
                    badge = "おすすめ",
                    onClick = {
                        onOpponentOrderModeChange(0)
                    }
                )
                OrderModeOptionCard(
                    selected = opponentOrderMode == 1,
                    title = "写真OCRで読み取る",
                    subtitle = "相手オーダー表の写真から打順・守備位置を取り込みます",
                    onClick = {
                        onOpponentOrderModeChange(1)
                        onOpponentOcrImport()
                    }
                )
                OrderModeOptionCard(
                    selected = opponentOrderMode == 2,
                    title = "手動入力で設定する",
                    subtitle = "スタメン編集画面で打順・守備位置を直接設定します",
                    onClick = {
                        onOpponentOrderModeChange(2)
                        onOpponentOpenSimulator()
                    }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                TextButton(
                    onClick = onOpponentLoadFromPastGame,
                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("過去試合から読込", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = onCreateOpponentTempOrder,
                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("仮オーダー作成", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = onOpponentOpenPlayerManager,
                    contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("選手登録", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
            }

            if (opponentLineup.isNotEmpty()) {
                LineupPreviewSection(
                    teamName = opponentTeamName,
                    lineup = opponentLineup,
                    allPlayers = allPlayers
                )
            }
        }
    }

    if (hasFastTranscribe) {
        FlatSectionCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                Text(
                    text = "記録モード",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    FilterChip(
                        selected = !useFastTranscribeMode,
                        onClick = { onUseFastTranscribeModeChange(false) },
                        label = { Text("リアルタイム入力", maxLines = 1, softWrap = false) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = useFastTranscribeMode,
                        onClick = { onUseFastTranscribeModeChange(true) },
                        label = { Text("紙スコア高速転記", maxLines = 1, softWrap = false) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // 最終確認サマリーカード
    FlatSectionCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Text(
                text = "最終確認",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            SummaryRow("日時", listOf(gameDate, startTime).filter { it.isNotBlank() }.joinToString(" "))
            SummaryRow("対戦", "${visitorTeamName.ifBlank { "先攻チーム" }} vs ${homeTeamName.ifBlank { "後攻チーム" }}")
            if (tournamentName.isNotBlank()) {
                SummaryRow("大会", tournamentName)
            }
            SummaryRow("ルール", TournamentRuleLogic.formatRuleSummary(ruleState))
            SummaryRow(
                "オーダー",
                "先攻 ${if (visitorLineupCount > 0) "${visitorLineupCount}名" else "仮オーダー"} / 後攻 ${if (homeLineupCount > 0) "${homeLineupCount}名" else "仮オーダー"}"
            )
        }
    }
}

@Composable
private fun SetupPillarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 68.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppSpacing.xs, vertical = AppSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.size(AppSpacing.xs))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OrderModeOptionCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    badge: String? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(AppSpacing.md),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Icon(
                imageVector = if (selected) {
                    Icons.Outlined.CheckCircle
                } else {
                    Icons.Outlined.Add
                },
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badge != null) {
                        NeutralTag(text = badge, accent = true)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun LineupPreviewSection(
    teamName: String,
    lineup: List<GameLineup>,
    allPlayers: List<Player>
) {
    if (lineup.isNotEmpty()) {
        val defenseCount = lineup.count { it.position.isNotBlank() && it.position != "控え" }
        val batterCount = lineup.count { !it.isDefenseOnly && it.battingOrder > 0 }
        val guestCount = lineup.count { it.isDefenseOnly || !it.guestDisplayName.isNullOrBlank() }
        Text(
            text = "守備登録 ${defenseCount}名 / 打席あり ${batterCount}名 / うち助っ人 ${guestCount}名",
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (lineup.isEmpty()) {
        Text(
            text = "このまま開始すると「${teamName.take(4)}#1〜」の仮オーダーが自動生成され、試合中に打席で名前・背番号を上書きできます。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(12.dp))
        ) {
            lineup.forEachIndexed { index, item ->
                val player = allPlayers.find { it.id == item.playerId }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (item.isDefenseOnly || item.battingOrder <= 0) "—" else "${item.battingOrder}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Text(
                        text = item.position.toPositionJapanese(),
                        modifier = Modifier.width(64.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.guestDisplayName?.takeIf { it.isNotBlank() }
                            ?: player?.name
                            ?: if (item.isDefenseOnly) "助っ人守備" else "仮選手#${item.battingOrder}",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "#${player?.uniformNumberDisplay ?: "-"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (index < lineup.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun GameSetupOptionalLocationMemoSection(
    expanded: Boolean,
    onToggle: () -> Unit,
    location: String,
    onLocationChange: (String) -> Unit,
    locationSuggestions: List<String>,
    memo: String,
    onMemoChange: (String) -> Unit,
    memoSuggestions: List<String>,
    memoExpanded: Boolean,
    onMemoExpandedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(vertical = AppSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "球場・メモ（任意）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!expanded) {
                val summary = listOf(location, memo)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ・ ")
                if (summary.isNotEmpty()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Icon(
            imageVector = if (expanded) {
                Icons.Outlined.KeyboardArrowUp
            } else {
                Icons.Outlined.KeyboardArrowDown
            },
            contentDescription = if (expanded) "閉じる" else "開く",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (expanded) {
        LocationNameField(
            value = location,
            onValueChange = onLocationChange,
            suggestions = locationSuggestions,
            label = "球場・場所（任意）",
            placeholder = "例: 中央小学校、市民球場"
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = memo,
                onValueChange = {
                    onMemoChange(it)
                    onMemoExpandedChange(true)
                },
                label = { Text("メモ（任意）") },
                shape = AppInputFieldShape,
                modifier = Modifier.fillMaxWidth()
            )
            if (memoSuggestions.isNotEmpty() && memoExpanded) {
                val filtered = memoSuggestions.filter { it.contains(memo, ignoreCase = true) }
                if (filtered.isNotEmpty()) {
                    androidx.compose.material3.DropdownMenu(
                        expanded = memoExpanded,
                        onDismissRequest = { onMemoExpandedChange(false) },
                        properties = androidx.compose.ui.window.PopupProperties(focusable = false)
                    ) {
                        filtered.forEach { sug ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(sug) },
                                onClick = {
                                    onMemoChange(sug)
                                    onMemoExpandedChange(false)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

