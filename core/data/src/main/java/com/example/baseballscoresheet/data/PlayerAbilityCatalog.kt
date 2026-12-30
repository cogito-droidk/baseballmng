package com.example.baseballscoresheet.data

/**
 * 100種類以上（114種）のポジティブ特殊能力バッジ定義カタログ。
 * ネガティブな赤特能は一切設けず、銅・銀・金ティアで成長実感を得られる構成とする。
 *
 * 注意: Kotlin K2 (FIR) の DFA 解析負荷を避けるため、巨大な単一 listOf(...) に
 * ラムダを並べるのではなく、ステートメント単位の add(...) で構築する。
 */
object PlayerAbilityCatalog {

    private fun badge(
        id: String,
        name: String,
        category: SpecialBadgeCategory,
        tier: BadgeTier,
        description: String,
        conditionSummary: String,
        targetValue: Double,
        unit: String,
        lowerIsBetter: Boolean = false,
        minSample: ((PlayerAbilityInput) -> Boolean)? = null,
        evaluator: (PlayerAbilityInput) -> Double
    ): SpecialBadgeDefinition = SpecialBadgeDefinition(
        id = id,
        name = name,
        category = category,
        tier = tier,
        description = description,
        conditionSummary = conditionSummary,
        targetValue = targetValue,
        unit = unit,
        lowerIsBetter = lowerIsBetter,
        minSampleEvaluator = minSample,
        evaluator = evaluator
    )

    private val B = SpecialBadgeCategory.BATTING
    private val R = SpecialBadgeCategory.RUNNING_SMALL_BALL
    private val P = SpecialBadgeCategory.PITCHING
    private val D = SpecialBadgeCategory.DEFENSE_BATTERY
    private val E = SpecialBadgeCategory.EFFORT_MILESTONE

    private val BR = BadgeTier.BRONZE
    private val SI = BadgeTier.SILVER
    private val GO = BadgeTier.GOLD

