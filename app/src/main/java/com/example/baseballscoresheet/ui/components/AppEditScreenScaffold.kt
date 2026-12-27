package com.example.baseballscoresheet.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp

/**
 * 編集・登録画面向けの共通骨格。
 * - `isLoading` 中はフォーム本体を描画せずローディング表示にする。
 * - `isLoading` 中は `hasUnsavedChanges` を無効化し、読み込み完了前の誤った破棄確認ダイアログを防ぐ。
 * - システム「戻る」と `TopAppBar` の戻るボタンを同じハンドリングに統一する。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppEditScreenScaffold(
    title: String,
    isLoading: Boolean,
    hasUnsavedChanges: Boolean,
    onBack: () -> Unit,
    onRequestDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = ResponsiveMaxWidth.Form,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    val effectiveHasUnsavedChanges = !isLoading && hasUnsavedChanges
    BackHandler(enabled = effectiveHasUnsavedChanges) {
        onRequestDiscard()
    }
    val handleBack: () -> Unit = {
        if (effectiveHasUnsavedChanges) {
            onRequestDiscard()
        } else {
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "戻る"
                        )
                    }
                },
                actions = actions
            )
        },
        modifier = modifier
    ) { innerPadding ->
        ResponsiveContentContainer(
            maxWidth = maxWidth,
            modifier = Modifier.padding(innerPadding)
        ) {
            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    content = content
                )
            }
        }
    }
}
