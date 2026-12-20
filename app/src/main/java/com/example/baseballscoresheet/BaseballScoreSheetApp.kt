package com.example.baseballscoresheet

import android.app.Application
import com.example.baseballscoresheet.data.DefaultDataRepository

/**
 * プロセス単位で単一の DefaultDataRepository を保持する Application クラス。
 * 画面回転や Activity 再生成のたびにリポジトリが再生成されて
 * 初回ロード完了前の空 StateFlow で既存 JSON が上書きされるリスクを防ぐ。
 */
class BaseballScoreSheetApp : Application() {
    val repository: DefaultDataRepository by lazy {
        DefaultDataRepository(applicationContext)
    }
}