    private fun buildBattingBadges(): List<SpecialBadgeDefinition> {
        val list = ArrayList<SpecialBadgeDefinition>(36)
        list.add(badge("bat_avg_bronze", "アベレージヒッター", B, BR, "安定したミート力でコンスタントにヒットを打つ打者。", "打率 .280 以上（10打数以上）", 0.280, "", minSample = { (it.batterStats?.ab ?: 0) >= 10 }) { it.batterStats?.avg ?: 0.0 })
        list.add(badge("bat_avg_silver", "ヒットメーカー", B, SI, "高い打率を維持し続けるチームの中心打者。", "打率 .350 以上（15打数以上）", 0.350, "", minSample = { (it.batterStats?.ab ?: 0) >= 15 }) { it.batterStats?.avg ?: 0.0 })
        list.add(badge("bat_avg_gold", "首位打者級", B, GO, "圧倒的な打率を誇る驚異のバットコントロール。", "打率 .420 以上（20打数以上）", 0.420, "", minSample = { (it.batterStats?.ab ?: 0) >= 20 }) { it.batterStats?.avg ?: 0.0 })
        list.add(badge("bat_hits_10", "安打の芽", B, BR, "ヒットを積み重ねて自信をつけた証。", "安打 10本以上", 10.0, "安打") { (it.batterStats?.hits ?: 0).toDouble() })
        list.add(badge("bat_hits_25", "安打製造機", B, SI, "試合ごとにヒットを量産する頼れる打者。", "安打 25本以上", 25.0, "安打") { (it.batterStats?.hits ?: 0).toDouble() })
        list.add(badge("bat_hits_50", "伝説の安打製造機", B, GO, "50安打の大台に到達した稀代のヒットメーカー。", "安打 50本以上", 50.0, "安打") { (it.batterStats?.hits ?: 0).toDouble() })
        list.add(badge("bat_power_bronze", "パワーヒッター", B, BR, "力強いスイングで長打を生み出す。", "長打率 .450 以上（10打数以上）", 0.450, "", minSample = { (it.batterStats?.ab ?: 0) >= 10 }) { it.batterStats?.slg ?: 0.0 })
        list.add(badge("bat_power_silver", "長打の申し子", B, SI, "外野の頭を越える強烈な打球を連発する。", "長打率 .600 以上（15打数以上）", 0.600, "", minSample = { (it.batterStats?.ab ?: 0) >= 15 }) { it.batterStats?.slg ?: 0.0 })
        list.add(badge("bat_artist", "アーチスト", B, GO, "美しい放物線でホームランを重ねる主砲。", "本塁打 3本以上", 3.0, "本塁打") { (it.batterStats?.homeRuns ?: 0).toDouble() })
        list.add(badge("bat_xbh_5", "長打職人", B, BR, "二塁打以上の長打で一気にチャンスを広げる。", "長打（二塁打以上）5本以上", 5.0, "長打") { it.extraBaseHits.toDouble() })
        list.add(badge("bat_xbh_15", "スラッガー", B, SI, "相手バッテリーが最も警戒する長距離砲。", "長打（二塁打以上）15本以上", 15.0, "長打") { it.extraBaseHits.toDouble() })
        list.add(badge("bat_ops_gold", "最強打者", B, GO, "出塁力と長打力を兼ね備えた打線の核。", "OPS 1.000 以上（15打席以上）", 1.000, "", minSample = { (it.batterStats?.pa ?: 0) >= 15 }) { it.batterStats?.ops ?: 0.0 })
        list.add(badge("bat_chance_bronze", "チャンス○", B, BR, "得点圏の場面で勝負強さを発揮する。", "得点圏打率 .300 以上（5打数以上）", 0.300, "", minSample = { (it.batterStats?.rispAb ?: 0) >= 5 }) { it.batterStats?.rispAvg ?: 0.0 })
        list.add(badge("bat_chance_silver", "チャンス◎", B, SI, "ランナーを還す場面で頼りになるクラッチヒッター。", "得点圏打率 .400 以上（8打数以上）", 0.400, "", minSample = { (it.batterStats?.rispAb ?: 0) >= 8 }) { it.batterStats?.rispAvg ?: 0.0 })
        list.add(badge("bat_bases_loaded", "満塁男", B, GO, "満塁の大舞台で結果を残す大勝負の男。", "満塁での安打 1本以上", 1.0, "本") { it.basesLoadedHits.toDouble() })
        list.add(badge("bat_two_out_bronze", "2アウトの粘り", B, BR, "2アウトからでも諦めずに打線をつなぐ。", "2アウトからの安打 3本以上", 3.0, "本") { it.twoOutHits.toDouble() })
        list.add(badge("bat_two_out_silver", "2アウトの鬼", B, SI, "2アウトから数々のチャンスを生み出す集中力。", "2アウトからの安打 8本以上", 8.0, "本") { it.twoOutHits.toDouble() })
        list.add(badge("bat_leadoff", "先頭打者○", B, SI, "イニングの先頭で出塁し攻撃のリズムを作る。", "先頭打者での安打 3本以上", 3.0, "本") { it.leadoffHits.toDouble() })
        list.add(badge("bat_go_ahead", "逆転男", B, GO, "試合の流れを変える同点・勝ち越し打を放つ。", "同点・勝ち越し安打 2本以上", 2.0, "本") { it.goAheadOrTieHits.toDouble() })
        list.add(badge("bat_walkoff", "サヨナラ男", B, GO, "劇的なサヨナラ打で試合を決めたヒーロー。", "サヨナラ安打 1本以上", 1.0, "本") { it.walkOffHits.toDouble() })
        list.add(badge("bat_pinch_hit", "代打の神様", B, GO, "ベンチからの一振りで流れを引き寄せる仕事人。", "代打での安打 1本以上", 1.0, "本") { it.pinchHits.toDouble() })
        list.add(badge("bat_eye_bronze", "選球眼", B, BR, "ボール球をしっかり見極めて出塁する。", "四死球 5個以上", 5.0, "四死球") { (it.batterStats?.bbAndHbp ?: 0).toDouble() })
        list.add(badge("bat_eye_silver", "四球王", B, SI, "冷静な見極めで相手投手を苦しめる。", "四死球 15個以上", 15.0, "四死球") { (it.batterStats?.bbAndHbp ?: 0).toDouble() })
        list.add(badge("bat_sticky", "粘り打ち", B, BR, "簡単にアウトにならず相手投手に球数を投げさせる。", "1打席平均 3.8球以上（10打席以上）", 3.8, "球", minSample = { (it.batterStats?.trackedPaForPitches ?: 0) >= 10 }) { it.batterStats?.pitchesPerPa ?: 0.0 })
        list.add(badge("bat_first_pitch", "初球○", B, SI, "ファーストストライクを積極的に仕留める思い切り。", "初球打率 .400 以上（5打数以上）", 0.400, "", minSample = { (it.batterStats?.firstPitchAb ?: 0) >= 5 }) { it.batterStats?.firstPitchAvg ?: 0.0 })
        list.add(badge("bat_opposite", "流し打ち", B, SI, "逆方向へ巧みに運ぶ柔らかなバットコントロール。", "逆方向への安打 3本以上", 3.0, "本") { it.oppositeHits.toDouble() })
        list.add(badge("bat_pull", "引っ張り屋", B, BR, "インコースを力強く引っ張る鋭いスイング。", "引っ張り方向への安打 4本以上", 4.0, "本") { it.pullHits.toDouble() })
        list.add(badge("bat_center", "センター返し", B, SI, "基本に忠実なセンター方向への鋭い打球。", "センター方向への安打 4本以上", 4.0, "本") { it.centerHits.toDouble() })
        list.add(badge("bat_spray", "広角打法", B, GO, "左・中・右すべての方向へ打ち分ける職人技。", "左右中すべての方向へ安打（各1本以上）", 3.0, "方向") { listOf(it.pullHits, it.centerHits, it.oppositeHits).count { c -> c >= 1 }.toDouble() })
        list.add(badge("bat_infield_hit", "内野安打○", B, BR, "全力疾走で内野ゴロをヒットに変える気迫。", "内野安打 2本以上", 2.0, "本") { it.infieldHits.toDouble() })
        list.add(badge("bat_multi_hit", "マルチの達人", B, SI, "1試合で複数安打を量産する好調打者。", "マルチ安打（2安打以上）3試合", 3.0, "試合") { it.multiHitGames.toDouble() })
        list.add(badge("bat_three_hit", "猛打賞", B, GO, "1試合3安打以上の大暴れを見せた証。", "1試合3安打以上を 1試合達成", 1.0, "試合") { it.threeHitGames.toDouble() })
        list.add(badge("bat_streak_3", "連続試合安打", B, SI, "3試合連続でヒットを打ち続ける好調ぶり。", "3試合連続安打", 3.0, "試合連続") { it.maxHitStreak.toDouble() })
        list.add(badge("bat_rbi_10", "打点マシーン", B, SI, "味方を次々とホームへ還す頼もしい存在。", "10打点以上", 10.0, "打点") { (it.batterStats?.rbi ?: 0).toDouble() })
        list.add(badge("bat_liner", "弾道ライナー", B, SI, "野手の間を鋭く抜くライナー性の強い打球。", "ライナー率 25% 以上（打球8本以上）", 0.25, "%", minSample = { (it.batterStats?.totalBattedBalls ?: 0) >= 8 }) { it.batterStats?.lineDriveRate ?: 0.0 })
        list.add(badge("bat_bunt_hit", "バントヒット名人", B, SI, "相手の意表を突く絶妙なセーフティバント。", "バント安打 2本以上", 2.0, "本") { (it.batterStats?.buntHitCount ?: 0).toDouble() })
        return list
    }

