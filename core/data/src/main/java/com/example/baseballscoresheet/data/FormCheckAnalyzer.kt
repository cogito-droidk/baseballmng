package com.example.baseballscoresheet.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * 真横撮影の 2D 骨格データから打撃・投球フォームを診断する純粋ロジック。
 * 点数や偏差値は出さず、行動に繋がる 3 段階評価（GOOD / OK / FOCUS）と
 * 今回の1ポイント（focusItem）を返す。
 */
object FormCheckAnalyzer {
    private const val MIN_VISIBILITY = 0.25f
    private const val MIN_HEIGHT_SPAN = 0.08f
    private const val MAX_RECORDS_PER_BUCKET = 5

    // 打撃チェック項目の優先度（数値が大きいほど優先）
    private const val BATTING_PRIORITY_HEAD = 90
    private const val BATTING_PRIORITY_AXIS = 85
    private const val BATTING_PRIORITY_TOP = 80
    private const val BATTING_PRIORITY_SEQUENCE = 75
    private const val BATTING_PRIORITY_STRIDE = 70
    private const val BATTING_PRIORITY_FOLLOW = 60

    // 投球チェック項目の優先度（ケガ予防を最優先）
    private const val PITCHING_PRIORITY_ELBOW = 100
    private const val PITCHING_PRIORITY_TOP_COMPLETE = 90
    private const val PITCHING_PRIORITY_STRIDE = 75
    private const val PITCHING_PRIORITY_GLOVE_PULL = 70
    private const val PITCHING_PRIORITY_FRONT_KNEE = 65
    private const val PITCHING_PRIORITY_BALANCE = 55

    /** フォームチェック記録を保存用に整形する（選手×モードごとに最新5件保持）。 */
    fun upsertRecord(
        existing: List<FormCheckRecord>,
        newRecord: FormCheckRecord
    ): List<FormCheckRecord> {
        val withoutSameId = existing.filterNot { it.id == newRecord.id }
        val combined = listOf(newRecord) + withoutSameId
        val grouped = combined.groupBy { it.playerId to it.mode }
        return grouped.values
            .flatMap { bucket ->
                bucket.sortedByDescending { it.measuredAt }
                    .take(MAX_RECORDS_PER_BUCKET)
            }
            .sortedByDescending { it.measuredAt }
    }

    /** 指定モードで骨格フレーム列を診断する。 */
    fun analyze(mode: FormCheckMode, frames: List<PoseFrame>): FormCheckDiagnosis {
        val sorted = frames.sortedBy { it.timeMs }
        val items = when (mode) {
            FormCheckMode.BATTING -> analyzeBatting(sorted)
            FormCheckMode.PITCHING -> analyzePitching(sorted)
        }
        val focusItem = selectFocusItem(mode, items)
        return FormCheckDiagnosis(
            mode = mode,
            focusItem = focusItem,
            items = items
        )
    }

    /** 今回の1ポイントを選出する。FOCUS の中で priority 最大、なければ褒めメッセージ。 */
    fun selectFocusItem(mode: FormCheckMode, items: List<FormCheckItemResult>): FormCheckItemResult {
        val topFocus = items
            .filter { it.rating == FormCheckRating.FOCUS }
            .maxByOrNull { it.priority }
        if (topFocus != null) return topFocus

        val firstGood = items.firstOrNull { it.rating == FormCheckRating.GOOD } ?: items.firstOrNull()
        val keyFrameMs = firstGood?.keyFrameMs ?: 0L
        val goodTitles = items.filter { it.rating == FormCheckRating.GOOD }.take(2).joinToString("・") { it.title }
        val summary = if (goodTitles.isNotEmpty()) {
            "「$goodTitles」など基本がしっかりできています。"
        } else {
            "大きな崩れは見当たりません。この調子で続けましょう。"
        }
        val cue = when (mode) {
            FormCheckMode.BATTING -> "今の良いスイングをそのままくり返して、気持ちよく振り切ろう！"
            FormCheckMode.PITCHING -> "ひじの高さとバランスを保ったまま、リラックスして投げよう！"
        }
        return FormCheckItemResult(
            key = "all_good_summary",
            title = "とても良いフォームです",
            rating = FormCheckRating.GOOD,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = keyFrameMs,
            priority = 0
        )
    }

    /** 基準となる身長スパン（鼻〜足首 または 肩〜足首）を推定する。 */
    fun estimateBodyHeight(frames: List<PoseFrame>): Float? {
        val heights = frames.mapNotNull { frame ->
            val anklesY = listOfNotNull(
                frame.point(FormCheckLandmarks.LEFT_ANKLE)?.y,
                frame.point(FormCheckLandmarks.RIGHT_ANKLE)?.y
            )
            if (anklesY.isEmpty()) return@mapNotNull null
            val bottomY = anklesY.maxOrNull() ?: return@mapNotNull null
            val noseY = frame.point(FormCheckLandmarks.NOSE)?.y
            val shoulderY = frame.midpoint(FormCheckLandmarks.LEFT_SHOULDER, FormCheckLandmarks.RIGHT_SHOULDER)?.y
            val topY = when {
                noseY != null -> noseY
                shoulderY != null -> shoulderY - (bottomY - shoulderY) * 0.22f
                else -> return@mapNotNull null
            }
            val span = bottomY - topY
            span.takeIf { it >= MIN_HEIGHT_SPAN }
        }.sorted()
        return heights.takeIf { it.isNotEmpty() }?.let { it[it.size / 2] }
    }

