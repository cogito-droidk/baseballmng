package com.example.baseballscoresheet.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.baseballscoresheet.data.SeasonLogic
import com.example.baseballscoresheet.data.TeamSeason
import com.example.baseballscoresheet.theme.AppSpacing

/**
 * 年度一覧をフィルタ表示用（現在年度先頭 → 年度降順 → 作成日時降順）に並べる。
 */
fun List<TeamSeason>.sortedForFilter(): List<TeamSeason> =
    sortedWith(
        compareByDescending<TeamSeason> { it.isCurrent }
            .thenByDescending { it.fiscalYear ?: Int.MIN_VALUE }
            .thenByDescending { it.createdAt }
    )

/**
 * 選択中の年度IDでリストを絞り込む。
 * - selectedSeasonId == null は全年度。
 * - selectedSeason に開始年月・終了年月が明示設定されており dateSelector が指定されている場合、
 *   seasonId 一致に加えて、日付が選択中年度の startDate..endDate 範囲内の既存データ
 *   （seasonId 未設定または旧年度のままのデータ）もフィルタに含める。
 * - 開始・終了年月が未設定の年度は従来通り seasonId 一致（＋現在年度選択時は seasonId == null を含める）。
 */
fun <T> List<T>.filterBySeason(
    selectedSeasonId: Long?,
    currentSeasonId: Long?,
    selectedSeason: TeamSeason? = null,
    dateSelector: ((T) -> String?)? = null,
    seasonIdSelector: (T) -> Long?
): List<T> {
    if (selectedSeasonId == null) return this
    val targetSeason = selectedSeason?.takeIf { it.id == selectedSeasonId }
    val explicitBounds = targetSeason
        ?.takeIf { SeasonLogic.hasExplicitPeriod(it) }
        ?.let { SeasonLogic.resolveExplicitDateBounds(it) }

    return filter { item ->
        val itemSeasonId = seasonIdSelector(item)
        if (itemSeasonId == selectedSeasonId) return@filter true
        if (explicitBounds != null && dateSelector != null) {
            val itemDate = dateSelector(item)
            if (SeasonLogic.normalizeDateOrNull(itemDate) != null) {
                return@filter SeasonLogic.isDateInBounds(itemDate, explicitBounds.first, explicitBounds.second)
            }
        }
        itemSeasonId == null && selectedSeasonId == currentSeasonId
    }
}

/**
 * スタメン検討一覧・練習メニュー一覧などで横断利用する共通の年度フィルタバー。
 */
@Composable
fun SeasonFilterBar(
    seasons: List<TeamSeason>,
    selectedSeasonId: Long?,
    onSeasonSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (seasons.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = AppSpacing.lg, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        seasons.forEach { season ->
            val label = if (season.isCurrent) "${season.name}（今年度）" else season.name
            FilterChip(
                selected = selectedSeasonId == season.id,
                onClick = { onSeasonSelected(season.id) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                modifier = Modifier.height(30.dp)
            )
        }
        FilterChip(
            selected = selectedSeasonId == null,
            onClick = { onSeasonSelected(null) },
            label = { Text("全年度", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
            modifier = Modifier.height(30.dp)
        )
    }
}