    private fun buildRunningSmallBallBadges(): List<SpecialBadgeDefinition> {
        val list = ArrayList<SpecialBadgeDefinition>(16)
        list.add(badge("run_sb_bronze", "盗塁○", R, BR, "果敢なスタートで次の塁を奪う。", "盗塁 3個以上", 3.0, "盗塁") { (it.batterStats?.stolenBases ?: 0).toDouble() })
        list.add(badge("run_sb_silver", "盗塁◎", R, SI, "相手バッテリーを揺さぶる俊足ランナー。", "盗塁 10個以上", 10.0, "盗塁") { (it.batterStats?.stolenBases ?: 0).toDouble() })
        list.add(badge("run_sb_gold", "盗塁神", R, GO, "塁に出れば必ず走るチーム最強の韋駄天。", "盗塁 20個以上", 20.0, "盗塁") { (it.batterStats?.stolenBases ?: 0).toDouble() })
        list.add(badge("run_speedstar", "スピードスター", R, SI, "快足を飛ばして一気に三塁を陥れる。", "三塁打 2本以上", 2.0, "三塁打") { (it.batterStats?.triples ?: 0).toDouble() })
        list.add(badge("run_active", "積極走塁", R, BR, "常に次の塁を狙う積極的な走塁姿勢。", "1試合平均 0.5盗塁以上（4試合以上）", 0.5, "盗塁/試合", minSample = { it.gamesPlayed >= 4 }) {
            if (it.gamesPlayed > 0) (it.batterStats?.stolenBases ?: 0).toDouble() / it.gamesPlayed else 0.0
        })
        list.add(badge("run_runs_5", "ホームイン常連", R, BR, "何度もホームベースを踏みチームに得点をもたらす。", "5得点以上", 5.0, "得点") { (it.batterStats?.runs ?: 0).toDouble() })
        list.add(badge("run_runs_15", "ホームイン名人", R, SI, "チーム屈指の得点力を誇る生還のスペシャリスト。", "15得点以上", 15.0, "得点") { (it.batterStats?.runs ?: 0).toDouble() })
        list.add(badge("run_runs_30", "得点王クラス", R, GO, "30得点以上を叩き出したチームの得点源。", "30得点以上", 30.0, "得点") { (it.batterStats?.runs ?: 0).toDouble() })
        list.add(badge("run_bunt_bronze", "バント職人", R, BR, "確実にランナーを進める献身的な送りバント。", "犠打 2個以上", 2.0, "犠打") { (it.batterStats?.sacHits ?: 0).toDouble() })
        list.add(badge("run_bunt_silver", "犠打の達人", R, SI, "ここぞの場面で確実に決めるバントの名手。", "犠打 5個以上", 5.0, "犠打") { (it.batterStats?.sacHits ?: 0).toDouble() })
        list.add(badge("run_sac_fly", "犠飛の達人", R, SI, "外野深くへ打ち上げ確実に1点をもぎ取る。", "犠飛 2個以上", 2.0, "犠飛") { (it.batterStats?.sacFlies ?: 0).toDouble() })
        list.add(badge("run_obp_bronze", "出塁の鬼", R, BR, "ヒットでも四球でもしぶとく塁に出る。", "出塁率 .400 以上（10打席以上）", 0.400, "", minSample = { (it.batterStats?.pa ?: 0) >= 10 }) { it.batterStats?.obp ?: 0.0 })
        list.add(badge("run_obp_silver", "絶対出塁マン", R, SI, "2打席に1回以上出塁する驚異の出塁率。", "出塁率 .500 以上（15打席以上）", 0.500, "", minSample = { (it.batterStats?.pa ?: 0) >= 15 }) { it.batterStats?.obp ?: 0.0 })
        list.add(badge("run_chance_maker", "チャンスメーカー", R, SI, "足と得点力で打線に勢いをつける切り込み隊長。", "得点＋盗塁 12以上", 12.0, "ポイント") { ((it.batterStats?.runs ?: 0) + (it.batterStats?.stolenBases ?: 0)).toDouble() })
        list.add(badge("run_connector", "つなぎ役", R, BR, "四死球やバントで次の打者へチャンスをつなぐ。", "四死球＋犠打＋犠飛 8以上", 8.0, "回") {
            val b = it.batterStats
            ((b?.bbAndHbp ?: 0) + (b?.sacHits ?: 0) + (b?.sacFlies ?: 0)).toDouble()
        })
        list.add(badge("run_bb_k", "選球マスター", R, GO, "三振が少なく四死球が多い理想的なアプローチ。", "BB/K 1.50 以上（15打席以上）", 1.50, "", minSample = { (it.batterStats?.pa ?: 0) >= 15 }) {
            val b = it.batterStats
            when {
                b == null -> 0.0
                b.strikeouts == 0 -> if (b.bbAndHbp >= 5) 2.0 else 0.0
                else -> b.bbPerK ?: 0.0
            }
        })
        return list
    }