    /** 頭のブレ基準線として使う鼻Y座標の中央値を返す。 */
    fun estimateBaselineNoseY(frames: List<PoseFrame>): Float? {
        val ys = frames.mapNotNull { it.point(FormCheckLandmarks.NOSE)?.y }.sorted()
        return ys.takeIf { it.isNotEmpty() }?.let { it[it.size / 2] }
    }

    private fun analyzeBatting(frames: List<PoseFrame>): List<FormCheckItemResult> {
        if (frames.size < 2) {
            return battingFallback(frames.firstOrNull()?.timeMs ?: 0L)
        }
        val bodyHeight = estimateBodyHeight(frames)
        val defaultMs = frames[frames.size / 2].timeMs

        // 足幅ピーク（踏み込み着地〜インパクト付近の基準フレーム）
        val maxStrideFrame = frames.maxByOrNull { it.ankleDistanceX() ?: -1f } ?: frames[frames.size / 2]
        val strideIdx = frames.indexOf(maxStrideFrame).coerceAtLeast(0)
        val impactIdx = (strideIdx + (frames.size - strideIdx) / 3).coerceIn(0, frames.lastIndex)
        val followIdx = (impactIdx + (frames.size - impactIdx) / 2).coerceIn(0, frames.lastIndex)

        val headItem = evaluateHeadStability(
            key = "batting_head",
            title = "頭のブレ（目線の安定）",
            frames = frames,
            bodyHeight = bodyHeight,
            priority = BATTING_PRIORITY_HEAD,
            goodCue = "目線がぶれず、ボールをよく見れています！",
            okCue = "頭の高さはまずまず。あごを少し引いて振ろう！",
            focusCue = "打つときに頭が上下しないよう、目線を同じ高さにキープしよう！"
        )

        val topItem = evaluateBattingTop(frames, maxStrideFrame, bodyHeight, defaultMs)
        val axisItem = evaluateBattingAxis(frames[impactIdx], defaultMs)
        val strideItem = evaluateStrideWidth(
            key = "batting_stride",
            title = "ステップ幅（土台の安定）",
            frame = maxStrideFrame,
            bodyHeight = bodyHeight,
            idealMin = 0.45f,
            idealMax = 0.60f,
            okMin = 0.35f,
            okMax = 0.72f,
            priority = BATTING_PRIORITY_STRIDE,
            goodCue = "力強いちょうどいいステップ幅で土台が安定しています！",
            shortCue = "もう半歩だけ前に踏み出して、下半身で力を受け止めよう！",
            wideCue = "踏み出しが少し広め。バランスよく立てる幅に調整しよう！"
        )
        val sequenceItem = evaluateBattingSequence(frames, defaultMs)
        val followItem = evaluateBattingFollow(frames.subList(followIdx, frames.size), bodyHeight, frames[followIdx].timeMs)

        return listOf(headItem, topItem, axisItem, strideItem, sequenceItem, followItem)
    }

