package com.example.baseballscoresheet.ui.score

import com.example.baseballscoresheet.ui.components.TermHelpTab

/**
 * スコア入力トレーニング用のミニ疑似試合データ（全5試合・各6〜8プレー）。
 * 1〜2イニング凝縮構成で、早稲田式表記は SCOREBOOK_NOTATION.md に準拠する。
 * - 打球の野手間: 中点 `・`（例: `7・8`）
 * - 送球経路: ハイフン `-`（例: `6-4-3`）
 */
object ScoreTrainingGames {

    val allScenarios: List<TrainingScenario> = listOf(
        scenario1Basics(),
        scenario2AdvanceAndScore(),
        scenario3DefenseAndErrors(),
        scenario4AdvancedPlays(),
        scenario5FinalComeback()
    )

    fun findById(id: String): TrainingScenario =
        allScenarios.firstOrNull { it.id == id } ?: allScenarios.first()

    /** 第1試合: 基本操作編（6プレー） */
    private fun scenario1Basics(): TrainingScenario {
        val initial = TrainingGameState(
            inning = 1,
            isTop = true,
            outs = 0,
            balls = 1,
            strikes = 2,
            visitorTeamName = "イーグルス",
            homeTeamName = "スターズ",
            visitorScore = 0,
            homeScore = 0,
            runners = TrainingRunnerState(),
            currentBatter = "1番 佐藤",
            currentPitcher = "田中",
            pitcherPitchCount = 3,
            lastSummary = "1回表・無死走者なし"
        )
        return TrainingScenario(
            id = "training_01_basics",
            number = 1,
            title = "基本操作編",
            theme = "三振・四球・単打・ゴロ・盗塁・フライ",
            difficultyLabel = "初級",
            estimatedMinutes = 2,
            initialState = initial,
            plays = listOf(
                TrainingScenarioPlay(
                    playNumber = 1,
                    commentary = "1回表 無死、カウント1-2。高めの直球にバットが空を切った！空振り三振を記録しましょう。",
                    batterLabel = "1番 佐藤",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.PITCH,
                        acceptedDetails = setOf("空振り三振", "三振"),
                        primaryDetail = "空振り三振",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "000",
                        notation = "SO",
                        explanation = "2ストライクからの空振りは SO（空振り三振）。1アウトです。",
                        hint = "「ストライク(三振)」ボタン（または下フリック）で空振り三振を選びます。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, balls = 3, strikes = 2,
                        currentBatter = "2番 鈴木", pitcherPitchCount = 9,
                        lastSummary = "空振り三振（1死）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 2,
                    commentary = "1死走者なし、フルカウント3-2。低めの球を見極めて四球で出塁しました。",
                    batterLabel = "2番 鈴木",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("四球"),
                        primaryDetail = "四球",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "100",
                        notation = "B",
                        explanation = "四球は記号 B。打数には含まれず、出塁率は上がります。",
                        hint = "「四死球・他」から「四球」を選んで確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, balls = 0, strikes = 0,
                        runners = TrainingRunnerState(runner1 = "鈴木"),
                        currentBatter = "3番 高橋", pitcherPitchCount = 10,
                        lastSummary = "四球（1死1塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 3,
                    commentary = "1死1塁。ここで1塁走者・鈴木がスタート！捕手の送球をくぐり抜けて2塁へ盗塁成功です。",
                    batterLabel = "3番 高橋",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.RUNNER,
                        acceptedDetails = setOf("盗塁"),
                        primaryDetail = "盗塁",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "010",
                        notation = "S",
                        explanation = "1塁から2塁への単独盗塁は S で記録します。",
                        hint = "「走塁」ボタン（または走者ダイヤモンドをタップ）→「盗塁」を選んで確定します。",
                        helpTab = TermHelpTab.RUNNING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, balls = 0, strikes = 0,
                        runners = TrainingRunnerState(runner2 = "鈴木"),
                        currentBatter = "3番 高橋", pitcherPitchCount = 11,
                        lastSummary = "盗塁成功（1死2塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 4,
                    commentary = "1死2塁。3番・高橋がライト前へきれいな単打！2塁走者は3塁へ進塁しました。",
                    batterLabel = "3番 高橋",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("単打"),
                        primaryDetail = "単打",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "101",
                        expectedFielders = listOf(9),
                        notation = "9 ／",
                        explanation = "ライト（9）への単打（／）。2塁走者は3塁進塁で1・3塁です。",
                        hint = "「ヒット」→「単打」→ライト(9)→2塁走者を3塁へ確認して確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, balls = 0, strikes = 0,
                        runners = TrainingRunnerState(runner1 = "高橋", runner3 = "鈴木"),
                        currentBatter = "4番 伊藤", pitcherPitchCount = 13,
                        lastSummary = "ライト前単打（1死1・3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 5,
                    commentary = "1死1・3塁。4番の打球はショートゴロ。1塁走者は2塁へ進み、打者は1塁アウト（3塁走者はステイ）。",
                    batterLabel = "4番 伊藤",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("ゴロ"),
                        primaryDetail = "ゴロ",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "011",
                        expectedFielders = listOf(6, 3),
                        notation = "6-3",
                        explanation = "ショート(6)からファースト(3)へのゴロアウト。2死2・3塁になります。",
                        hint = "「アウト」→「ゴロ」→6→3を選び、1塁走者を2塁・3塁走者を3塁のままにします。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        outs = 2, balls = 0, strikes = 0,
                        runners = TrainingRunnerState(runner2 = "高橋", runner3 = "鈴木"),
                        currentBatter = "5番 渡辺", pitcherPitchCount = 15,
                        lastSummary = "ショートゴロ（2死2・3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 6,
                    commentary = "2死2・3塁。最後は打ち上げてセンターフライ！キャッチされて3アウトチェンジです。",
                    batterLabel = "5番 渡辺",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("フライ"),
                        primaryDetail = "フライ",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "000",
                        expectedFielders = listOf(8),
                        notation = "8F",
                        explanation = "センター(8)のフライアウト。3アウトで走者残塁・攻守交代です。",
                        hint = "「アウト」→「フライ」→センター(8)を選び確定します。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        inning = 1, isTop = false, outs = 0, balls = 0, strikes = 0,
                        runners = TrainingRunnerState(),
                        currentBatter = "1番 小林", currentPitcher = "山本",
                        pitcherPitchCount = 0,
                        lastSummary = "センターフライ（3アウトチェンジ）"
                    )
                )
            )
        )
    }

    /** 第2試合: 進塁と得点編（7プレー） */
    private fun scenario2AdvanceAndScore(): TrainingScenario {
        val initial = TrainingGameState(
            inning = 2,
            isTop = true,
            outs = 0,
            visitorTeamName = "イーグルス",
            homeTeamName = "スターズ",
            visitorScore = 0,
            homeScore = 0,
            runners = TrainingRunnerState(),
            currentBatter = "1番 佐藤",
            currentPitcher = "田中",
            pitcherPitchCount = 18,
            lastSummary = "2回表・無死走者なし"
        )
        return TrainingScenario(
            id = "training_02_advance",
            number = 2,
            title = "進塁と得点編",
            theme = "単打・送りバント(SH)・二塁打・犠飛・WP・PB",
            difficultyLabel = "初〜中級",
            estimatedMinutes = 3,
            initialState = initial,
            plays = listOf(
                TrainingScenarioPlay(
                    playNumber = 1,
                    commentary = "2回表 無死。先頭の佐藤がレフト前へ単打で出塁しました。",
                    batterLabel = "1番 佐藤",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("単打"),
                        primaryDetail = "単打",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "100",
                        expectedFielders = listOf(7),
                        notation = "7 ／",
                        explanation = "先頭打者のレフト前ヒット。チャンスメイク成功です。",
                        hint = "「ヒット」→「単打」→レフト(7)で確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        runners = TrainingRunnerState(runner1 = "佐藤"),
                        currentBatter = "2番 鈴木", pitcherPitchCount = 19,
                        lastSummary = "レフト前単打（無死1塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 2,
                    commentary = "無死1塁。2番・鈴木がピッチャー前へ確実に送りバント(SH)！1塁走者は2塁へ。",
                    batterLabel = "2番 鈴木",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("犠打"),
                        primaryDetail = "犠打",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "010",
                        expectedFielders = listOf(1, 3),
                        requireFielders = true,
                        notation = "1-3 SH ◇",
                        explanation = "投手(1)→一塁(3)の送りバント（犠打）。打数に含まれません。",
                        hint = "「アウト」→「犠打」→送球経路 1-3 を選んで確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 1,
                        runners = TrainingRunnerState(runner2 = "佐藤"),
                        currentBatter = "3番 高橋", pitcherPitchCount = 21,
                        lastSummary = "送りバント 1-3（1死2塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 3,
                    commentary = "1死2塁。3番・高橋が左中間（レフトとセンターの間）へタイムリー二塁打！1点先制です。",
                    batterLabel = "3番 高橋",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("二塁打"),
                        primaryDetail = "二塁打",
                        outsDelta = 0,
                        runsDelta = 1,
                        runnersAfterCode = "010",
                        expectedFielders = listOf(7, 8),
                        notation = "7・8 ＝ (1点)",
                        explanation = "左中間の打球は中点を使って `7・8`。2塁走者生還で1点・打点1。",
                        hint = "「ヒット」→「二塁打」→7・8を選び、2塁走者を「生還」にして確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, visitorScore = 1,
                        runners = TrainingRunnerState(runner2 = "高橋"),
                        currentBatter = "4番 伊藤", pitcherPitchCount = 23,
                        lastSummary = "タイムリー二塁打（1-0・1死2塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 4,
                    commentary = "1死2塁。ワンバウンドの投球を捕手が止められず暴投(WP)！2塁走者が3塁へ進みました。",
                    batterLabel = "4番 伊藤",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.RUNNER,
                        acceptedDetails = setOf("暴投"),
                        primaryDetail = "暴投",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "001",
                        notation = "WP",
                        explanation = "投手の責任による悪投球進塁は WP（暴投）。捕手責任は PB です。",
                        hint = "「走塁」→「暴投（WP）」を選び、2塁走者を3塁へ進めて確定します。",
                        helpTab = TermHelpTab.RUNNING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, balls = 1, visitorScore = 1,
                        runners = TrainingRunnerState(runner3 = "高橋"),
                        currentBatter = "4番 伊藤", pitcherPitchCount = 24,
                        lastSummary = "暴投 WP（1死3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 5,
                    commentary = "1死3塁。4番・伊藤はフルカウントから低めを見極めて四球！1死1・3塁にチャンス拡大。",
                    batterLabel = "4番 伊藤",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("四球"),
                        primaryDetail = "四球",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "101",
                        notation = "B",
                        explanation = "四球で1塁が埋まり、1死1・3塁のチャンスです。",
                        hint = "「ボール(四球)」または「四死球・他」→「四球」を選んで確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, balls = 0, visitorScore = 1,
                        runners = TrainingRunnerState(runner1 = "伊藤", runner3 = "高橋"),
                        currentBatter = "5番 渡辺", pitcherPitchCount = 29,
                        lastSummary = "四球（1死1・3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 6,
                    commentary = "1死1・3塁。捕手が投球を後逸（捕逸 PB）！1塁走者が2塁へ進み、1死2・3塁になりました。",
                    batterLabel = "5番 渡辺",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.RUNNER,
                        acceptedDetails = setOf("捕逸"),
                        primaryDetail = "捕逸",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "011",
                        notation = "PB",
                        explanation = "捕手が取れる球を逸らした場合は PB（捕逸）。WP と区別して記録します。",
                        hint = "「走塁」→「捕逸（PB）」を選び、1塁走者を2塁へ進めます。",
                        helpTab = TermHelpTab.RUNNING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, balls = 1, visitorScore = 1,
                        runners = TrainingRunnerState(runner2 = "伊藤", runner3 = "高橋"),
                        currentBatter = "5番 渡辺", pitcherPitchCount = 30,
                        lastSummary = "捕逸 PB（1死2・3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 7,
                    commentary = "1死2・3塁。5番がライトへ深いフライ！3塁走者がタッチアップで生還し犠飛(SF)になりました。",
                    batterLabel = "5番 渡辺",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("犠飛"),
                        primaryDetail = "犠飛",
                        outsDelta = 1,
                        runsDelta = 1,
                        runnersAfterCode = "010",
                        expectedFielders = listOf(9),
                        notation = "9 SF (1点)",
                        explanation = "犠飛は打数に数えず打点1がつきます。2-0とし、進塁と得点編クリアです。",
                        hint = "「アウト」→「犠飛」→ライト(9)を選び、3塁走者を「生還」にします。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 2, balls = 0, visitorScore = 2,
                        runners = TrainingRunnerState(runner2 = "伊藤"),
                        currentBatter = "6番 中村", pitcherPitchCount = 32,
                        lastSummary = "ライト犠飛（2-0・2死2塁）"
                    )
                )
            )
        )
    }

    /** 第3試合: 守備とエラー編（6プレー） */
    private fun scenario3DefenseAndErrors(): TrainingScenario {
        val initial = TrainingGameState(
            inning = 3,
            isTop = true,
            outs = 0,
            visitorTeamName = "イーグルス",
            homeTeamName = "スターズ",
            visitorScore = 0,
            homeScore = 0,
            runners = TrainingRunnerState(),
            currentBatter = "1番 佐藤",
            currentPitcher = "田中",
            pitcherPitchCount = 30,
            lastSummary = "3回表・無死走者なし"
        )
        return TrainingScenario(
            id = "training_03_errors",
            number = 3,
            title = "守備とエラー編",
            theme = "エラー出塁・悪送球進塁・野選(FC)・内野安打",
            difficultyLabel = "中級",
            estimatedMinutes = 2,
            initialState = initial,
            plays = listOf(
                TrainingScenarioPlay(
                    playNumber = 1,
                    commentary = "3回表 無死。サードへの平凡なゴロをトンネル！エラー出塁（E5）を記録しましょう。",
                    batterLabel = "1番 佐藤",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("エラー"),
                        primaryDetail = "エラー",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "100",
                        expectedFielders = listOf(5),
                        requireFielders = true,
                        notation = "5E",
                        explanation = "サード(5)のエラー出塁。打者の安打にはならず、自責点にも影響します。",
                        hint = "「四死球・他」→「エラー」→サード(5)を選んで確定します。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        runners = TrainingRunnerState(runner1 = "佐藤"),
                        currentBatter = "2番 鈴木", pitcherPitchCount = 32,
                        lastSummary = "サードエラー（無死1塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 2,
                    commentary = "無死1塁。捕手が1塁へ牽制悪送球！1塁走者が2塁へ進みました（送球エラー進塁）。",
                    batterLabel = "2番 鈴木",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.RUNNER,
                        acceptedDetails = setOf("送球エラー進塁", "けん制悪送球"),
                        primaryDetail = "送球エラー進塁",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "010",
                        notation = "E(送球進塁)",
                        explanation = "悪送球による余分な進塁は走塁の送球エラー進塁／けん制悪送球で記録します。",
                        hint = "「走塁」→「送球エラー進塁」または「けん制悪送球」で1塁走者を2塁へ。",
                        helpTab = TermHelpTab.RUNNING
                    ),
                    stateAfter = initial.copy(
                        runners = TrainingRunnerState(runner2 = "佐藤"),
                        currentBatter = "2番 鈴木", pitcherPitchCount = 32,
                        lastSummary = "悪送球で2塁進塁（無死2塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 3,
                    commentary = "無死2塁。2番のゴロをショートが3塁へ送球するもオールセーフ！野選（FC）です。",
                    batterLabel = "2番 鈴木",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("野選"),
                        primaryDetail = "野選",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "101",
                        expectedFielders = listOf(6),
                        notation = "6 FC",
                        explanation = "打者ではなく先行走者を刺そうとしてアウトが取れなかった場合は野選（FC）。",
                        hint = "「四死球・他」→「野選」→ショート(6)を選び、走者を1・3塁にします。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        runners = TrainingRunnerState(runner1 = "鈴木", runner3 = "佐藤"),
                        currentBatter = "3番 高橋", pitcherPitchCount = 34,
                        lastSummary = "ショート野選（無死1・3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 4,
                    commentary = "無死1・3塁。3番がセカンドへのボテボテのゴロを俊足で内野安打！3塁走者生還で1点。",
                    batterLabel = "3番 高橋",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("単打"),
                        primaryDetail = "単打",
                        outsDelta = 0,
                        runsDelta = 1,
                        runnersAfterCode = "110",
                        expectedFielders = listOf(4),
                        notation = "4 ／(内野安打・1点)",
                        explanation = "エラーではなく打者の足で勝ち取ったヒットは単打として記録します。",
                        hint = "「ヒット」→「単打」→セカンド(4)を選び、3塁走者を生還・1塁走者を2塁へ。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        visitorScore = 1,
                        runners = TrainingRunnerState(runner1 = "高橋", runner2 = "鈴木"),
                        currentBatter = "4番 伊藤", pitcherPitchCount = 36,
                        lastSummary = "内野安打（1-0・無死1・2塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 5,
                    commentary = "無死1・2塁。4番がピッチャーへの送りバント(SH)成功。1死2・3塁に。",
                    batterLabel = "4番 伊藤",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("犠打"),
                        primaryDetail = "犠打",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "011",
                        expectedFielders = listOf(1, 3),
                        requireFielders = true,
                        notation = "1-3 SH ◇",
                        explanation = "無死1・2塁からの犠打で確実に走者を進めました。",
                        hint = "「アウト」→「犠打」→送球経路 1-3 を選び、走者を2・3塁へ。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, visitorScore = 1,
                        runners = TrainingRunnerState(runner2 = "高橋", runner3 = "鈴木"),
                        currentBatter = "5番 渡辺", pitcherPitchCount = 38,
                        lastSummary = "送りバント（1死2・3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 6,
                    commentary = "1死2・3塁。5番の強烈なライナーがサード正面に収まりアウト（2死）。",
                    batterLabel = "5番 渡辺",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("ライナー"),
                        primaryDetail = "ライナー",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "011",
                        expectedFielders = listOf(5),
                        notation = "5L",
                        explanation = "サード(5)へのライナーアウト。走者はそのまま2死2・3塁。",
                        hint = "「アウト」→「ライナー」→サード(5)で確定します。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        outs = 2, visitorScore = 1,
                        runners = TrainingRunnerState(runner2 = "高橋", runner3 = "鈴木"),
                        currentBatter = "6番 中村", pitcherPitchCount = 40,
                        lastSummary = "サードライナー（2死2・3塁）"
                    )
                )
            )
        )
    }

    /** 第4試合: 上級プレー編（7プレー） */
    private fun scenario4AdvancedPlays(): TrainingScenario {
        val initial = TrainingGameState(
            inning = 4,
            isTop = true,
            outs = 0,
            visitorTeamName = "イーグルス",
            homeTeamName = "スターズ",
            visitorScore = 1,
            homeScore = 1,
            runners = TrainingRunnerState(runner1 = "佐藤"),
            currentBatter = "2番 鈴木",
            currentPitcher = "田中",
            pitcherPitchCount = 42,
            lastSummary = "4回表・無死1塁（同点）"
        )
        return TrainingScenario(
            id = "training_04_advanced",
            number = 4,
            title = "上級プレー編",
            theme = "6-4-3併殺打・振り逃げ・三本間挟殺・本塁タッチアウト",
            difficultyLabel = "上級",
            estimatedMinutes = 3,
            initialState = initial,
            plays = listOf(
                TrainingScenarioPlay(
                    playNumber = 1,
                    commentary = "4回表 無死1塁。2番のゴロを6-4-3の見事な併殺打（ダブルプレー）！一気に2死走者なし。",
                    batterLabel = "2番 鈴木",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("併殺打"),
                        primaryDetail = "併殺打",
                        outsDelta = 2,
                        runsDelta = 0,
                        runnersAfterCode = "000",
                        expectedFielders = listOf(6, 4, 3),
                        requireFielders = true,
                        notation = "6-4-3 DP",
                        explanation = "遊(6)→二(4)→一(3)の併殺打。アウトが+2され、走者は一掃されます。",
                        hint = "「アウト」→「併殺打」→守備番号を 6-4-3 の順で選んで確定します。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        outs = 2, runners = TrainingRunnerState(),
                        currentBatter = "3番 高橋", pitcherPitchCount = 44,
                        lastSummary = "6-4-3 併殺打（2死）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 2,
                    commentary = "2死走者なし。3番・高橋がワンバウンドの3ストライクを空振り！捕手がこぼして振り逃げセーフ。",
                    batterLabel = "3番 高橋",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("振り逃げ(セーフ)"),
                        primaryDetail = "振り逃げ(セーフ)",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "100",
                        notation = "振K (セーフ)",
                        explanation = "2死または1塁が空きの時に3ストライク後逸で走れるのが振り逃げ。三振も付きます。",
                        hint = "「四死球・他」→特殊欄「振り逃げ(セーフ)」を選び確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 2, runners = TrainingRunnerState(runner1 = "高橋"),
                        currentBatter = "4番 伊藤", pitcherPitchCount = 48,
                        lastSummary = "振り逃げセーフ（2死1塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 3,
                    commentary = "2死1塁。4番がライト前単打！1塁走者は一気に3塁へ到達しました。",
                    batterLabel = "4番 伊藤",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("単打"),
                        primaryDetail = "単打",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "101",
                        expectedFielders = listOf(9),
                        notation = "9 ／",
                        explanation = "ライト前ヒットで1塁走者が3塁へ好走塁。2死1・3塁です。",
                        hint = "「ヒット」→「単打」→ライト(9)、1塁走者の目的地を3塁にします。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 2,
                        runners = TrainingRunnerState(runner1 = "伊藤", runner3 = "高橋"),
                        currentBatter = "5番 渡辺", pitcherPitchCount = 50,
                        lastSummary = "ライト前単打（2死1・3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 4,
                    commentary = "2死1・3塁。5番がセンター前ヒット！3塁走者が本塁突入するも、8-2の本塁タッチアウトで3アウトチェンジ！",
                    batterLabel = "5番 渡辺",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("単打"),
                        primaryDetail = "単打",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "000",
                        expectedFielders = listOf(8),
                        notation = "8 ／ (本塁8-2 T.O)",
                        explanation = "打者は単打で1塁到達も、3塁走者が本塁タッチアウト（3アウト残塁・得点0）。",
                        hint = "「ヒット」→「単打」→センター(8)、3塁走者を「アウト」にして確定します。",
                        helpTab = TermHelpTab.RUNNING
                    ),
                    stateAfter = initial.copy(
                        inning = 5, isTop = true, outs = 0,
                        runners = TrainingRunnerState(runner2 = "伊藤", runner3 = "高橋"),
                        currentBatter = "6番 中村", pitcherPitchCount = 54,
                        lastSummary = "5回表・タイブレーク無死2・3塁"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 5,
                    commentary = "5回表タイブレーク 無死2・3塁。3塁走者が飛び出し三本間で挟まれてしまいました（5-2-5 挟殺死）。",
                    batterLabel = "6番 中村",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.RUNNER,
                        acceptedDetails = setOf("挟殺死", "挟殺"),
                        primaryDetail = "挟殺死",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "010",
                        expectedFielders = listOf(5, 2, 5),
                        requireFielders = true,
                        notation = "5-2-5 T.O",
                        explanation = "三本間挟殺アウトは送球経路 `5-2-5` をハイフンで繋いで記録します。",
                        hint = "「走塁」→「挟殺死」を選び、3塁走者をアウト・経路 5-2-5 にします。",
                        helpTab = TermHelpTab.RUNNING
                    ),
                    stateAfter = initial.copy(
                        inning = 5, isTop = true, outs = 1,
                        runners = TrainingRunnerState(runner2 = "伊藤"),
                        currentBatter = "6番 中村", pitcherPitchCount = 56,
                        lastSummary = "三本間挟殺死（5-2-5・1死2塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 6,
                    commentary = "1死2塁。6番・中村が粘って四球で出塁！再び1死1・2塁のチャンス。",
                    batterLabel = "6番 中村",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("四球"),
                        primaryDetail = "四球",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "110",
                        notation = "B",
                        explanation = "四球で1塁に歩かせ、1死1・2塁になります。",
                        hint = "「四死球・他」→「四球」を選んで確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        inning = 5, isTop = true, outs = 1,
                        runners = TrainingRunnerState(runner1 = "中村", runner2 = "伊藤"),
                        currentBatter = "7番 小林", pitcherPitchCount = 61,
                        lastSummary = "四球（1死1・2塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 7,
                    commentary = "1死1・2塁。7番はピッチャーフライに倒れて2死！上級プレーを完走です。",
                    batterLabel = "7番 小林",
                    pitcherLabel = "田中",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("フライ"),
                        primaryDetail = "フライ",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "110",
                        expectedFielders = listOf(1),
                        notation = "1F",
                        explanation = "投手(1)のフライアウト。走者はそのまま2死1・2塁。",
                        hint = "「アウト」→「フライ」→ピッチャー(1)を選んで確定します。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        inning = 5, isTop = true, outs = 2,
                        runners = TrainingRunnerState(runner1 = "中村", runner2 = "伊藤"),
                        currentBatter = "8番 吉田", pitcherPitchCount = 63,
                        lastSummary = "ピッチャーフライ（2死1・2塁）"
                    )
                )
            )
        )
    }

    /** 第5試合: 総合実戦・1回逆転劇（8プレー） */
    private fun scenario5FinalComeback(): TrainingScenario {
        val initial = TrainingGameState(
            inning = 7,
            isTop = false,
            outs = 0,
            visitorTeamName = "イーグルス",
            homeTeamName = "スターズ",
            visitorScore = 3,
            homeScore = 1,
            runners = TrainingRunnerState(runner1 = "小林"),
            currentBatter = "2番 加藤",
            currentPitcher = "山本（68球）",
            pitcherPitchCount = 68,
            lastSummary = "最終回裏 1-3（2点差・無死1塁）"
        )
        return TrainingScenario(
            id = "training_05_comeback",
            number = 5,
            title = "総合実戦・最終回逆転劇",
            theme = "投手交代・代打・満塁ピンチ〜サヨナラ",
            difficultyLabel = "総合",
            estimatedMinutes = 4,
            initialState = initial,
            plays = listOf(
                TrainingScenarioPlay(
                    playNumber = 1,
                    commentary = "最終回裏 無死1塁、2点ビハインド。相手が球数68球の山本から抑え投手へ「投手交代」しました。",
                    batterLabel = "2番 加藤",
                    pitcherLabel = "山本",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.SUBSTITUTION,
                        acceptedDetails = setOf("投手交代"),
                        primaryDetail = "投手交代",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "100",
                        substitutionType = TrainingSubstitutionType.PITCHER_CHANGE,
                        notation = "P(投手交代)",
                        explanation = "交代ボタンから投手交代を記録します。以降の失点は新投手の責任です。",
                        hint = "下部サブバーの「交代」→「投手交代」を選びます。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        currentPitcher = "吉田（抑え）", pitcherPitchCount = 0,
                        lastSummary = "投手交代: 山本 → 吉田"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 2,
                    commentary = "無死1塁。2番・加藤がライト前へ単打で繋ぎ、無死1・2塁！",
                    batterLabel = "2番 加藤",
                    pitcherLabel = "吉田",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("単打"),
                        primaryDetail = "単打",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "110",
                        expectedFielders = listOf(9),
                        notation = "9 ／",
                        explanation = "チャンスを広げるライト前単打。無死1・2塁。",
                        hint = "「ヒット」→「単打」→ライト(9)で確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        runners = TrainingRunnerState(runner1 = "加藤", runner2 = "小林"),
                        currentBatter = "3番 松本", currentPitcher = "吉田", pitcherPitchCount = 3,
                        lastSummary = "ライト前単打（無死1・2塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 3,
                    commentary = "無死1・2塁。抑えの吉田が制球を乱し、3番・松本に四球！ついに無死満塁。",
                    batterLabel = "3番 松本",
                    pitcherLabel = "吉田",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("四球"),
                        primaryDetail = "四球",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "111",
                        notation = "B",
                        explanation = "四球で押し出し寸前の無死満塁になりました。",
                        hint = "「四死球・他」→「四球」を選んで確定します。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 0, strikes = 2,
                        runners = TrainingRunnerState(runner1 = "松本", runner2 = "加藤", runner3 = "小林"),
                        currentBatter = "4番 井上", currentPitcher = "吉田", pitcherPitchCount = 11,
                        lastSummary = "四球で無死満塁！（次打者0-2）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 4,
                    commentary = "無死満塁。4番・井上は力んで見逃し三振（K）。1死満塁。",
                    batterLabel = "4番 井上",
                    pitcherLabel = "吉田",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.PITCH,
                        acceptedDetails = setOf("見逃し三振", "三振"),
                        primaryDetail = "見逃し三振",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "111",
                        notation = "K",
                        explanation = "見逃し三振は K。空振り三振（SO）と区別して記録します。",
                        hint = "「ストライク(三振)」ボタン（または上フリック）で見逃し三振を選びます。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 1,
                        runners = TrainingRunnerState(runner1 = "松本", runner2 = "加藤", runner3 = "小林"),
                        currentBatter = "5番 木村", currentPitcher = "吉田", pitcherPitchCount = 12,
                        lastSummary = "見逃し三振（1死満塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 5,
                    commentary = "1死満塁の勝負どころ。ここでベンチが動き、左の切り札を「代打」で送ります！",
                    batterLabel = "5番 木村",
                    pitcherLabel = "吉田",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.SUBSTITUTION,
                        acceptedDetails = setOf("代打"),
                        primaryDetail = "代打",
                        outsDelta = 0,
                        runsDelta = 0,
                        runnersAfterCode = "111",
                        substitutionType = TrainingSubstitutionType.PINCH_HITTER,
                        notation = "PH(代打)",
                        explanation = "代打は PH で記録します。打順はそのまま引き継がれます。",
                        hint = "下部サブバーの「交代」→「代打」を選びます。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        outs = 1,
                        runners = TrainingRunnerState(runner1 = "松本", runner2 = "加藤", runner3 = "小林"),
                        currentBatter = "代打 清水", currentPitcher = "吉田", pitcherPitchCount = 12,
                        lastSummary = "代打: 木村 → 清水"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 6,
                    commentary = "1死満塁。代打・清水が右中間へ走者一掃…ではなく2点タイムリー二塁打！3-3の同点！（1死2・3塁）",
                    batterLabel = "代打 清水",
                    pitcherLabel = "吉田",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("二塁打"),
                        primaryDetail = "二塁打",
                        outsDelta = 0,
                        runsDelta = 2,
                        runnersAfterCode = "011",
                        expectedFielders = listOf(8, 9),
                        notation = "8・9 ＝ (2点)",
                        explanation = "右中間二塁打（8・9）で3・2塁走者が生還し3-3同点！",
                        hint = "「ヒット」→「二塁打」→8・9、3塁＆2塁走者を生還、1塁走者を3塁にします。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 1, homeScore = 3,
                        runners = TrainingRunnerState(runner2 = "清水", runner3 = "松本"),
                        currentBatter = "6番 林", currentPitcher = "吉田", pitcherPitchCount = 14,
                        lastSummary = "同点2点二塁打（3-3・1死2・3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 7,
                    commentary = "1死2・3塁、一打サヨナラの場面。6番・林は内角に詰まりサードフライ！2死2・3塁。",
                    batterLabel = "6番 林",
                    pitcherLabel = "吉田",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("フライ"),
                        primaryDetail = "フライ",
                        outsDelta = 1,
                        runsDelta = 0,
                        runnersAfterCode = "011",
                        expectedFielders = listOf(5),
                        notation = "5F",
                        explanation = "サードフライで2死2・3塁。いよいよ最後の打席です。",
                        hint = "「アウト」→「フライ」→サード(5)を選んで確定します。",
                        helpTab = TermHelpTab.SYMBOLS
                    ),
                    stateAfter = initial.copy(
                        outs = 2, homeScore = 3,
                        runners = TrainingRunnerState(runner2 = "清水", runner3 = "松本"),
                        currentBatter = "7番 斎藤", currentPitcher = "吉田", pitcherPitchCount = 16,
                        lastSummary = "サードフライ（2死2・3塁）"
                    )
                ),
                TrainingScenarioPlay(
                    playNumber = 8,
                    commentary = "2死2・3塁、3-3の同点。7番・斎藤がセンター前へサヨナラタイムリー単打！3塁走者が生還し 4-3 で劇的勝利！",
                    batterLabel = "7番 斎藤",
                    pitcherLabel = "吉田",
                    expected = TrainingExpectedPlay(
                        kind = TrainingInputKind.AT_BAT,
                        acceptedDetails = setOf("単打"),
                        primaryDetail = "単打",
                        outsDelta = 0,
                        runsDelta = 1,
                        runnersAfterCode = "101",
                        expectedFielders = listOf(8),
                        notation = "8 ／ (サヨナラ1点)",
                        explanation = "センター前単打で3塁走者生還！サヨナラ勝ちで全5試合の総仕上げ完了です。",
                        hint = "「ヒット」→「単打」→センター(8)、3塁走者を生還、2塁走者を3塁へ。",
                        helpTab = TermHelpTab.BATTING
                    ),
                    stateAfter = initial.copy(
                        outs = 2, homeScore = 4,
                        runners = TrainingRunnerState(runner1 = "斎藤", runner3 = "清水"),
                        currentBatter = "ゲームセット", currentPitcher = "吉田", pitcherPitchCount = 17,
                        lastSummary = "サヨナラ勝ち！ 4-3 ゲームセット"
                    )
                )
            )
        )
    }
}