    private fun buildPitchingBadges(): List<SpecialBadgeDefinition> {
        val list = ArrayList<SpecialBadgeDefinition>(26)
        list.add(badge("pit_k_bronze", "奪三振の芽", P, BR, "キレのあるボールで三振を奪い始めた投手。", "奪三振 5個以上", 5.0, "奪三振") { (it.pitcherStats?.strikeouts ?: 0).toDouble() })
        list.add(badge("pit_k_silver", "ドクターK", P, SI, "次々と三振の山を築く本格派ピッチャー。", "奪三振 15個以上", 15.0, "奪三振") { (it.pitcherStats?.strikeouts ?: 0).toDouble() })
        list.add(badge("pit_k_gold", "奪三振マシン", P, GO, "打者を寄せ付けない圧倒的な奪三振能力。", "奪三振 30個以上", 30.0, "奪三振") { (it.pitcherStats?.strikeouts ?: 0).toDouble() })
        list.add(badge("pit_k_rate", "三振製造機", P, GO, "高い奪三振率でイニングを支配する。", "規定換算奪三振率 5.0 以上（5回以上）", 5.0, "", minSample = { (it.pitcherStats?.outsRecorded ?: 0) >= 15 }) { it.pitcherStats?.kPerBase ?: 0.0 })
        list.add(badge("pit_control_bronze", "コントロール○", P, BR, "四球を少なく抑えてテンポ良く投げる。", "規定換算与四球率 3.5 以下（3回以上）", 3.5, "", lowerIsBetter = true, minSample = { (it.pitcherStats?.outsRecorded ?: 0) >= 9 }) { it.pitcherStats?.bbPerBase ?: 99.0 })
        list.add(badge("pit_control_silver", "精密機械", P, SI, "狙ったコースに正確に投げ込む抜群の制球力。", "規定換算与四球率 2.0 以下（5回以上）", 2.0, "", lowerIsBetter = true, minSample = { (it.pitcherStats?.outsRecorded ?: 0) >= 15 }) { it.pitcherStats?.bbPerBase ?: 99.0 })
        list.add(badge("pit_k_bb_gold", "針の穴を通す制球", P, GO, "奪三振と制球力を高次元で両立する。", "K/BB 3.0 以上（5回以上）", 3.0, "", minSample = { (it.pitcherStats?.outsRecorded ?: 0) >= 15 }) {
            val p = it.pitcherStats
            when {
                p == null -> 0.0
                p.walks == 0 -> if (p.strikeouts >= 5) 4.0 else 0.0
                else -> p.kPerBb ?: 0.0
            }
        })
        list.add(badge("pit_games_5", "頼れる投手陣", P, BR, "多くの試合でマウンドを任される信頼の証。", "登板 5試合以上", 5.0, "登板") { (it.pitcherStats?.games ?: 0).toDouble() })
        list.add(badge("pit_iron_arm", "鉄腕", P, SI, "チームを支え続けるタフなマウンド経験。", "登板 10試合以上", 10.0, "登板") { (it.pitcherStats?.games ?: 0).toDouble() })
        list.add(badge("pit_inning_10", "イニングイーター", P, BR, "長いイニングを投げ抜くスタミナの持ち主。", "投球回 10回以上", 10.0, "回") { it.pitcherStats?.inningsPitched ?: 0.0 })
        list.add(badge("pit_inning_25", "スタミナお化け", P, SI, "シーズンを通してチーム最多級のイニングを消化。", "投球回 25回以上", 25.0, "回") { it.pitcherStats?.inningsPitched ?: 0.0 })
        list.add(badge("pit_complete_game", "完投マン", P, GO, "試合開始から最後まで1人でマウンドを守り抜いた。", "完投 1試合以上", 1.0, "試合") { it.completeGames.toDouble() })
        list.add(badge("pit_shutout", "完封", P, GO, "相手打線をゼロに封じ込めた完璧な投球。", "完封 1試合以上", 1.0, "試合") { it.shutouts.toDouble() })
        list.add(badge("pit_scoreless_relief", "無失点リリーフ", P, SI, "途中登板からしっかりゼロに抑える救援力。", "無失点リリーフ 2試合以上", 2.0, "試合") { it.scorelessReliefGames.toDouble() })
        list.add(badge("pit_closer", "守護神", P, GO, "最終回のマウンドを無失点で締めくくるクローザー。", "最終回無失点締め 2試合以上", 2.0, "試合") { it.saveLikeGames.toDouble() })
        list.add(badge("pit_firefighter", "火消し役", P, SI, "得点圏のピンチを無失点で切り抜ける度胸。", "得点圏ピンチ無失点切り抜け 2回以上", 2.0, "回") { it.pinchEscapeCount.toDouble() })
        list.add(badge("pit_pinch_gold", "ピンチ○", P, GO, "背負ったピンチほど力を発揮する強いハート。", "得点圏ピンチ無失点切り抜け 5回以上", 5.0, "回") { it.pinchEscapeCount.toDouble() })
        list.add(badge("pit_contact", "打たせて取る", P, SI, "少ない球数でテンポ良く打者を打ち取る。", "1打者平均 3.5球以下（打者15人以上）", 3.5, "球", lowerIsBetter = true, minSample = { (it.pitcherStats?.trackedBattersFaced ?: 0) >= 15 }) { it.pitcherStats?.pitchesPerBatter ?: 99.0 })
        list.add(badge("pit_groundball", "ゴロピッチャー", P, SI, "重い球質で内野ゴロの山を築く。", "ゴロ/フライ比 1.5 以上（アウト6個以上）", 1.5, "", minSample = { val p = it.pitcherStats; p != null && (p.groundOuts + p.flyOuts) >= 6 }) {
            val p = it.pitcherStats
            when {
                p == null -> 0.0
                p.flyOuts == 0 -> if (p.groundOuts >= 6) 3.0 else 0.0
                else -> p.goAoRatio ?: 0.0
            }
        })
        list.add(badge("pit_first_strike", "初球ストライク○", P, SI, "初球から積極的にストライクを取り優位に立つ。", "初球ストライク率 60% 以上（打者12人以上）", 0.60, "%", minSample = { (it.pitcherStats?.trackedBattersFaced ?: 0) >= 12 }) { it.pitcherStats?.firstPitchStrikeRate ?: 0.0 })
        list.add(badge("pit_strike_leader", "ストライク先行", P, BR, "ストライクゾーンへテンポ良く投げ込む。", "ストライク率 60% 以上（30球以上）", 0.60, "%", minSample = { (it.pitcherStats?.trackedPitches ?: 0) >= 30 }) { it.pitcherStats?.strikeRate ?: 0.0 })
        list.add(badge("pit_eco", "省エネ投法", P, SI, "少ない球数でイニングをまとめる効率的なピッチング。", "1イニング平均 15球以下（5回以上）", 15.0, "球", lowerIsBetter = true, minSample = { val p = it.pitcherStats; p != null && p.outsRecorded >= 15 && p.pitchCount > 0 }) { it.pitcherStats?.pitchesPerInning ?: 99.0 })
        list.add(badge("pit_whip_silver", "ランナーを出さない男", P, SI, "ヒットも四球も許さない安定した投球内容。", "WHIP 1.20 以下（5回以上）", 1.20, "", lowerIsBetter = true, minSample = { (it.pitcherStats?.outsRecorded ?: 0) >= 15 }) { it.pitcherStats?.whip ?: 99.0 })
        list.add(badge("pit_era_silver", "安定感抜群", P, SI, "試合をしっかり作る頼もしい先発・リリーフ。", "防御率 3.00 以下（7回換算・5回以上）", 3.00, "", lowerIsBetter = true, minSample = { (it.pitcherStats?.outsRecorded ?: 0) >= 15 }) {
            val era = it.pitcherStats?.era ?: return@badge 99.0
            era * (7.0 / it.baseInnings.coerceAtLeast(1).toDouble())
        })
        list.add(badge("pit_ace", "エースの風格", P, GO, "チームのエースにふさわしい圧倒的な防御率。", "防御率 2.00 以下（7回換算・10回以上）", 2.00, "", lowerIsBetter = true, minSample = { (it.pitcherStats?.outsRecorded ?: 0) >= 30 }) {
            val era = it.pitcherStats?.era ?: return@badge 99.0
            era * (7.0 / it.baseInnings.coerceAtLeast(1).toDouble())
        })
        list.add(badge("pit_scoreless_start", "ゼロ行進", P, SI, "先発マウンドで無失点の快投を披露した。", "無失点先発登板 1試合以上", 1.0, "試合") { it.scorelessStarts.toDouble() })
        return list
    }