    private fun analyzePitching(frames: List<PoseFrame>): List<FormCheckItemResult> {
        if (frames.size < 2) {
            return pitchingFallback(frames.firstOrNull()?.timeMs ?: 0L)
        }
        val bodyHeight = estimateBodyHeight(frames)
        val defaultMs = frames[frames.size / 2].timeMs

        // 投球側（より高く・速く手首が動く側）とグラブ側を自動推定
        val isRightThrowing = detectThrowingSideIsRight(frames)
        val tShoulder = if (isRightThrowing) FormCheckLandmarks.RIGHT_SHOULDER else FormCheckLandmarks.LEFT_SHOULDER
        val tElbow = if (isRightThrowing) FormCheckLandmarks.RIGHT_ELBOW else FormCheckLandmarks.LEFT_ELBOW
        val tWrist = if (isRightThrowing) FormCheckLandmarks.RIGHT_WRIST else FormCheckLandmarks.LEFT_WRIST
        val gShoulder = if (isRightThrowing) FormCheckLandmarks.LEFT_SHOULDER else FormCheckLandmarks.RIGHT_SHOULDER
        val gElbow = if (isRightThrowing) FormCheckLandmarks.LEFT_ELBOW else FormCheckLandmarks.RIGHT_ELBOW
        val fHip = if (isRightThrowing) FormCheckLandmarks.LEFT_HIP else FormCheckLandmarks.RIGHT_HIP
        val fKnee = if (isRightThrowing) FormCheckLandmarks.LEFT_KNEE else FormCheckLandmarks.RIGHT_KNEE
        val fAnkle = if (isRightThrowing) FormCheckLandmarks.LEFT_ANKLE else FormCheckLandmarks.RIGHT_ANKLE

        val landingFrame = frames.maxByOrNull { it.ankleDistanceX() ?: -1f } ?: frames[frames.size / 2]
        val landingIdx = frames.indexOf(landingFrame).coerceAtLeast(0)
        val releaseIdx = (landingIdx + (frames.size - landingIdx) / 2).coerceIn(landingIdx, frames.lastIndex)
        val accelFrames = frames.subList(landingIdx, (releaseIdx + 1).coerceAtMost(frames.size))
        val followStartIdx = releaseIdx.coerceIn(0, frames.lastIndex)
        val followFrames = frames.subList(followStartIdx, frames.size)

        val elbowItem = evaluatePitchingElbowHeight(
            accelFrames = accelFrames,
            tShoulder = tShoulder,
            tElbow = tElbow,
            bodyHeight = bodyHeight,
            fallbackMs = landingFrame.timeMs
        )
        val topCompleteItem = evaluatePitchingTopComplete(
            landingFrame = landingFrame,
            tShoulder = tShoulder,
            tWrist = tWrist,
            bodyHeight = bodyHeight
        )
        val strideItem = evaluateStrideWidth(
            key = "pitching_stride",
            title = "踏み出し幅（体重移動）",
            frame = landingFrame,
            bodyHeight = bodyHeight,
            idealMin = 0.65f,
            idealMax = 0.80f,
            okMin = 0.52f,
            okMax = 0.90f,
            priority = PITCHING_PRIORITY_STRIDE,
            goodCue = "力強い踏み出し幅で、体重移動がスムーズです！",
            shortCue = "キャッチャー方向にもう半歩踏み出して体重を運ぼう！",
            wideCue = "踏み出しが少し広め。前足で踏ん張れる幅に整えよう！"
        )
        val gloveItem = evaluatePitchingGlovePull(
            frame = frames[releaseIdx],
            gShoulder = gShoulder,
            gElbow = gElbow,
            bodyHeight = bodyHeight,
            fallbackMs = defaultMs
        )
        val kneeItem = evaluatePitchingFrontKnee(
            landingFrame = landingFrame,
            releaseFrame = frames[releaseIdx],
            fHip = fHip,
            fKnee = fKnee,
            fAnkle = fAnkle
        )
        val balanceItem = evaluateHeadStability(
            key = "pitching_balance",
            title = "投げ終わりのバランス",
            frames = followFrames,
            bodyHeight = bodyHeight,
            priority = PITCHING_PRIORITY_BALANCE,
            goodCue = "投げ終わりまで頭と軸が安定しています！",
            okCue = "バランスはまずまず。投げ終わってピタッと止まってみよう！",
            focusCue = "投げ終わったあとも体がつぶれないよう、その場で1秒止まってみよう！"
        )

        return listOf(elbowItem, topCompleteItem, strideItem, gloveItem, kneeItem, balanceItem)
    }

    private fun evaluateHeadStability(
        key: String,
        title: String,
        frames: List<PoseFrame>,
        bodyHeight: Float?,
        priority: Int,
        goodCue: String,
        okCue: String,
        focusCue: String
    ): FormCheckItemResult {
        val noseYs = frames.mapNotNull { frame ->
            frame.point(FormCheckLandmarks.NOSE)?.y?.let { frame.timeMs to it }
        }
        if (noseYs.size < 2 || bodyHeight == null) {
            return FormCheckItemResult(
                key = key,
                title = title,
                rating = FormCheckRating.OK,
                summary = "頭の検出フレームが少ないため参考判定です。",
                coachingCue = "真横から全身が映るように撮影すると、より正確にチェックできます。",
                keyFrameMs = frames.firstOrNull()?.timeMs ?: 0L,
                priority = priority
            )
        }
        val minPair = noseYs.minByOrNull { it.second } ?: noseYs.first()
        val maxPair = noseYs.maxByOrNull { it.second } ?: noseYs.first()
        val ratio = (maxPair.second - minPair.second) / bodyHeight
        val (rating, summary, cue) = when {
            ratio <= 0.08f -> Triple(
                FormCheckRating.GOOD,
                "頭の上下のブレが少なく安定しています。",
                goodCue
            )
            ratio <= 0.14f -> Triple(
                FormCheckRating.OK,
                "少し上下動がありますが、大きくは崩れていません。",
                okCue
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                "動作中の頭の上下動がやや大きくなっています。",
                focusCue
            )
        }
        return FormCheckItemResult(
            key = key,
            title = title,
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = maxPair.first,
            priority = priority
        )
    }

    private fun evaluateBattingTop(
        frames: List<PoseFrame>,
        strideFrame: PoseFrame,
        bodyHeight: Float?,
        fallbackMs: Long
    ): FormCheckItemResult {
        val useLeft = frames.firstOrNull()?.point(FormCheckLandmarks.LEFT_WRIST)?.let { true } ?: false
        val lWrist = strideFrame.point(FormCheckLandmarks.LEFT_WRIST)
        val rWrist = strideFrame.point(FormCheckLandmarks.RIGHT_WRIST)
        val lShoulder = strideFrame.point(FormCheckLandmarks.LEFT_SHOULDER)
        val rShoulder = strideFrame.point(FormCheckLandmarks.RIGHT_SHOULDER)
        val hasWrist = lWrist != null || rWrist != null
        val hasShoulder = lShoulder != null || rShoulder != null
        if (!hasWrist || !hasShoulder || bodyHeight == null) {
            return FormCheckItemResult(
                key = "batting_top",
                title = "トップ（割れ）の位置",
                rating = FormCheckRating.OK,
                summary = "手首または肩が一部映っていないため参考判定です。",
                coachingCue = "踏み込んだときもグリップを肩の近くに置いておこう！",
                keyFrameMs = strideFrame.timeMs.takeIf { it > 0L } ?: fallbackMs,
                priority = BATTING_PRIORITY_TOP
            )
        }
        // 両手首のうち高い方（yが小さい方）をトップの基準手首として確認
        val topWrist = listOfNotNull(lWrist, rWrist).minByOrNull { it.y } ?: if (useLeft) lWrist else rWrist
        val refShoulder = listOfNotNull(lShoulder, rShoulder).minByOrNull { it.y }
        val deltaY = if (topWrist != null && refShoulder != null) (refShoulder.y - topWrist.y) / bodyHeight else 0f
        val (rating, summary, cue) = when {
            deltaY >= -0.02f -> Triple(
                FormCheckRating.GOOD,
                "踏み込み時にグリップが肩の近くの高い位置に残っています。",
                "いい割れができています！そのまま鋭く振り出そう！"
            )
            deltaY >= -0.09f -> Triple(
                FormCheckRating.OK,
                "トップは概ね作れていますが、少し手が下がり気味です。",
                "踏み込む前に手をほんの少し耳の近くに置いておこう！"
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                "踏み込み時に手が肩より低く落ちやすい状態です。",
                "足が着くまでグリップを肩の高さに残して「ため」を作ろう！"
            )
        }
        return FormCheckItemResult(
            key = "batting_top",
            title = "トップ（割れ）の位置",
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = strideFrame.timeMs,
            priority = BATTING_PRIORITY_TOP
        )
    }

    private fun evaluateBattingAxis(frame: PoseFrame, fallbackMs: Long): FormCheckItemResult {
        val shoulderMid = frame.midpoint(FormCheckLandmarks.LEFT_SHOULDER, FormCheckLandmarks.RIGHT_SHOULDER)
        val hipMid = frame.midpoint(FormCheckLandmarks.LEFT_HIP, FormCheckLandmarks.RIGHT_HIP)
        if (shoulderMid == null || hipMid == null) {
            return FormCheckItemResult(
                key = "batting_axis",
                title = "体の軸（突っ込み防止）",
                rating = FormCheckRating.OK,
                summary = "体幹ラインを十分に検出できませんでした。",
                coachingCue = "おへその上でくるっと回るイメージで振ろう！",
                keyFrameMs = fallbackMs,
                priority = BATTING_PRIORITY_AXIS
            )
        }
        val dx = abs(shoulderMid.x - hipMid.x)
        val dy = abs(shoulderMid.y - hipMid.y).coerceAtLeast(0.001f)
        val tiltDeg = Math.toDegrees(atan2(dx.toDouble(), dy.toDouble()))
        val (rating, summary, cue) = when {
            tiltDeg <= 14.0 -> Triple(
                FormCheckRating.GOOD,
                "インパクト付近で体の軸がまっすぐ立っています。",
                "軸がしっかり立って、力強くボールを押せています！"
            )
            tiltDeg <= 24.0 -> Triple(
                FormCheckRating.OK,
                "軸にやや傾きが見られますが許容範囲です。",
                "打つときに体が前に流れすぎないよう、後ろの足で支えよう！"
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                "インパクト付近で上体が前または横へ大きく傾いています。",
                "頭を足の真ん中に残して、その場でコマのように回ろう！"
            )
        }
        return FormCheckItemResult(
            key = "batting_axis",
            title = "体の軸（突っ込み防止）",
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = frame.timeMs,
            priority = BATTING_PRIORITY_AXIS
        )
    }