    private fun buildDefenseBatteryBadges(): List<SpecialBadgeDefinition> {
        val list = ArrayList<SpecialBadgeDefinition>(16)
        list.add(badge("def_no_error_bronze", "堅実なグラブさばき", D, BR, "丁寧な捕球と送球で無失策試合を重ねる。", "無失策試合 3試合以上", 3.0, "試合") { it.errorlessGames.toDouble() })
        list.add(badge("def_craftsman", "守備職人", D, SI, "どんな打球も確実にさばく安心感抜群の守備。", "無失策試合 8試合以上", 8.0, "試合") { it.errorlessGames.toDouble() })
        list.add(badge("def_errorless_streak", "無失策継続", D, GO, "連続して無失策を守り続ける集中力。", "5試合連続無失策", 5.0, "試合連続") { it.maxErrorlessStreak.toDouble() })
        list.add(badge("def_iron_wall", "鉄壁の守り", D, GO, "多くの試合でほとんどエラーをしない鉄壁守備。", "10試合以上出場で失策 1個以下", 1.0, "失策", lowerIsBetter = true, minSample = { it.gamesPlayed >= 10 }) { it.defensiveErrors.toDouble() })
        list.add(badge("def_util_2", "ユーティリティ", D, BR, "複数ポジションをこなす器用な選手。", "2ポジション以上で出場", 2.0, "ポジ") { it.positionsPlayed.size.toDouble() })
        list.add(badge("def_util_3", "スーパーユーティリティ", D, SI, "チームの穴をどこでも埋められる万能選手。", "3ポジション以上で出場", 3.0, "ポジ") { it.positionsPlayed.size.toDouble() })
        list.add(badge("def_util_5", "万能プレイヤー", D, GO, "5ポジション以上を守りこなす野球センス。", "5ポジション以上で出場", 5.0, "ポジ") { it.positionsPlayed.size.toDouble() })
        list.add(badge("def_all_pos", "全ポジ制覇", D, GO, "全9ポジションすべてで出場した伝説のオールラウンダー。", "9ポジションすべてで出場", 9.0, "ポジ") { it.positionsPlayed.size.toDouble() })
        list.add(badge("def_assist_bronze", "好送球", D, BR, "正確なスローイングでアウトを積み重ねる。", "補殺（送球アウト関与）3回以上", 3.0, "補殺") { it.assists.toDouble() })
        list.add(badge("def_assist_silver", "レーザービーム", D, SI, "強肩と正確な送球でランナーを釘付けにする。", "補殺（送球アウト関与）10回以上", 10.0, "補殺") { it.assists.toDouble() })
        list.add(badge("def_of_assist", "好返球", D, GO, "外野からの鋭いバックホームで走者を刺した。", "外野からの補殺 1回以上", 1.0, "回") { it.outfieldAssists.toDouble() })
        list.add(badge("def_dp", "併殺職人", D, GO, "華麗な連係でダブルプレーを完成させる。", "併殺関与 1回以上", 1.0, "回") { it.doublePlays.toDouble() })
        list.add(badge("def_cs_assist", "盗塁阻止○", D, SI, "鋭い送球で相手の盗塁を阻止する強肩捕手。", "捕手として盗塁阻止 1回以上", 1.0, "回") { it.caughtStealingAssists.toDouble() })
        list.add(badge("def_catcher_partner", "女房役", D, SI, "扇の要として投手をリードしチームをまとめる。", "捕手として 3試合以上出場", 3.0, "試合") { it.catcherGames.toDouble() })
        list.add(badge("def_infield_core", "内野の要", D, SI, "内野陣の中心としてチームを支える。", "内野手として 5試合以上出場", 5.0, "試合") { it.infieldGames.toDouble() })
        list.add(badge("def_outfield_guardian", "外野の守護神", D, SI, "広い守備範囲で外野のフライをことごとく捕る。", "外野手として 5試合以上出場", 5.0, "試合") { it.outfieldGames.toDouble() })
        return list
    }