    private fun evaluateStrideWidth(
        key: String,
        title: String,
        frame: PoseFrame,
        bodyHeight: Float?,
        idealMin: Float,
        idealMax: Float,
        okMin: Float,
        okMax: Float,
        priority: Int,
        goodCue: String,
        shortCue: String,
        wideCue: String
    ): FormCheckItemResult {
        val dist = frame.ankleDistanceX()
        if (dist == null || bodyHeight == null) {
            return FormCheckItemResult(
                key = key,
                title = title,
                rating = FormCheckRating.OK,
                summary = "両足首を検出できなかったため参考判定です。",
                coachingCue = "足元まで画面に入るように少し離れて撮ろう！",
                keyFrameMs = frame.timeMs,
                priority = priority
            )
        }
        val ratio = dist / bodyHeight
        val (rating, summary, cue) = when {
            ratio in idealMin..idealMax -> Triple(
                FormCheckRating.GOOD,
                "身長比でちょうどよい踏み出し幅になっています。",
                goodCue
            )
            ratio in okMin..okMax -> Triple(
                FormCheckRating.OK,
                if (ratio < idealMin) "踏み出し幅がやや狭めです。" else "踏み出し幅がやや広めです。",
                if (ratio < idealMin) shortCue else wideCue
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                if (ratio < okMin) "踏み出し幅がかなり狭く、手打ち・手投げになりやすい幅です。" else "踏み出し幅が広がりすぎています。",
                if (ratio < okMin) shortCue else wideCue
            )
        }
        return FormCheckItemResult(
            key = key,
            title = title,
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = frame.timeMs,
            priority = priority
        )
    }

    private fun evaluateBattingSequence(frames: List<PoseFrame>, fallbackMs: Long): FormCheckItemResult {
        var minHipSpan = Float.MAX_VALUE
        var hipPeakIdx = -1
        var minShoulderSpan = Float.MAX_VALUE
        var shoulderPeakIdx = -1

        frames.forEachIndexed { idx, frame ->
            val lh = frame.point(FormCheckLandmarks.LEFT_HIP)
            val rh = frame.point(FormCheckLandmarks.RIGHT_HIP)
            if (lh != null && rh != null) {
                val span = abs(lh.x - rh.x)
                if (span < minHipSpan) {
                    minHipSpan = span
                    hipPeakIdx = idx
                }
            }
            val ls = frame.point(FormCheckLandmarks.LEFT_SHOULDER)
            val rs = frame.point(FormCheckLandmarks.RIGHT_SHOULDER)
            if (ls != null && rs != null) {
                val span = abs(ls.x - rs.x)
                if (span < minShoulderSpan) {
                    minShoulderSpan = span
                    shoulderPeakIdx = idx
                }
            }
        }

        if (hipPeakIdx < 0 || shoulderPeakIdx < 0) {
            return FormCheckItemResult(
                key = "batting_sequence",
                title = "回転の順番（腰→肩）",
                rating = FormCheckRating.OK,
                summary = "腰・肩の回旋を十分に検出できませんでした。",
                coachingCue = "おへそを先にピッチャーへ向けてから、バットを出そう！",
                keyFrameMs = fallbackMs,
                priority = BATTING_PRIORITY_SEQUENCE
            )
        }
        val diffMs = frames[shoulderPeakIdx].timeMs - frames[hipPeakIdx].timeMs
        val (rating, summary, cue) = when {
            diffMs >= 20L -> Triple(
                FormCheckRating.GOOD,
                "腰が先に回り、そのあと肩がスムーズについてきています。",
                "下半身から上半身へ、きれいな順番で回れています！"
            )
            diffMs >= -40L -> Triple(
                FormCheckRating.OK,
                "腰と肩がほぼ同時に回っています。",
                "少しだけ「おへそが先、肩があと」を意識するとさらに力強くなるよ！"
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                "肩が腰より先に開きやすいタイミングになっています。",
                "おへそを先に回して、肩を少し我慢してから振り出そう！"
            )
        }
        return FormCheckItemResult(
            key = "batting_sequence",
            title = "回転の順番（腰→肩）",
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = frames[hipPeakIdx].timeMs,
            priority = BATTING_PRIORITY_SEQUENCE
        )
    }

    private fun evaluateBattingFollow(
        followFrames: List<PoseFrame>,
        bodyHeight: Float?,
        fallbackMs: Long
    ): FormCheckItemResult {
        if (followFrames.isEmpty() || bodyHeight == null) {
            return FormCheckItemResult(
                key = "batting_follow",
                title = "振り切り（フォロー）",
                rating = FormCheckRating.OK,
                summary = "フォロースルーの検出が不十分なため参考判定です。",
                coachingCue = "最後まで肩の高さより上まで大きく振り切ろう！",
                keyFrameMs = fallbackMs,
                priority = BATTING_PRIORITY_FOLLOW
            )
        }
        var bestFrame = followFrames.first()
        var bestRise = Float.NEGATIVE_INFINITY
        for (frame in followFrames) {
            val shoulderY = frame.midpoint(FormCheckLandmarks.LEFT_SHOULDER, FormCheckLandmarks.RIGHT_SHOULDER)?.y
            val wristY = listOfNotNull(
                frame.point(FormCheckLandmarks.LEFT_WRIST)?.y,
                frame.point(FormCheckLandmarks.RIGHT_WRIST)?.y
            ).minOrNull()
            if (shoulderY != null && wristY != null) {
                val rise = (shoulderY - wristY) / bodyHeight
                if (rise > bestRise) {
                    bestRise = rise
                    bestFrame = frame
                }
            }
        }
        if (bestRise == Float.NEGATIVE_INFINITY) {
            return FormCheckItemResult(
                key = "batting_follow",
                title = "振り切り（フォロー）",
                rating = FormCheckRating.OK,
                summary = "フォロースルー時の手首を検出できませんでした。",
                coachingCue = "打ったあとバットが背中まで回るように大きく振り切ろう！",
                keyFrameMs = fallbackMs,
                priority = BATTING_PRIORITY_FOLLOW
            )
        }
        val (rating, summary, cue) = when {
            bestRise >= 0.02f -> Triple(
                FormCheckRating.GOOD,
                "インパクト後に肩の高さまで大きく振り切れています。",
                "最後までしっかり振り切れていてカッコいいです！"
            )
            bestRise >= -0.08f -> Triple(
                FormCheckRating.OK,
                "振り切りはまずまずです。もうひと伸び出せます。",
                "打ったあと、前の手をもう少し遠くへ伸ばしてみよう！"
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                "フォロースルーで手が低くなり、振り切りが途中で止まりがちです。",
                "打って終わりにせず、肩の高さまで気持ちよく振り抜こう！"
            )
        }
        return FormCheckItemResult(
            key = "batting_follow",
            title = "振り切り（フォロー）",
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = bestFrame.timeMs,
            priority = BATTING_PRIORITY_FOLLOW
        )
    }

    private fun evaluatePitchingElbowHeight(
        accelFrames: List<PoseFrame>,
        tShoulder: Int,
        tElbow: Int,
        bodyHeight: Float?,
        fallbackMs: Long
    ): FormCheckItemResult {
        if (accelFrames.isEmpty() || bodyHeight == null) {
            return FormCheckItemResult(
                key = "pitching_elbow",
                title = "トップの肘の高さ",
                rating = FormCheckRating.OK,
                summary = "投球腕の肘を十分に検出できなかったため参考判定です。",
                coachingCue = "肩のラインまで肘を上げて、肩・ひじを守りながら投げよう！",
                keyFrameMs = fallbackMs,
                priority = PITCHING_PRIORITY_ELBOW
            )
        }
        // Y座標は下が大きい。肘Y - 肩Y が正で大きいほど「肘下がり」。
        var worstDrop = Float.NEGATIVE_INFINITY
        var worstMs = fallbackMs
        var validCount = 0
        for (frame in accelFrames) {
            val shoulder = frame.point(tShoulder)
            val elbow = frame.point(tElbow)
            if (shoulder != null && elbow != null) {
                validCount++
                val drop = (elbow.y - shoulder.y) / bodyHeight
                if (drop > worstDrop) {
                    worstDrop = drop
                    worstMs = frame.timeMs
                }
            }
        }
        if (validCount == 0) {
            return FormCheckItemResult(
                key = "pitching_elbow",
                title = "トップの肘の高さ",
                rating = FormCheckRating.OK,
                summary = "加速期の肘・肩が映っていないため参考判定です。",
                coachingCue = "両肩とひじを結ぶ線がまっすぐになる高さを意識しよう！",
                keyFrameMs = fallbackMs,
                priority = PITCHING_PRIORITY_ELBOW
            )
        }
        val (rating, summary, cue) = when {
            worstDrop <= 0.03f -> Triple(
                FormCheckRating.GOOD,
                "両肩とひじのラインがそろい、肩・ひじに優しい高さです。",
                "ひじが下がらず投げられています！この高さをキープしよう！"
            )
            worstDrop <= 0.08f -> Triple(
                FormCheckRating.OK,
                "少しだけひじが下がる瞬間があります。",
                "投げ出す前にひじを肩の高さへスーッと上げてみよう！"
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                "ひじが肩ラインより低くなる（肘下がり）傾向があります。ケガ予防のため最優先で確認しましょう。",
                "ひじを肩の高さまで上げてから、ボールを前に運ぼう！"
            )
        }
        return FormCheckItemResult(
            key = "pitching_elbow",
            title = "トップの肘の高さ",
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = worstMs,
            priority = PITCHING_PRIORITY_ELBOW
        )
    }