    private fun buildEffortMilestoneBadges(): List<SpecialBadgeDefinition> {
        val list = ArrayList<SpecialBadgeDefinition>(20)
        list.add(badge("eff_attend_bronze", "練習の虫", E, BR, "コツコツと活動に参加し続ける努力家。", "活動出席 5回以上", 5.0, "回") { it.attendanceCount.toDouble() })
        list.add(badge("eff_attend_silver", "出席リーダー", E, SI, "誰よりもグラウンドに立ち続けるチームの模範。", "活動出席 15回以上", 15.0, "回") { it.attendanceCount.toDouble() })
        list.add(badge("eff_attend_gold", "皆勤マン", E, GO, "高い出席率でチーム活動を支える皆勤賞。", "出席率 90% 以上（対象5回以上）", 0.90, "%", minSample = { it.attendanceTotalEvents >= 5 }) { it.attendanceRate })
        list.add(badge("eff_rising", "急成長中", E, SI, "直近の試合で成績が大きく伸びている成長株。", "直近成績が上昇トレンド", 1.0, "") { if (it.isRisingTrend) 1.0 else 0.0 })
        list.add(badge("eff_first_hit", "初ヒット", E, BR, "記念すべき1本目のヒットを放った証。", "安打 1本以上", 1.0, "安打") { (it.batterStats?.hits ?: 0).toDouble() })
        list.add(badge("eff_first_rbi", "初打点", E, BR, "自分のバットで初めてチームに得点をもたらした。", "打点 1以上", 1.0, "打点") { (it.batterStats?.rbi ?: 0).toDouble() })
        list.add(badge("eff_first_xbh", "初長打", E, BR, "二塁打以上の大きな一打を記録した記念。", "長打（二塁打以上）1本以上", 1.0, "長打") { it.extraBaseHits.toDouble() })
        list.add(badge("eff_first_hr", "初本塁打", E, SI, "忘れられない記念のホームランを記録。", "本塁打 1本以上", 1.0, "本塁打") { (it.batterStats?.homeRuns ?: 0).toDouble() })
        list.add(badge("eff_first_sb", "初盗塁", E, BR, "勇気あるスタートで初盗塁を決めた。", "盗塁 1個以上", 1.0, "盗塁") { (it.batterStats?.stolenBases ?: 0).toDouble() })
        list.add(badge("eff_first_pitch", "初登板", E, BR, "初めてピッチャーマウンドに立った記念。", "投手として 1試合以上登板", 1.0, "登板") { (it.pitcherStats?.games ?: 0).toDouble() })
        list.add(badge("eff_first_k", "初奪三振", E, BR, "初めて打者から三振を奪った快感の証。", "奪三振 1個以上", 1.0, "奪三振") { (it.pitcherStats?.strikeouts ?: 0).toDouble() })
        list.add(badge("eff_first_bb", "初四球", E, BR, "よくボールを見て四球で出塁した記念。", "四球 1個以上", 1.0, "四球") { (it.batterStats?.walks ?: 0).toDouble() })
        list.add(badge("eff_first_run", "初得点", E, BR, "初めてホームベースを踏んだ嬉しい1点。", "得点 1以上", 1.0, "得点") { (it.batterStats?.runs ?: 0).toDouble() })
        list.add(badge("eff_first_sac", "初犠打", E, BR, "チームのために初めて送りバントを決めた。", "犠打 1個以上", 1.0, "犠打") { (it.batterStats?.sacHits ?: 0).toDouble() })
        list.add(badge("eff_games_5", "5試合出場", E, BR, "5試合に出場し試合経験を積んだ証。", "5試合以上出場", 5.0, "試合") { it.gamesPlayed.toDouble() })
        list.add(badge("eff_games_10", "10試合出場", E, BR, "二桁試合出場を達成したレギュラー候補。", "10試合以上出場", 10.0, "試合") { it.gamesPlayed.toDouble() })
        list.add(badge("eff_games_20", "20試合出場", E, SI, "20試合に出場したチームの主力メンバー。", "20試合以上出場", 20.0, "試合") { it.gamesPlayed.toDouble() })
        list.add(badge("eff_games_30", "30試合出場", E, SI, "30試合の経験を重ねた頼れるベテラン。", "30試合以上出場", 30.0, "試合") { it.gamesPlayed.toDouble() })
        list.add(badge("eff_games_50", "50試合出場", E, GO, "50試合出場の偉業を達成した鉄人プレイヤー。", "50試合以上出場", 50.0, "試合") { it.gamesPlayed.toDouble() })
        list.add(badge("eff_season_complete", "シーズン完走", E, GO, "対象期間の試合のほとんどに出場し走り抜いた。", "チーム試合の 80% 以上に出場（5試合以上）", 0.80, "%", minSample = { it.seasonGamesTotal >= 5 }) {
            if (it.seasonGamesTotal > 0) (it.gamesPlayed.toDouble() / it.seasonGamesTotal).coerceAtMost(1.0) else 0.0
        })
        return list
    }