    private fun evaluatePitchingTopComplete(
        landingFrame: PoseFrame,
        tShoulder: Int,
        tWrist: Int,
        bodyHeight: Float?
    ): FormCheckItemResult {
        val shoulder = landingFrame.point(tShoulder)
        val wrist = landingFrame.point(tWrist)
        if (shoulder == null || wrist == null || bodyHeight == null) {
            return FormCheckItemResult(
                key = "pitching_top_complete",
                title = "着地時のトップ完成",
                rating = FormCheckRating.OK,
                summary = "着地フレームの投球手首を検出できませんでした。",
                coachingCue = "前の足が着くときに、ボールを持つ手が肩より上に上がっているか確認しよう！",
                keyFrameMs = landingFrame.timeMs,
                priority = PITCHING_PRIORITY_TOP_COMPLETE
            )
        }
        val rise = (shoulder.y - wrist.y) / bodyHeight
        val (rating, summary, cue) = when {
            rise >= 0.03f -> Triple(
                FormCheckRating.GOOD,
                "前足着地のタイミングで投げる手がしっかり上がっています。",
                "足が着く前に手が上がって、とてもいい準備ができています！"
            )
            rise >= -0.04f -> Triple(
                FormCheckRating.OK,
                "着地時のトップがやや遅れ気味です。",
                "足が着くのと同時に「トン！」と手が上がるリズムで投げよう！"
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                "前足が着いた時点でまだ手が低く、振り遅れやひじへの負担につながりやすい状態です。",
                "踏み出しながら早めに手を上げて、足が着いたらすぐ投げられる準備をしよう！"
            )
        }
        return FormCheckItemResult(
            key = "pitching_top_complete",
            title = "着地時のトップ完成",
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = landingFrame.timeMs,
            priority = PITCHING_PRIORITY_TOP_COMPLETE
        )
    }

    private fun evaluatePitchingGlovePull(
        frame: PoseFrame,
        gShoulder: Int,
        gElbow: Int,
        bodyHeight: Float?,
        fallbackMs: Long
    ): FormCheckItemResult {
        val shoulder = frame.point(gShoulder)
        val elbow = frame.point(gElbow)
        if (shoulder == null || elbow == null || bodyHeight == null) {
            return FormCheckItemResult(
                key = "pitching_glove_pull",
                title = "グラブ手の引き込み（開き防止）",
                rating = FormCheckRating.OK,
                summary = "グラブ側の肘を十分に検出できませんでした。",
                coachingCue = "投げるときはグラブを自分の胸のそばにキュッと引き込もう！",
                keyFrameMs = fallbackMs,
                priority = PITCHING_PRIORITY_GLOVE_PULL
            )
        }
        val dist = hypot((elbow.x - shoulder.x).toDouble(), (elbow.y - shoulder.y).toDouble()).toFloat() / bodyHeight
        val (rating, summary, cue) = when {
            dist <= 0.22f -> Triple(
                FormCheckRating.GOOD,
                "グラブ側の肘が体の近くに引き込まれ、開きが抑えられています。",
                "グラブが体に寄って、ボールにしっかり力が伝わっています！"
            )
            dist <= 0.30f -> Triple(
                FormCheckRating.OK,
                "グラブ手の位置はまずまずです。",
                "グラブを脇の下へキュッとしまうつもりで引き込もう！"
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                "リリース付近でグラブ側の腕が体から離れ、体が早く開きやすくなっています。",
                "投げるときにグラブを胸のそばへしっかり引き込んで、体の開きを防ごう！"
            )
        }
        return FormCheckItemResult(
            key = "pitching_glove_pull",
            title = "グラブ手の引き込み（開き防止）",
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = frame.timeMs,
            priority = PITCHING_PRIORITY_GLOVE_PULL
        )
    }

    private fun evaluatePitchingFrontKnee(
        landingFrame: PoseFrame,
        releaseFrame: PoseFrame,
        fHip: Int,
        fKnee: Int,
        fAnkle: Int
    ): FormCheckItemResult {
        val landingAngle = jointAngleDeg(landingFrame.point(fHip), landingFrame.point(fKnee), landingFrame.point(fAnkle))
        val releaseAngle = jointAngleDeg(releaseFrame.point(fHip), releaseFrame.point(fKnee), releaseFrame.point(fAnkle))
        if (landingAngle == null || releaseAngle == null) {
            return FormCheckItemResult(
                key = "pitching_front_knee",
                title = "前足の壁（踏ん張り・制球力）",
                rating = FormCheckRating.OK,
                summary = "前脚の関節を検出できなかったため参考判定です。",
                coachingCue = "着地した前の膝がぐらつかないように、しっかり踏ん張ろう！",
                keyFrameMs = releaseFrame.timeMs,
                priority = PITCHING_PRIORITY_FRONT_KNEE
            )
        }
        val delta = releaseAngle - landingAngle
        val (rating, summary, cue) = when {
            releaseAngle >= 150.0 || delta >= 8.0 -> Triple(
                FormCheckRating.GOOD,
                "リリースに向けて前脚がしっかり踏ん張れています。",
                "前の足でいい「壁」ができて、ボールのコントロールが安定しています！"
            )
            releaseAngle >= 135.0 -> Triple(
                FormCheckRating.OK,
                "前脚の踏ん張りはまずまずです。",
                "投げるときに前の膝が前に流れないよう、もう一踏ん張りしよう！"
            )
            else -> Triple(
                FormCheckRating.FOCUS,
                "リリース時に前の膝が大きく折れ曲がり、力が逃げやすい状態です。",
                "踏み込んだ足で地面をグッと押して、体の前に壁を作ろう！"
            )
        }
        return FormCheckItemResult(
            key = "pitching_front_knee",
            title = "前足の壁（踏ん張り・制球力）",
            rating = rating,
            summary = summary,
            coachingCue = cue,
            keyFrameMs = releaseFrame.timeMs,
            priority = PITCHING_PRIORITY_FRONT_KNEE
        )
    }

    private fun detectThrowingSideIsRight(frames: List<PoseFrame>): Boolean {
        val rightYs = frames.mapNotNull { it.point(FormCheckLandmarks.RIGHT_WRIST)?.y }
        val leftYs = frames.mapNotNull { it.point(FormCheckLandmarks.LEFT_WRIST)?.y }
        val rightRange = if (rightYs.size >= 2) (rightYs.maxOrNull() ?: 0f) - (rightYs.minOrNull() ?: 0f) else 0f
        val leftRange = if (leftYs.size >= 2) (leftYs.maxOrNull() ?: 0f) - (leftYs.minOrNull() ?: 0f) else 0f
        return rightRange >= leftRange
    }

    private fun jointAngleDeg(a: PosePoint?, b: PosePoint?, c: PosePoint?): Double? {
        if (a == null || b == null || c == null) return null
        val bax = (a.x - b.x).toDouble()
        val bay = (a.y - b.y).toDouble()
        val bcx = (c.x - b.x).toDouble()
        val bcy = (c.y - b.y).toDouble()
        val mag1 = hypot(bax, bay)
        val mag2 = hypot(bcx, bcy)
        if (mag1 < 1e-4 || mag2 < 1e-4) return null
        val cosTheta = ((bax * bcx + bay * bcy) / (mag1 * mag2)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(kotlin.math.acos(cosTheta))
    }

    private fun battingFallback(timeMs: Long): List<FormCheckItemResult> = listOf(
        fallbackItem("batting_head", "頭のブレ（目線の安定）", timeMs, BATTING_PRIORITY_HEAD),
        fallbackItem("batting_top", "トップ（割れ）の位置", timeMs, BATTING_PRIORITY_TOP),
        fallbackItem("batting_axis", "体の軸（突っ込み防止）", timeMs, BATTING_PRIORITY_AXIS),
        fallbackItem("batting_stride", "ステップ幅（土台の安定）", timeMs, BATTING_PRIORITY_STRIDE),
        fallbackItem("batting_sequence", "回転の順番（腰→肩）", timeMs, BATTING_PRIORITY_SEQUENCE),
        fallbackItem("batting_follow", "振り切り（フォロー）", timeMs, BATTING_PRIORITY_FOLLOW)
    )

    private fun pitchingFallback(timeMs: Long): List<FormCheckItemResult> = listOf(
        fallbackItem("pitching_elbow", "トップの肘の高さ", timeMs, PITCHING_PRIORITY_ELBOW),
        fallbackItem("pitching_top_complete", "着地時のトップ完成", timeMs, PITCHING_PRIORITY_TOP_COMPLETE),
        fallbackItem("pitching_stride", "踏み出し幅（体重移動）", timeMs, PITCHING_PRIORITY_STRIDE),
        fallbackItem("pitching_glove_pull", "グラブ手の引き込み（開き防止）", timeMs, PITCHING_PRIORITY_GLOVE_PULL),
        fallbackItem("pitching_front_knee", "前足の壁（踏ん張り・制球力）", timeMs, PITCHING_PRIORITY_FRONT_KNEE),
        fallbackItem("pitching_balance", "投げ終わりのバランス", timeMs, PITCHING_PRIORITY_BALANCE)
    )

    private fun fallbackItem(key: String, title: String, timeMs: Long, priority: Int): FormCheckItemResult =
        FormCheckItemResult(
            key = key,
            title = title,
            rating = FormCheckRating.OK,
            summary = "骨格フレームが不足しているため、参考判定です。",
            coachingCue = "真横から全身が画面に入るように、明るい場所で撮影してみましょう。",
            keyFrameMs = timeMs,
            priority = priority
        )

    private fun PoseFrame.point(index: Int): PosePoint? =
        landmarks[index]?.takeIf { it.visibility >= MIN_VISIBILITY }

    private fun PoseFrame.midpoint(indexA: Int, indexB: Int): PosePoint? {
        val a = point(indexA)
        val b = point(indexB)
        return when {
            a != null && b != null -> PosePoint(
                x = (a.x + b.x) / 2f,
                y = (a.y + b.y) / 2f,
                visibility = minOf(a.visibility, b.visibility)
            )
            a != null -> a
            b != null -> b
            else -> null
        }
    }

    private fun PoseFrame.ankleDistanceX(): Float? {
        val la = point(FormCheckLandmarks.LEFT_ANKLE) ?: return null
        val ra = point(FormCheckLandmarks.RIGHT_ANKLE) ?: return null
        return abs(la.x - ra.x)
    }
}