    private fun negativeBadge(
        id: String,
        name: String,
        category: SpecialBadgeCategory,
        description: String,
        conditionSummary: String,
        improvementAdvice: String,
        targetValue: Double,
        unit: String,
        lowerIsBetter: Boolean = false,
        minSample: ((PlayerAbilityInput) -> Boolean)? = null,
        evaluator: (PlayerAbilityInput) -> Double
    ): SpecialBadgeDefinition = SpecialBadgeDefinition(
        id = id,
        name = name,
        category = category,
        tier = BadgeTier.BRONZE,
        description = description,
        conditionSummary = conditionSummary,
        targetValue = targetValue,
        unit = unit,
        lowerIsBetter = lowerIsBetter,
        isNegative = true,
        improvementAdvice = improvementAdvice,
        minSampleEvaluator = minSample,
        evaluator = evaluator
    )

    private fun buildNegativeBadges(): List<SpecialBadgeDefinition> {
        val list = ArrayList<SpecialBadgeDefinition>(10)
        list.add(negativeBadge("neg_strikeout_prone", "三振が多め", B, "三振の割合が高めになっています。", "三振率 30% 以上（10打席以上）", "2ストライク後はコンパクトに当てていく意識を持ってみよう。", 0.30, "%", minSample = { (it.batterStats?.pa ?: 0) >= 10 }) { it.batterStats?.kRate ?: 0.0 })
        list.add(negativeBadge("neg_called_k", "見逃し三振多め", B, "手が出ずに見逃し三振になる場面が多めです。", "見逃し三振 3回以上かつ三振の50%以上", "際どいコースはファウルで粘る気持ちで積極的に振ってみよう。", 3.0, "回", minSample = {
            val b = it.batterStats
            val hasEnough = b != null && b.strikeouts > 0
            hasEnough && b.calledStrikeouts * 2 >= b.strikeouts
        }) { (it.batterStats?.calledStrikeouts ?: 0).toDouble() })
        list.add(negativeBadge("neg_low_walk", "早打ち傾向", B, "四死球が少なくボール球に手が出やすい傾向です。", "15打席以上で四死球 1個以下かつ出塁率 .250 未満", "ストライクゾーンをしっかり見極めて、甘い球を待ってみよう。", 1.0, "個", lowerIsBetter = true, minSample = { val b = it.batterStats; b != null && b.pa >= 15 && (b.obp ?: 1.0) < 0.250 }) { (it.batterStats?.bbAndHbp ?: 99).toDouble() })
        list.add(negativeBadge("neg_risp_cold", "得点圏で力み気味", B, "チャンスの場面で本来の打撃が出しきれていません。", "得点圏打率 .150 以下（6打数以上）", "チャンスほど深呼吸して、センター返しのシンプルなスイングを心がけよう。", 0.150, "", lowerIsBetter = true, minSample = { (it.batterStats?.rispAb ?: 0) >= 6 }) { it.batterStats?.rispAvg ?: 1.0 })
        list.add(negativeBadge("neg_walks_prone", "四球が多め", P, "与四球が多くランナーを溜めやすい傾向です。", "規定換算与四球率 5.0 以上（3回以上）", "ストライクゾーンへテンポよく投げ込むリズムを意識してみよう。", 5.0, "", minSample = { (it.pitcherStats?.outsRecorded ?: 0) >= 9 }) { it.pitcherStats?.bbPerBase ?: 0.0 })
        list.add(negativeBadge("neg_wild_pitch", "暴投が多め", P, "ワイルドピッチで進塁を許す場面が多めです。", "暴投 3個以上", "力みすぎず、リリースポイントを一定にするキャッチボールを意識しよう。", 3.0, "回") { (it.pitcherStats?.wildPitches ?: 0).toDouble() })
        list.add(negativeBadge("neg_first_ball", "初球ボール多め", P, "初球からボール先行になりやすい傾向です。", "初球ストライク率 40% 未満（打者12人以上）", "1球目から思い切ってストライクを取りにいくと投球が楽になるよ。", 0.399, "%", lowerIsBetter = true, minSample = { (it.pitcherStats?.trackedBattersFaced ?: 0) >= 12 }) { it.pitcherStats?.firstPitchStrikeRate ?: 1.0 })
        list.add(negativeBadge("neg_high_pitch_per_inning", "球数がかさみ気味", P, "1イニングあたりの投球数が多めになっています。", "1回平均 23球以上（5回以上）", "コーナーを狙いすぎず、打たせて取るテンポも混ぜてみよう。", 23.0, "球", minSample = { val p = it.pitcherStats; p != null && p.outsRecorded >= 15 && p.pitchCount > 0 }) { it.pitcherStats?.pitchesPerInning ?: 0.0 })
        list.add(negativeBadge("neg_errors_prone", "失策が多め", D, "守備でのエラーが少し目立っています。", "5試合以上出場で失策 4個以上", "正面に入って低い姿勢で捕球し、落ち着いてステップして送球しよう。", 4.0, "失策", minSample = { it.gamesPlayed >= 5 }) { it.defensiveErrors.toDouble() })
        list.add(negativeBadge("neg_passed_ball", "捕逸が多め", D, "パスボールで後ろへ逸らす場面が多めです。", "捕逸 3個以上", "ワンバウンドを体で正面に止めるブロッキング練習を重ねよう。", 3.0, "回") { it.catcherPassedBalls.toDouble() })
        return list
    }

    val allBadges: List<SpecialBadgeDefinition> by lazy {
        buildBattingBadges() +
            buildRunningSmallBallBadges() +
            buildPitchingBadges() +
            buildDefenseBatteryBadges() +
            buildEffortMilestoneBadges()
    }

    val negativeBadges: List<SpecialBadgeDefinition> by lazy {
        buildNegativeBadges()
    }
}
