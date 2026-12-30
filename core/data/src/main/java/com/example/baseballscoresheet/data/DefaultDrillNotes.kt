package com.example.baseballscoresheet.data

/**
 * 指導ドリルノートのデフォルトテンプレート集。
 * 既存ユーザーにも安全に追記できるよう、固定ID (1L..79L) と SEED_VERSION で管理する。
 */
object DefaultDrillNotes {
    const val SEED_VERSION = 4

    fun all(): List<DrillNote> = listOf(
        // ==================== 既存6件 (ID 1..6) ====================
        DrillNote(
            id = 1L,
            title = "内野ゴロ捕球の三角形（基本姿勢）",
            category = "守備",
            description = "ゴロを捕る時は「両足とグラブの位置」で綺麗な二等辺三角形を作る。グラブを体の真下ではなく、斜め前の目で見える位置に出すのがポイント。",
            keyPoints = listOf(
                "両足の幅は肩幅よりやや広め、お尻を落とす",
                "左足の少し前（グラブ側）に三角形の頂点を作るイメージ",
                "ボールがグラブに入る瞬間まで目を離さない",
                "捕球後は右足でしっかりステップして送球姿勢へ"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+内野ゴロ+基本姿勢",
            targetLevel = "全体",
            estimatedMinutes = 15,
            isFavorite = true
        ),
        DrillNote(
            id = 2L,
            title = "キャッチボールの基本と相手の胸への送球",
            category = "全体・アップ",
            description = "野球のすべての基本となるキャッチボール。相手の胸（構えたグラブ）に向かって腕をしっかり振る。肘が下がらないように注意。",
            keyPoints = listOf(
                "軸足に体重を乗せ、しっかりトップ（ボールを持った手が耳の後ろ）を作る",
                "踏み出し足（左足）のつま先を相手の胸に向ける",
                "投げ終わった後、しっかり腕を振り切って前のめりになる",
                "捕球側は相手が投げやすいように胸の前で両手で構える"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+キャッチボール+投げ方",
            targetLevel = "初心者",
            estimatedMinutes = 15,
            isFavorite = true
        ),
        DrillNote(
            id = 3L,
            title = "送りバントの構えと引き方（ボールの勢いを殺す）",
            category = "打撃",
            description = "バントはバットをボールの高さに先にセットして、体全体（膝）を使って高さを合わせる。バットの芯よりやや先寄りで当て、衝撃を吸収するように少し引く。",
            keyPoints = listOf(
                "ストライクゾーンの高めにバットを構えておき、低めは膝を曲げて落とす",
                "バットの上側を持つ右手は指を巻き込まず、親指と人差し指で挟むように持つ",
                "打球を転がしたい方向（1塁側または3塁側）にバットの角度を最初から向けておく"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+送りバント+コツ",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 4L,
            title = "フライ捕球時の声掛けルール（お見合い防止）",
            category = "守備",
            description = "フライが上がった時の声掛け優先順位：「外野手 ＞ 内野手」「センター ＞ レフト・ライト」「ショート・セカンド ＞ コーナー」。呼んだ選手が捕る。",
            keyPoints = listOf(
                "「オーライ！」「まかせて！」と大きく2〜3回叫ぶ",
                "声を出した選手がグラブを高く挙げてアピール",
                "周りの選手は「任せた！」「ナイス！」とフォローの声をかける",
                "太陽や風がある時はグラブで遮りながら落下地点に入る"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+フライ+声掛け+連携",
            targetLevel = "全体",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 5L,
            title = "1死・無死3塁でのゴロ判断（走塁・前進守備）",
            category = "サイン・戦術",
            description = "守備側：1点を防ぐ前進守備ではゴロ即ホーム送球。走者側：ゴロの打球判断（内野前進時はバットに当たった瞬間に突入、中間守備時は抜けてから）。",
            keyPoints = listOf(
                "守備側：捕球したら迷わずステップして捕手のミットへ低く送球",
                "走者側：ピッチャーが投球モーションに入ったらしっかりリード＆シャッフル",
                "ベンチからの「ゴロゴー（打球判断）」の確認"
            ),
            videoUrl = "",
            targetLevel = "高学年",
            estimatedMinutes = 20
        ),
        DrillNote(
            id = 6L,
            title = "走塁：1塁駆け抜けとオーバーラン（ベースの踏み方）",
            category = "走塁",
            description = "打者走者は1塁ベースの手前前角を左足（または右足）で踏み、ファウルラインの外側にまっすぐ駆け抜ける。外野へ抜けた時はベースの内側を蹴って2塁を窺う。",
            keyPoints = listOf(
                "一塁手との接触を避けるため、ベースを踏んだらファウルゾーンへ抜ける",
                "一塁手を振り返りながら減速（悪送球がないか確認）",
                "長打コースの時は1塁手前で少し外に膨らんでベースの内側を蹴る"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+走塁+1塁駆け抜け",
            targetLevel = "低学年",
            estimatedMinutes = 15
        ),

        // ==================== 全体・アップ (ID 7..11) ====================
        DrillNote(
            id = 7L,
            title = "ダイナミックストレッチ（股関節・肩甲骨の動的準備運動）",
            category = "全体・アップ",
            description = "練習や試合前のケガ予防とパフォーマンス向上のため、動きながら関節の可動域を広げる動的ストレッチを行う。特に股関節と肩甲骨周りを重点的にほぐす。",
            keyPoints = listOf(
                "ランジツイストで股関節を深く沈め、上半身を左右にしっかりひねる",
                "腕回しは肘で大きな円を描くように肩甲骨から動かす",
                "反動をつけすぎず、呼吸を止めずにリズムよく行う"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+ダイナミックストレッチ+アップ",
            targetLevel = "全体",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 8L,
            title = "クイックスロー＆リズムキャッチボール",
            category = "全体・アップ",
            description = "通常のキャッチボールの仕上げに、近距離（10〜15m）で捕球から握り替え・送球までをテンポよく行う。試合の送球スピードと正確性を養う。",
            keyPoints = listOf(
                "グラブを体の中心に引きつけ、素早く両手でボールを握り替える",
                "足を止めずに「イチ・ニ」のリズムでステップしながら投げる",
                "30秒間で何回ノーバウンドで往復できるかチームで挑戦すると盛り上がる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+クイックスロー+キャッチボール",
            targetLevel = "高学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 9L,
            title = "遠投の基本（下半身とステップを使って遠くへ投げる）",
            category = "全体・アップ",
            description = "肩の力だけで投げず、ステップの勢いと体重移動を使って遠くへ強いボールを投げる練習。投げ終わった後のフォロースルーまで意識する。",
            keyPoints = listOf(
                "無理にノーバウンドで届かせようとせず、低いワンバウンドで強い球を狙う",
                "サイドステップ（ホップステップ）で下半身の勢いをボールに伝える",
                "肩や肘に張りを感じたら距離を縮め、投げすぎに注意する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+遠投+コツ",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 10L,
            title = "ボール遊び＆捕球リズムづくり（ワンバン・山なり捕球）",
            category = "全体・アップ",
            description = "野球を始めたばかりの選手向けに、柔らかいボールやテニスボールを使って「怖がらずにボールを見る・手で捕る」感覚を楽しく身につける。",
            keyPoints = listOf(
                "最初は素手（またはグラブなしで両手）でワンバウンドを捕るところから始める",
                "捕る瞬間に少し手を引いて衝撃をやわらげる（卵を捕るイメージ）",
                "「捕れたら1点」などゲーム形式にすると集中力が続く"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+低学年+ボール遊び+捕球",
            targetLevel = "初心者",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 11L,
            title = "雨天・室内でもできる体幹＆フットワークサーキット",
            category = "全体・アップ",
            description = "雨の日や狭いスペースでもできる基礎体力・バランス強化メニュー。プランク、サイドステップ、片足バランスなどを30秒×複数種目で回す。",
            keyPoints = listOf(
                "プランクは腰が反ったり落ちたりしないよう、頭からかかとを一直線に",
                "片足立ち（捕球姿勢・投球のバランス姿勢）で10秒キープ",
                "ラダーやテープを使った細かいステップで一歩目の速さを養う"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+室内トレーニング+体幹",
            targetLevel = "全体",
            estimatedMinutes = 15
        ),

        // ==================== 守備 (ID 12..17) ====================
        DrillNote(
            id = 12L,
            title = "逆シングル捕球（バックハンド）と踏み替え送球",
            category = "守備",
            description = "正面に入りきれない三遊間・二遊間の強い打球をグラブ側だけで捕る技術。無理に正面へ回り込まず、逆シングルで捕って素早くステップする。",
            keyPoints = listOf(
                "グラブの面を打球にまっすぐ向け、手首を柔らかく使う",
                "右足（右投げの場合）を前に出して軸を作り、そのまま踏ん張って送球へ",
                "まずはコーチの転がし球で捕球ポイント（体の横前）を体に覚えさせる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+逆シングル+捕球+コツ",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 13L,
            title = "ランダウン（挟殺プレー）の基本と追い込み方",
            category = "守備",
            description = "塁間に挟んだ走者を最小限の送球回数（理想は1〜2回）で確実にアウトにする練習。ボールを持った野手が全力で走者を追い込むのが鉄則。",
            keyPoints = listOf(
                "ボールを持ったらグラブからボールを出し、投げる構えを見せて全力で追う",
                "走者を前の塁（元の塁）へ戻す方向へ追い込み、進塁させない",
                "受け手はベースの数歩前で構え、「来い！」の声でタイミングを合わせる",
                "送球は走者の体とかぶらないよう、走路から半歩ずらして投げる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+挟殺プレー+ランダウン+練習",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 14L,
            title = "ゲッツー（6-4-3 / 4-6-3）のトスとベースワーク",
            category = "守備",
            description = "二塁ベースでの併殺プレーをスムーズに行うためのトスとピボット（踏み替え）練習。最初は距離を近づけて正確なグラブトスから始める。",
            keyPoints = listOf(
                "トスは受け手の胸（顔の高さ）へ山なりにならないようスッと差し出す",
                "ベースカバーは早めにベースへ入り、受けながら一塁へ投げるステップを作る",
                "無理に併殺を狙って悪送球するより、確実に1つ目のアウトを取る意識も共有"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+ゲッツー+ダブルプレー+練習",
            targetLevel = "高学年",
            estimatedMinutes = 20
        ),
        DrillNote(
            id = 15L,
            title = "外野フライの背走（ドロップステップ）と追い方",
            category = "守備",
            description = "頭上を越えそうな外野フライに対して、後ろ向きに下がらず体を半身に開いて全力で走る練習。打球の落下地点を素早く予測する力を養う。",
            keyPoints = listOf(
                "打球が飛んだ側の足を大きく後ろに引く（ドロップステップ）",
                "下がりながら捕るのではなく、落下地点へ先回りして回り込む",
                "グラブを下げて腕を振って走り、捕る直前にグラブを上げる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+外野フライ+背走+ドロップステップ",
            targetLevel = "全体",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 16L,
            title = "外野のクッションボール処理とカットマンへの送球",
            category = "守備",
            description = "外野を抜けてフェンスに当たった打球を素早く処理し、中継（カットマン）へ低く強い返球をするドリル。長打での余計な進塁を防ぐ。",
            keyPoints = listOf(
                "フェンスまでの距離を把握し、跳ね返りを予測してスピードを緩める",
                "捕球後は素早く体を反転させ、カットマンの胸〜頭を目掛けて低い送球",
                "味方の外野手は「クッション！」「セカンド！」と声でサポートする"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+外野+クッションボール+処理",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 17L,
            title = "一塁手の捕球と足さばき（ベースタッチと伸び方）",
            category = "守備",
            description = "内野からの送球を確実にアウトにするためのファースト専門ドリル。左右に逸れた送球への対応や、ショートバウンドの捕球を練習する。",
            keyPoints = listOf(
                "送球が来るまでは両足でベース前に構え、コースを見てからグラブ側の足を伸ばす",
                "高い送球・大きく逸れた送球はベースから足を離してでも後ろに逸らさない",
                "ショートバウンドは怖がらず前にグラブを出し、下からすくい上げる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+ファースト+捕球+足さばき",
            targetLevel = "全体",
            estimatedMinutes = 15
        ),

        // ==================== 打撃 (ID 18..24) ====================
        DrillNote(
            id = 18L,
            title = "置きティー（基本スイング・トップからレベルスイング）",
            category = "打撃",
            description = "止まっているボールを打つことで、理想的なスイング軌道・ミートポイント・フォロースルーをじっくり確認する基本ドリル。",
            keyPoints = listOf(
                "へその前あたりで軸を保ち、バットが遠回り（ドアスイング）しないように出す",
                "インパクトの瞬間に両手が伸び、目線はボールのあった位置に残す",
                "打ち終わった後、背中までしっかり振り切る（フィニッシュを2秒止める）"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+置きティー+基本スイング",
            targetLevel = "初心者",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 19L,
            title = "インコース・アウトコース打ち分けティー",
            category = "打撃",
            description = "コースごとにミートポイント（打つ位置）の前後の違いを体感するドリル。内角は前でさばき、外角は体に近い位置まで引きつけて逆方向へ打つ。",
            keyPoints = listOf(
                "インコース：踏み出し足の前あたりで、肘をたたんで回転で打つ",
                "アウトコース：ホームベースの上まで呼び込み、センター〜逆方向へ押し込む",
                "コースによって目線や頭の高さが上下しないよう意識する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+インコース+アウトコース+ティーバッティング",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 20L,
            title = "ワンハンドティー（片手打ちで押し手・引き手を鍛える）",
            category = "打撃",
            description = "短いバット（または通常バットを短く持つ）を使い、前手（引き手）と後ろ手（押し手）それぞれ片手だけでティーを打つ。バットコントロール向上に効果的。",
            keyPoints = listOf(
                "引き手（右打者なら左手）：脇を締め、キャッチャー側からボールの内側を叩く",
                "押し手（右打者なら右手）：手のひらを上に向けてボールを押し込む感覚を掴む",
                "手首だけでこねず、下半身の回転と一緒に振る"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+片手打ち+ワンハンドティー",
            targetLevel = "高学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 21L,
            title = "正面トス・斜めトスバッティング（タイミングと軸足）",
            category = "打撃",
            description = "動いてくるボールに対してタイミングを合わせ、「割れ（トップ）」を作ってから力強く踏み込んで打つ感覚を養う。",
            keyPoints = listOf(
                "トスする人がボールを離すタイミングで軽くステップを始める（イチ・ニ・サン）",
                "前に突っ込まず、軸足に体重を残したまま回転する",
                "センター返しを意識し、強いライナーを打ち返す"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+トスバッティング+タイミング",
            targetLevel = "全体",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 22L,
            title = "低学年・Tボール向け「ボールをよく見てフルスイング」",
            category = "打撃",
            description = "低学年やTボールの選手向けに、当てにいく小さなスイングではなく、思い切りバットを振り切る楽しさとミート感覚を身につける。",
            keyPoints = listOf(
                "構えたときにバットを肩に乗せっぱなしにせず、少し浮かせて準備する",
                "「ボールを最後まで見る」「思い切りブンッと振る」の2つだけに絞って声掛け",
                "遠くへ飛ばすターゲット（コーンやネット）を置くと目標が分かりやすい"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+低学年+バッティング+フルスイング",
            targetLevel = "低学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 23L,
            title = "選球眼・見逃しドリル（ストライクゾーンを体で覚える）",
            category = "打撃",
            description = "フリーバッティングやトスの前に、バットを振らずに「ストライク／ボール」を声に出して見極める練習。ボール球に手を出さない打撃を作る。",
            keyPoints = listOf(
                "打席に立ち、実際にタイミングを取りながら「ストライク！」「ボール！」とコール",
                "高めの釣り球やワンバウンドを見逃すときは、スイングを止める姿勢も確認",
                "捕手役も一緒に判定するとバッテリーの練習にもなる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+選球眼+練習方法",
            targetLevel = "全体",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 24L,
            title = "スクイズ・セーフティバント（3塁線・1塁線へ転がす）",
            category = "打撃",
            description = "ここ一番の得点機で決めるスクイズと、守備の隙を突くセーフティバントの実戦練習。投手のモーションに合わせた構えのタイミングを磨く。",
            keyPoints = listOf(
                "スクイズは投手がボールを離す直前まで構えを見せず、確実にバットに当てる",
                "フライを上げないよう、ボールの上っ面を軽く叩くイメージで転がす",
                "3塁走者と一緒に合わせ練習を行うと実戦感覚が高まる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+スクイズ+バント+練習",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),

        // ==================== 走塁 (ID 25..29) ====================
        DrillNote(
            id = 25L,
            title = "ベースランニングの基本（膨らみ方と内角タッチ）",
            category = "走塁",
            description = "1塁から2塁・3塁へスピードを落とさずに回るための走路取り（バナナカーブ）と、ベースの内角を確実に踏む練習。",
            keyPoints = listOf(
                "ベースの手前3〜4mで少し外側に膨らみ、次の塁へ一直線に向ける角度を作る",
                "ベースの真ん中ではなく、内側の角を左足（または流れに合う足）で蹴る",
                "コーナーを回るときは左肩を少し内側に傾けて遠心力に負けないように走る"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+ベースランニング+回り方",
            targetLevel = "全体",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 26L,
            title = "一次リードと素早い帰塁（牽制に刺されない動き）",
            category = "走塁",
            description = "投手の牽制に対応できる安全なリード幅（一次リード）と、迷わず一瞬でベースへ戻る帰塁の反復練習。",
            keyPoints = listOf(
                "一歩目は小さく、二歩・三歩で自分の「一歩＋腕の長さ」で戻れる幅を取る",
                "重心はやや低め、両足はベースラインと平行に構えて投手の動きを見る",
                "牽制が来たら迷わず一歩目でベース方向へ体を倒し、ベースの角（外野側）を触る"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+リード+帰塁+コツ",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 27L,
            title = "二次リード（シャッフル）と打球判断",
            category = "走塁",
            description = "投手がホームへ投げた瞬間に大きくリードを広げる「二次リード」と、打球がゴロかライナーかフライかを瞬時に見極める練習。",
            keyPoints = listOf(
                "投球に合わせてサイドステップ（シャッフル）を2〜3歩踏み、捕球の瞬間に両足着地",
                "ライナーで飛び出さないよう、目線を打者のバットに集中させる",
                "ゴロなら即スタート、フライならハーフウェイで捕球を確認"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+二次リード+シャッフル+打球判断",
            targetLevel = "全体",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 28L,
            title = "盗塁のスタート（構え・最初の一歩・スライディング）",
            category = "走塁",
            description = "盗塁を成功させるための爆発的なスタートの切り方と、安全で減速しないスライディングの基本を習得する。",
            keyPoints = listOf(
                "スタート時は左足（進行方向側の足）を開くのではなく、右足で地面を強く蹴りクロスステップ",
                "最初3歩は低い姿勢で前傾し、腕を大きく振ってトップスピードへ乗る",
                "スライディングはベースの約3m手前から、お尻と太もも裏で滑る（膝を痛めない）"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+盗塁+スタート+スライディング",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 29L,
            title = "タッチアップの構えとスタート（外野フライの判断）",
            category = "走塁",
            description = "無死・1死で3塁（または2塁）にいるとき、外野フライが捕られた瞬間に最高のスタートを切るための練習。離塁アウトを防ぐ。",
            keyPoints = listOf(
                "外野へ高いフライが上がったらすぐベースへ戻り、片足をベースに密着させる",
                "3塁走者は左足をベースにかけ、打球を見ながら重心をホーム側へ預ける",
                "野手のグラブにボールが入った瞬間（音と見た目）で迷わずスタートする"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+タッチアップ+スタート+コツ",
            targetLevel = "全体",
            estimatedMinutes = 10
        ),

        // ==================== バッテリー (ID 30..35) ====================
        DrillNote(
            id = 30L,
            title = "投手のセットポジションとクイックモーション",
            category = "バッテリー",
            description = "走者がいる場面で盗塁を防ぐためのクイック投球練習。慌てて上体だけで投げず、下半身の並進運動を速くしてコントロールを維持する。",
            keyPoints = listOf(
                "セットポジションでは必ず1秒ほど完全に静止してから投球動作に入る（ボーク防止）",
                "足を大きく上げず、地面をすべるように低く速くホーム方向へ踏み出す",
                "捕手と協力してタイムを測り、1.3秒前後を目標にリズムを掴む"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+ピッチャー+クイックモーション",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 31L,
            title = "投手の牽制球（1塁・2塁への素早いステップ）",
            category = "バッテリー",
            description = "走者のリードを牽制し、盗塁のスタートを遅らせるための牽制練習。軸足のさばき方と正しいステップ方向を身につけ、ボークを防ぐ。",
            keyPoints = listOf(
                "1塁牽制は必ず1塁方向へ真っすぐ踏み出す（ホーム寄りに出るとボーク）",
                "素早く回転して投げる牽制と、ゆっくり見せてリズムを変える牽制を使い分ける",
                "2塁牽制は捕手や二遊間とサイン・タイミングを事前に確認しておく"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+牽制球+投げ方+ボーク",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 32L,
            title = "投手のフィールディング（バント処理と一塁ベースカバー）",
            category = "バッテリー",
            description = "投手は「9人目の野手」。投げ終わった後の守備姿勢、バント打球への素早いチャージ、ファースト方向へのゴロ時の1塁ベースカバーを徹底する。",
            keyPoints = listOf(
                "投げ終わったら必ずグラブを前に出し、打球に備える姿勢を作る",
                "一二塁間へゴロが飛んだら迷わず1塁ベースへ向かって全力疾走",
                "ベースの手前からライン沿いに走り、ファーストからのトスを受けながらベースを踏む"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+ピッチャー+フィールディング+ベースカバー",
            targetLevel = "全体",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 33L,
            title = "捕手のキャッチング（ミットの構え方とブレない捕球）",
            category = "バッテリー",
            description = "投手が安心して投げられる的（ターゲット）を作り、ストライクゾーンの際どい球をピタッと止めて審判に見せるキャッチング練習。",
            keyPoints = listOf(
                "走者なしの時はリラックスした構え、走者ありの時はすぐ動ける中腰で構える",
                "ボールを迎えに行きすぎず、ミットが外へ流れないよう肘を柔らかく使って止める",
                "右手（投げ手）はファウルチップ防止のため、後ろに隠すか軽く握っておく"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+キャッチャー+キャッチング+基本",
            targetLevel = "全体",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 34L,
            title = "捕手のワンバウンドブロッキング（体で止める基本）",
            category = "バッテリー",
            description = "暴投・パスボールで走者を進めないためのブロッキング練習。ミットだけで捕ろうとせず、両膝をついて胸と腹の前でボールを前に落とす。",
            keyPoints = listOf(
                "ワンバウンドと見たら素早く両膝を落とし、股の間をミットでしっかり塞ぐ",
                "顎を引いて上体をやや前にかぶせ、ボールが体の真下に落ちるようにする",
                "最初はテニスボールや柔らかい球で怖さをなくしてから硬式/軟式球へ"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+キャッチャー+ブロッキング+練習",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 35L,
            title = "捕手の二塁送球フットワーク（素早い握り替えとステップ）",
            category = "バッテリー",
            description = "盗塁を刺すための「捕る→握り替え→ステップ→送球」の一連動作を分解して練習する。高く立ち上がらず低い姿勢のまま素早く送球するのがコツ。",
            keyPoints = listOf(
                "捕球と同時に右足を二塁方向へ踏み替え、頭の高さを変えずにトップを作る",
                "耳の横で素早く握り替え、コンパクトな腕の振りで低い送球を投げる",
                "二塁ベースのやや右側（一塁寄り）を目掛けると野手がタッチしやすい"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+キャッチャー+セカンド送球+ステップ",
            targetLevel = "高学年",
            estimatedMinutes = 15
        ),

        // ==================== サイン・戦術 (ID 36..39) ====================
        DrillNote(
            id = 36L,
            title = "バントシフト（無死1塁・1・2塁の守備フォーメーション）",
            category = "サイン・戦術",
            description = "相手の送りバントが予想される場面での各ポジションの役割分担を確認する。誰が捕り、誰がベースカバーに入るかをチーム全員で共有する。",
            keyPoints = listOf(
                "無死1塁：一塁手・三塁手がチャージ、二塁手が1塁カバー、遊撃手が2塁カバー",
                "捕手は全体を見渡し、「ファースト！」「セカンド！」と最初に大きな声で指示",
                "無理に2塁でアウトを狙ってオールセーフにならないよう、確実なアウトを優先"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+バントシフト+守備+フォーメーション",
            targetLevel = "高学年",
            estimatedMinutes = 20
        ),
        DrillNote(
            id = 37L,
            title = "1・3塁重盗への守備対応（カットプレーと偽投）",
            category = "サイン・戦術",
            description = "1・3塁の場面で1塁走者が二塁へ盗塁した際、3塁走者のホーム突入を防ぎつつアウトを狙うチーム連携練習。",
            keyPoints = listOf(
                "パターン1：捕手は二塁へ投げるふり（偽投）をして3塁走者の飛び出しを狙う",
                "パターン2：ピッチャーまたは二遊間がカットに入り、3塁走者が動けば即ホーム返球",
                "試合前に「今日の1・3塁シフトはどのサインか」をバッテリーと内野で確認する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+1・3塁+重盗+守備対応",
            targetLevel = "高学年",
            estimatedMinutes = 20
        ),
        DrillNote(
            id = 38L,
            title = "外野長打時の中継プレー（カットマンの位置と声掛け）",
            category = "サイン・戦術",
            description = "外野の頭を越える長打が出たとき、外野手・中継（カットマン）・ベースカバー・バックアップが一直線に並んで失点を最小限に抑える練習。",
            keyPoints = listOf(
                "カットマンは外野手と送球先ベースの一直線上に立ち、両手を上げて目標になる",
                "内野手（ベース側）が「カット！」「スルー！」「右にずれろ！」と声で誘導",
                "投手は必ず送球先の後ろ（三塁・本塁の後方）へバックアップに走る"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+中継プレー+カットマン+位置",
            targetLevel = "全体",
            estimatedMinutes = 20
        ),
        DrillNote(
            id = 39L,
            title = "2アウト時の守備・走塁の鉄則（打ったら即スタート）",
            category = "サイン・戦術",
            description = "2アウトの場面で走者・守備側それぞれが取るべき基本行動を実戦形式で覚え込む。少年野球で最も差がつきやすい基本戦術。",
            keyPoints = listOf(
                "走者：2アウトはバットに当たったらゴロでもフライでも迷わず全力スタート",
                "守備：一番近い・一番確実なフォースアウト（または一塁）で確実に3アウト目を取る",
                "ベンチも「ツーアウト！当たったらゴー！」と全員で声を合わせて確認する"
            ),
            videoUrl = "",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),

        // ==================== ルール・基礎 (ID 40..44) ====================
        DrillNote(
            id = 40L,
            title = "フォースプレーとタッチプレーの違い（どこに投げればアウト？）",
            category = "ルール・基礎",
            description = "「ベースを踏むだけでアウト（フォース）」と「体にタッチが必要なアウト（タッチ）」の違いを、実際のランナーを置いてわかりやすく確認する。",
            keyPoints = listOf(
                "後ろの塁が詰まっていて走者が進まざるを得ないときが「フォースプレー」",
                "1塁が空いているときの2塁走者や3塁走者は「タッチプレー」になる",
                "試合前に「今ランナーはどこ？フォースはどこ？」とクイズ形式で声掛けする"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+フォースプレー+タッチプレー+違い",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 41L,
            title = "タッチアップとインフィールドフライの基本ルール",
            category = "ルール・基礎",
            description = "試合で混乱しやすい2大ルール「タッチアップ（リタッチ）」と「インフィールドフライ」を、実際の場面を再現しながら理解する。",
            keyPoints = listOf(
                "フライが捕られた後にベースから離れて進塁するのがタッチアップ（早すぎるとアウト）",
                "インフィールドフライは「無死または1死で1・2塁か満塁」の内野フライで審判が宣告",
                "インフィールドフライが宣告されたら、野手が落としても打者はアウト。走者は無理に走らなくてよい"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+インフィールドフライ+ルール",
            targetLevel = "全体",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 42L,
            title = "振り逃げ（第3ストライク）が成立する条件と動き方",
            category = "ルール・基礎",
            description = "少年野球でもよく起きる「振り逃げ」の成立条件と、打者・捕手・一塁手それぞれの動き方を実演で確認する。",
            keyPoints = listOf(
                "成立条件：「1塁が空いているとき」または「2アウトのとき」に、第3ストライクを捕手が直接捕球できなかった場合",
                "打者：三振でも捕手が後ろに逸らしたら、迷わず1塁へ全力疾走する",
                "捕手：慌てずボールを拾い、打者にタッチするか確実に1塁へ送球する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+振り逃げ+ルール+条件",
            targetLevel = "高学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 43L,
            title = "ボークと牽制ルールの基本（投手が気をつけるポイント）",
            category = "ルール・基礎",
            description = "走者がいる場面で投手が反則（ボーク）を取られないための基本ルール確認。セットの静止やプレートの外し方を体で覚える。",
            keyPoints = listOf(
                "セットポジションで手と足を合わせた後、一度ピタッと止まる",
                "投球動作を始めてから途中で止めたり、偽投（1塁への投げるふり）をしない",
                "プレートを後ろに外せば野手扱いになり、自由に牽制や偽投ができる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+ボーク+ルール+わかりやすい",
            targetLevel = "高学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 44L,
            title = "グラウンドマナー・用具の大切さと試合前後の挨拶",
            category = "ルール・基礎",
            description = "野球人としての基本姿勢。グラウンドへの一礼、バット・グラブ・ヘルメットの整頓、審判や相手チームへの感謝の挨拶を習慣づける。",
            keyPoints = listOf(
                "グラウンドに出入りするときは帽子を取って一礼する",
                "グラブは捕球面を下にして伏せず、形を保つ向きでベンチに並べる",
                "打席に入るとき・交代するときは審判や相手に元気よく挨拶する"
            ),
            videoUrl = "",
            targetLevel = "初心者",
            estimatedMinutes = 10
        ),

        // ==================== テニスボール・ハンドリング系 (ID 45..46) ====================
        DrillNote(
            id = 45L,
            title = "テニスボール・ハンドリング（ソロ編：トス＆バウンド）",
            category = "全体・アップ",
            description = "テニスボールを使って1人で段階的にボール感覚と手首の柔らかさを養うハンドリング練習。1球から始めて、慣れたら2球交互で左右の持ち手を入れ替えながら挑戦する。",
            keyPoints = listOf(
                "ステップ1：1球をトスで頭より上に投げ、ボールを最後まで見て柔らかくキャッチ",
                "ステップ2：2球を交互に頭より上へトスし、左右の持ち手を入れ替えながら連続キャッチ",
                "ステップ3：1球を真下にバウンドさせ、跳ね上がってきたボールをキャッチ",
                "ステップ4：2球を交互に下にバウンドさせ、持ち手を入れ替えながらリズムよくキャッチ",
                "失敗しても笑って再チャレンジ！連続10回など小さな目標をつくると盛り上がる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+テニスボール+ハンドリング+練習",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 46L,
            title = "テニスボール・ハンドリング（ペア編：同時キャッチ＆3球ジャグリング）",
            category = "全体・アップ",
            description = "2人1組でテニスボールを投げ合い、呼吸合わせ・視野の広さ・同時処理能力を楽しく鍛えるハンドリング練習。声掛けとリズムを合わせるほど成功率が上がる。",
            keyPoints = listOf(
                "ステップ1：1球ずつ持ち、「せーの」で同時に相手へ投げてキャッチ（高さと軌道を分ける）",
                "ステップ2：1人が2球を一気に投げ、相手が両手または連続でキャッチ（交互に役割交代）",
                "ステップ3：2人で計3球を使い、ジャグリングのように呼吸を合わせて交互にトスし続ける",
                "相手の目を見て「いくよ！」「はい！」と声を掛け合い、リズムをそろえる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=野球+テニスボール+ペア+ジャグリング+ハンドリング",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),

        // ==================== 低学年・初心者向け 楽しみながら基礎を伸ばすゲーム感覚ドリル (ID 47..57) ====================
        DrillNote(
            id = 47L,
            title = "コロコロゴロ止めサッカー（ゴールキーパー捕球）",
            category = "守備",
            description = "コーン2本でゴールを作り、指導者やペアが転がすゴロをゴールキーパーのように体全体で止めるゲーム。ボールを怖がらず正面に入る姿勢が自然と身につく。",
            keyPoints = listOf(
                "最初はテニスボールや柔らかいボールを使い、恐怖心をなくす",
                "手だけで追わず、足を動かしてボールの正面に入り腰を落とす",
                "後ろに逸らさず止められたら1点！3回連続セーブなどの目標で楽しむ"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+低学年+ゴロ捕球+ゲーム+練習",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 48L,
            title = "じゃんけんフライキャッチ（反応＆落下点入り）",
            category = "守備",
            description = "指導者がボールを真上に上げながらグー・チョキ・パーを出し、選手は勝つ手を叫んでから落下点に入ってキャッチする。判断力とボールへの一歩目を楽しく鍛える。",
            keyPoints = listOf(
                "ボールが上がったらすぐ足を出して、落下点の下に体を入れる",
                "声を出してじゃんけんに答えることで、試合中の声掛けの習慣にもつながる",
                "慣れたらワンバウンドなしキャッチ、最初はワンバウンドキャッチでもOKにする"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+フライ捕球+楽しい+ドリル",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 49L,
            title = "素手・テニスボールでワニさんキャッチ（両手捕球の基本）",
            category = "守備",
            description = "グラブを着けずに素手（またはグラブの上から手を添えて）で、ワニの口のように上下からボールを挟む捕球ゲーム。両手捕球と柔らかい手の使い方を楽しく覚える。",
            keyPoints = listOf(
                "下の手（グラブ側）を広く開いて受け皿にし、上の手で優しくフタをする",
                "バウンドに合わせて膝をクッションのように柔らかく使う",
                "「パクリ！」と声に出しながら捕ると低学年もリズムをつかみやすい"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+ワニさんキャッチ+両手捕球",
            targetLevel = "初心者",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 50L,
            title = "的当てターゲットスロー（コーン・カゴ狙いゲーム）",
            category = "全体・アップ",
            description = "カラーコーンやボールカゴ、ネットに吊るした的を狙って投げる的当てゲーム。距離や的の大きさを変えることで、低学年でも楽しみながら送球コントロールを磨ける。",
            keyPoints = listOf(
                "投げたい的を真っすぐ見て、踏み出し足のつま先を的へ向ける",
                "近い距離から始めて「当たった！」という成功体験をたくさん積ませる",
                "チーム対抗で合計点を競うと集中力と応援の声が一気に高まる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+的当て+コントロール+ゲーム",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 51L,
            title = "チーム対抗リレーキャッチボール",
            category = "全体・アップ",
            description = "3〜5人1組で1列または四角形に並び、隣の選手へ正確に投げて繋ぐリレーゲーム。速さだけでなく「相手が捕りやすいボールを投げる」大切さを体感できる。",
            keyPoints = listOf(
                "捕ったらすぐ次の相手へ体を向け、ステップして胸を狙って投げる",
                "落球したらその場からやり直すルールにすると、丁寧な捕球と送球が身につく",
                "人数や距離は学年に合わせて調整し、全員が応援の声を掛け合う"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+キャッチボール+リレー+練習",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 52L,
            title = "置きティー的当てホームラン競争",
            category = "打撃",
            description = "置きティーで打ったボールを、前方に置いたコーンやネットのゾーン（1点・3点・ホームランゾーン）へ飛ばす競争ゲーム。楽しみながら強いスイングと打球方向を意識できる。",
            keyPoints = listOf(
                "ボールから目を離さず、フィニッシュまで思い切り振り切る",
                "当てにいく小さなスイングではなく、フルスイングで遠くへ飛ばす感覚を育てる",
                "順番待ちの選手は安全エリアで応援し、打ったらすぐ次の打者へ交代する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+ティーバッティング+ゲーム+低学年",
            targetLevel = "低学年",
            estimatedMinutes = 15
        ),
        DrillNote(
            id = 53L,
            title = "バウンドボール打ちゲーム（ボールを見る力）",
            category = "打撃",
            description = "指導者が正面や斜めからワンバウンドで投げた柔らかいボール（テニスボールや穴あきボール）を打つドリル。跳ね上がりを見ながらタイミングを合わせる力が身につく。",
            keyPoints = listOf(
                "ボールが地面で跳ねて頂点にくるタイミングに合わせてステップする",
                "恐怖心が少ない柔らかいボールを使い、しっかり呼び込んで打つ感覚を覚える",
                "10球中何球ヒットゾーンに飛んだか数えて自己ベスト更新を目指す"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+バウンド+バッティング+練習",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 54L,
            title = "しっぽ取り鬼ごっこ（フットワーク＆視野広げ）",
            category = "全体・アップ",
            description = "ズボンの後ろにタオルやビブスを「しっぽ」として挟み、決められたエリア内で取り合う鬼ごっこ。守備・走塁に必要なステップワークと周りを見る視野を楽しく養う。",
            keyPoints = listOf(
                "重心を低く保ち、細かいステップで素早く方向転換する",
                "1人だけを見すぎず、周囲の味方や相手の動きを広い視野で確認する",
                "1セット30〜45秒程度の短時間集中で行い、水分補給と休憩をこまめに挟む"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+しっぽ取り+アップ+アジリティ",
            targetLevel = "初心者",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 55L,
            title = "信号・色タッチ反応ダッシュ（スタートの一歩目）",
            category = "走塁",
            description = "異なる色のコーンやマーカーを数か所に置き、指導者が叫んだ色へ一斉にダッシュしてタッチする反応ゲーム。盗塁や守備の一歩目の反応速度を遊びながら高められる。",
            keyPoints = listOf(
                "スタート前は膝を軽く曲げて前傾姿勢（パワーポジション）をつくる",
                "合図が聞こえたら最初の一歩目を強く地面を蹴って飛び出す",
                "色だけでなく「1塁！」「2塁！」と塁の名前でコールすると野球の知識も一緒に身につく"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+反応ダッシュ+コーン+トレーニング",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 56L,
            title = "ベース一周リレー（ベースの踏み方＆スピード感）",
            category = "走塁",
            description = "2チームに分かれてダイヤモンドを一周し、バトン代わりに次の走者へタッチして繋ぐリレー。楽しみながらベースの回り方やスピードを落とさない走塁感覚を体感する。",
            keyPoints = listOf(
                "ベースの内側の角を左足（または走りやすい足）で踏んで大きく膨らみすぎない",
                "腕をしっかり振り、次のベースを見ながら走る",
                "安全のためベース上の接触に注意し、タッチエリアを明確にして行う"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=少年野球+ベースランニング+リレー",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),
        DrillNote(
            id = 57L,
            title = "野球クイズ！アウト・セーフ＆ポジション覚えゲーム",
            category = "ルール・基礎",
            description = "「ピッチャーはどこ？」「3アウトになったらどうなる？」など、グラウンド上で実際に動きながら答えるクイズゲーム。低学年がルールとポジションを楽しく覚えられる。",
            keyPoints = listOf(
                "「ショートに集合！」「センターに集合！」と守備位置当てゲームにすると大盛り上がり",
                "アウト・セーフのジェスチャーをみんなで真似しながらルールを体で覚える",
                "練習の最後や休憩時間に5〜10分取り入れると、次の試合への理解がぐっと深まる"
            ),
            videoUrl = "",
            targetLevel = "低学年",
            estimatedMinutes = 10
        ),

        // ==================== 米国式最新理論・コーディネーション系 (ID 58..79) ====================

        // --- 打撃（米国現代理論・5件） ---
        DrillNote(
            id = 58L,
            title = "高低3段階ティー（High / Middle / Low）",
            category = "打撃",
            description = "ティーの高さを「高め・真ん中・低め」の3段階に変え、手先で合わせず股関節の前傾角度（姿勢の傾き）でコースに対応する現代打撃ドリル。どの高さでも同じ強いスイング軌道を保つ力を養う。",
            keyPoints = listOf(
                "高めは上体をやや起こし、低めは股関節から深く前傾して目線と軸の角度で調整する",
                "手首をこねてバットを落としにいかず、おへそから回転する同じスイングを心がける",
                "高め・真ん中・低めを5球ずつローテーションし、強いライナーの打球方向を確認する",
                "頭の位置が上下にブレないよう、最後までボールの芯を見る"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+high+middle+low+tee+drill+hitting",
            targetLevel = "高学年",
            estimatedMinutes = 15,
            isFavorite = false
        ),
        DrillNote(
            id = 59L,
            title = "オフセット・オープン／クローズドティー",
            category = "打撃",
            description = "前足を少し開いたオープンスタンスや、少し閉じたクローズドスタンスでティーを打つドリル。骨盤のタメ（ヒップロード）と体の開きを抑える感覚を養い、引っ張り・逆方向どちらにも強く打てる体使いを習得する。",
            keyPoints = listOf(
                "オープンスタンスでは「後ろの股関節に体重を残す」感覚を意識して引っ張り方向へ強く打つ",
                "クローズドスタンスでは前肩が開かないように我慢し、ボールを引きつけて逆方向へライナーを打つ",
                "スタンスが変わってもインパクト時のバットの角度と体の軸が崩れないか確認する",
                "1セット5〜8球ずつ左右のスタンスを交互に行い、自分の打ちやすい感覚を言語化する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+offset+open+closed+stance+tee+drill",
            targetLevel = "高学年",
            estimatedMinutes = 15,
            isFavorite = false
        ),
        DrillNote(
            id = 60L,
            title = "ウォークスルー＆ステップバック打撃",
            category = "打撃",
            description = "1歩歩いてから打つ「ウォークスルー」と、軸足を後ろに引いて荷重してから打つ「ステップバック」の2種類の助走打撃。自然なリズムと軸足への体重移動（並進運動）を引き出し、スイングスピードを高める。",
            keyPoints = listOf(
                "ウォークスルー：後ろ足→前足の順にリズミカルに踏み出し、勢いをそのまま回転へ変える",
                "ステップバック：軸足を後ろに引いてお尻にグッと力を溜めてから前へ踏み込む",
                "手打ちにならず、地面を蹴る力（下半身主導）でバットが加速する感覚を体感する",
                "体が前に突っ込みすぎないよう、前足の壁でしっかり受け止めてフィニッシュする"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+walk+through+step+back+hitting+drill",
            targetLevel = "全体",
            estimatedMinutes = 15,
            isFavorite = false
        ),
        DrillNote(
            id = 61L,
            title = "2本ティー（アンチ・キャスティング）＆フェンスドリル",
            category = "打撃",
            description = "打つティーの手前外側に障害物となる2本目のティーを置く「アンチ・キャスティング」と、ネット（フェンス）の近くで振るドリル。バットが外から遠回りする癖を防ぎ、最短距離でボールの内側を叩く軌道を身につける。",
            keyPoints = listOf(
                "2本ティー：外側のティーにバットが当たらないよう、グリップを体の近くからインサイドアウトに出す",
                "フェンスドリル：ネットからバット1本分弱の距離に立ち、ネットを擦らずに振り切る",
                "トップからグリップを真っすぐボールへ向かって出し、ヘッドを遅らせて一気に走らせる",
                "初めはゆっくり素振りから確認し、慣れてきたら通常のスピードでティーを打つ"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+anti+casting+two+tee+fence+drill",
            targetLevel = "高学年",
            estimatedMinutes = 15,
            isFavorite = false
        ),
        DrillNote(
            id = 62L,
            title = "カウント設定ポイント打撃（実戦アプローチ）",
            category = "打撃",
            description = "「2ボール2ストライク」や「フルカウント」など試合のカウントから開始し、打球の質に点数を付けて競う実戦バッティング。ただ強く振るだけでなく、状況に応じた狙い球と強いライナーを打つ意識を育てる。",
            keyPoints = listOf(
                "例：強いライナー＋2点、進塁打やセンター返し＋1点、浅いフライ−2点、見逃し三振−2点などルールを設定",
                "2ストライク追い込まれたらスタンスを少し広くし、コースに逆らわずミート重視へ切り替える",
                "1打席ごとに「今どの球を狙ったか」を選手が自分で振り返る時間を作る",
                "チーム対抗戦にすると、低学年でも楽しみながら打球の質と選球眼が向上する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+situational+hitting+point+game+drill",
            targetLevel = "高学年",
            estimatedMinutes = 20,
            isFavorite = false
        ),

        // --- 守備・米国式捕球（8件） ---
        DrillNote(
            id = 63L,
            title = "段階式ハンドプログレッション（ソフトハンズ育成）",
            category = "守備",
            description = "「両膝立ち → 中腰ワイドベース → ステップイン」の3段階でゴロ捕球を積み上げる米国式基礎ドリル。上半身の力みを抜き、ボールの勢いを柔らかく吸収する「ソフトハンズ」とグラブの出し方を段階的に習得する。",
            keyPoints = listOf(
                "第1段階（膝立ち）：腕と手首だけでグラブを体の前に出し、ボールを柔らかく懐へ引き込む",
                "第2段階（ワイドベース）：足を大きく広げて腰を落とし、目線を低く保ったまま正面・左右を捕る",
                "第3段階（ステップ）：右足→左足のステップを入れて捕球し、そのまま胸の前へ素早く握り替える",
                "グラブの指先を地面に向け、壁を作らず下からすくい上げるように合わせる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+infield+hand+progression+soft+hands+drill",
            targetLevel = "全体",
            estimatedMinutes = 15,
            isFavorite = false
        ),
        DrillNote(
            id = 64L,
            title = "フォーコーナーズ（4角形）フットワーク送球",
            category = "守備",
            description = "4つのコーン（または塁）を四角形に配置し、ゴロ捕球からステップ・送球、併殺や中継のターン動作を連続して反復するドリル。捕ってから投げるまでの無駄のない足運びと素早い握り替えを身につける。",
            keyPoints = listOf(
                "捕球前に小さくステップを踏み、送球したい方向へお尻と足を向ける意識を持つ",
                "捕球したらグラブをおへその前に運び、両手で同時に素早くボールを握り替える",
                "時計回り・反時計回りの両方向を行い、右ターン・左ターンどちらもスムーズに回れるようにする",
                "スピードを上げる前に、まずは相手の胸に正確に投げ切るリズムを優先する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+four+corners+infield+footwork+drill",
            targetLevel = "高学年",
            estimatedMinutes = 15,
            isFavorite = false
        ),
        DrillNote(
            id = 65L,
            title = "壁当てリアクション（不規則バウンド対応）",
            category = "守備",
            description = "テニスボールやリアクションボールを壁（またはネット）に投げ、跳ね返った不規則なバウンドに瞬時に反応して捕球するドリル。予測できないイレギュラーへの反応速度と、手首の柔らかい衝撃吸収力を高める。",
            keyPoints = listOf(
                "構えの姿勢（パワーポジション）を保ち、跳ね返る瞬間に両足のかかとを軽く浮かせておく",
                "ボールがグラブ（または素手）に当たる瞬間に少し手首を引いて衝撃を和らげる",
                "近い距離から始め、慣れてきたら左右に振ったり片手捕球にもチャレンジする",
                "テニスボールなら怖がらずに前へ出られるため、低学年・初心者にもおすすめ"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+wall+ball+reaction+infield+drill",
            targetLevel = "全体",
            estimatedMinutes = 10,
            isFavorite = false
        ),
        DrillNote(
            id = 66L,
            title = "ロン・ワシントン式ショートホップ・ドリル",
            category = "守備",
            description = "MLB名コーチとして知られるロン・ワシントン氏が推奨するショートホップ練習。膝立ちから立位へと段階を上げながら、正面・フォアハンド・バックハンドの3方向すべてで「自分から前へ出てショートホップで捕る」技術を磨く。",
            keyPoints = listOf(
                "バウンドが上がり切る前の「落ち際（ショートホップ）」にグラブを差し込むイメージ",
                "正面・フォアハンド（逆シングル側ではない利き手逆）・バックハンドを各5〜10球ずつ行う",
                "グラブを後ろへ引くのではなく、ボールの軌道に向かって前へ押し出すように捕る",
                "顔とグラブの距離を近づけ、最後までボールがポケットに入る瞬間を目で追う"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=Ron+Washington+infield+short+hop+drill",
            targetLevel = "高学年",
            estimatedMinutes = 15,
            isFavorite = false
        ),
        DrillNote(
            id = 67L,
            title = "パンケーキグラブ（当て捕り）／素手ショートホップ",
            category = "守備",
            description = "平らな板状グラブ（パンケーキグラブ）や素手を使い、ショートホップのボールを手のひら側で柔らかく当てて反対の手で素早く挟み込むドリル。握り替えのスピードと正確な捕球ポイント（体の前）を体得する。",
            keyPoints = listOf(
                "ボールを掴もうとせず、左手のひら（グラブ面）で優しく止めて右手ですぐに蓋をする",
                "当て捕りの位置が体の下に入りすぎないよう、目の前の見やすい位置でボールを迎える",
                "最初はテニスボールや軟らかいボールで恐怖心をなくし、慣れたら軟式球へ移行する",
                "捕った直後にトップの位置へ素早くボールを運ぶ動作までセットで行う"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+flat+glove+pancake+short+hop+drill",
            targetLevel = "全体",
            estimatedMinutes = 10,
            isFavorite = false
        ),
        DrillNote(
            id = 68L,
            title = "ショートホップ・ガントレット（連続積極捕球）",
            category = "守備",
            description = "指導者やペアが正面・左右へテンポよく連続でショートホップをトスし、選手が低い目線を保ったまま次々とさばいていくドリル。捕りにくいハーフバウンドを待たず、積極的に前へ出て捕る習慣を養う。",
            keyPoints = listOf(
                "1球捕ったらすぐ足を動かし、腰の高さを変えずに次のボールへ素早く構え直す",
                "「待つ」のではなく、1歩前へ出てショートホップに変える意識を徹底する",
                "1セット6〜8球の短時間集中で行い、リズムよくテンポを保って繰り返す",
                "捕球のたびに声を出して、試合さながらの集中力とリズムを作る"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+short+hop+gauntlet+infield+drill",
            targetLevel = "高学年",
            estimatedMinutes = 10,
            isFavorite = false
        ),
        DrillNote(
            id = 69L,
            title = "フラミンゴ・インフィールドドリル（右・左・捕球のリズム）",
            category = "守備",
            description = "片足立ち（フラミンゴ姿勢）からスタートし、「右足→左足→捕球」のリズムでボールへ入り込むフットワークドリル。止まった状態からではなく、動きながら打球に入る内野守備の理想的なリズムとバランスを体得する。",
            keyPoints = listOf(
                "右投げの場合、左足（または右足）で片足バランスを取った状態から「右・左・捕球」と声に出して踏み出す",
                "足を着くタイミングとグラブが地面に近づくタイミングをぴったり合わせる",
                "捕球後はそのまま「右・左・送球」の流れにつなげ、一連のリズムで体が動くようにする",
                "バランスを崩しやすい低学年にも、片足立ち遊び感覚で楽しくフットワークを教えられる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+flamingo+infield+footwork+drill",
            targetLevel = "低学年",
            estimatedMinutes = 10,
            isFavorite = false
        ),
        DrillNote(
            id = 70L,
            title = "外野ドロップステップ＆クロウホップ送球",
            category = "守備",
            description = "頭上や左右のフライに対して後ろ足を素早く開く「ドロップステップ」と、捕球後の勢いを送球に乗せる「クロウホップ」を組み合わせた外野手必須ドリル。一歩目の速さと低く強い返球を同時に磨く。",
            keyPoints = listOf(
                "ドロップステップ：打球方向側の足を真後ろ斜め45度へ素早く引き、体を半身にして全力で追う",
                "落下地点では捕球の1〜2歩手前から前へ踏み込む助走スペースを作り、走りながら捕る",
                "クロウホップ：捕球直後に後ろ足を大きく前へステップ（または軽くホップ）し、体重を乗せて低く投げる",
                "中継（カットマン）の胸から頭の高さを狙い、ワンバウンドでも届く強い送球を意識する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+outfield+drop+step+crow+hop+drill",
            targetLevel = "全体",
            estimatedMinutes = 15,
            isFavorite = false
        ),

        // --- バッテリー（1件） ---
        DrillNote(
            id = 71L,
            title = "距離段階ターゲットスロー（コマンド力育成）",
            category = "バッテリー",
            description = "9m → 12m → 14m（学童規定距離近く）と段階的に距離を伸ばしながら、ネットの的や捕手のミットを狙って成功率を記録する制球力（コマンド）ドリル。ただ漫然と投げるのではなく、狙って当てる集中力を養う。",
            keyPoints = listOf(
                "9mで5球中4球当たったら12mへ、さらにクリアしたら14mへ進むゲーム形式で取り組む",
                "距離が伸びてもフォームを崩さず、ステップ足と目線を的へ真っすぐ向け続ける",
                "外れたときは「高かった・低かった・左右に抜けた」とリリースポイントの原因を1球ごとに確認する",
                "成長期の肩肘を守るため、1日の合計球数上限を決めて全力投球しすぎないようにする"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=youth+baseball+pitching+command+target+drill",
            targetLevel = "高学年",
            estimatedMinutes = 15,
            isFavorite = false
        ),

        // --- サイン・戦術（2件） ---
        DrillNote(
            id = 72L,
            title = "少人数シチュエーション・ミニゲーム（SSG / 制約主導）",
            category = "サイン・戦術",
            description = "「1死2塁・カウント1-1」など特定の試合状況と人数（例：4対4〜6対6）を固定して行うミニゲーム（Small-Sided Game）。指導者が細かく指示しすぎず、制約の中で選手自身が考えて判断・声掛けする力を育てる。",
            keyPoints = listOf(
                "例：「1死2塁でゴロならどこへ投げる？」「外野へ抜けたらどう動く？」を選手同士で相談させる",
                "人数を絞ることで1人あたりの打席数・守備機会が大幅に増え、全員が主体的に参加できる",
                "プレー後に「今の判断はどうだった？」と問いかけ、正解を押し付けず気づきを引き出す",
                "「ゴロで進塁できたら＋1点」など状況別のボーナス点を設けると戦術理解が一気に深まる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+small+sided+games+situational+practice",
            targetLevel = "全体",
            estimatedMinutes = 25,
            isFavorite = false
        ),
        DrillNote(
            id = 73L,
            title = "実戦カットオフ判断ドリル（止める・通す・別塁送球）",
            category = "サイン・戦術",
            description = "走者を実際に置いて外野から長打を想定した返球を行い、内野のカットマンが捕手や内野手のコールを聞いて「中継で止める／本塁へ通す／2塁・3塁へ送る」を瞬時に判断する連携ドリル。",
            keyPoints = listOf(
                "捕手（または指示役）は「カット！」「スルー（通せ）！」「セカンド！」と大きく明確にコールする",
                "カットマンは外野手と目標塁を結ぶ一直線上に素早く入り、両手を挙げて的になる",
                "「カット！」と言われたら捕球して次の塁の走者を確認し、無駄な進塁を確実に防ぐ",
                "送球が逸れた場合はコールに関わらずカットマンが積極的に止めて失点を防ぐ判断も練習する"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+cutoff+relay+decision+drill",
            targetLevel = "高学年",
            estimatedMinutes = 20,
            isFavorite = false
        ),

        // --- 全体・アップ／アームケア＆コーディネーション（6件） ---
        DrillNote(
            id = 74L,
            title = "アームケア・バンド＆肩甲骨アクティブアップ",
            category = "全体・アップ",
            description = "トレーニングチューブ（ゴムバンド）を使ったプルアパートやノーマネードリル、肩甲骨回しなど、投球前後に肩肘を守る米国式アームケア・ルーティン。ケガ予防と投球時の肩甲骨の可動域アップを両立する。",
            keyPoints = listOf(
                "バンド・プルアパート：両腕を前に伸ばして胸を開くようにチューブを引き、肩甲骨を寄せる（10回）",
                "ノーマネードリル：肘を脇腹に付けたまま手のひらを上にして外へ開き、インナーマッスルを活性化",
                "強い負荷は不要。反動を使わずゆっくりコントロールして動かし、肩周りが温まる感覚を作る",
                "キャッチボール前の5分と練習後のクールダウンに習慣化すると野球肘・肩痛の予防に効果的"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=youth+baseball+arm+care+band+warmup+routine",
            targetLevel = "全体",
            estimatedMinutes = 10,
            isFavorite = false
        ),
        DrillNote(
            id = 75L,
            title = "ボールドロップ反応ダッシュ（視覚反応＆切り返し）",
            category = "全体・アップ",
            description = "パートナーが手を広げてボールを持ち、選手がバックペダル（後ろ走り）やサイドシャッフルをしている最中にボールを落とした瞬間、2バウンド以内にキャッチしにダッシュする視覚反応ドリル。",
            keyPoints = listOf(
                "相手の手元をしっかり見続け、ボールが離れた瞬間に素早く前傾姿勢へ切り替えてダッシュする",
                "バックペダルやシャッフル中は重心を高くせず、いつでも止まって踏み出せる姿勢を保つ",
                "左右どちらの手から落とすかランダムにすると、守備の一歩目の反応速度が大きく向上する",
                "まずは近い距離（3〜4m）から始め、成功したら少しずつ距離を広げてレベルアップする"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=baseball+ball+drop+reaction+sprint+drill",
            targetLevel = "全体",
            estimatedMinutes = 10,
            isFavorite = false
        ),
        DrillNote(
            id = 76L,
            title = "5-10-5 プロアジリティ＆コーン切り返し",
            category = "全体・アップ",
            description = "5ヤード（約4.5m）間隔で3つのコーンを並べ、中央から「右へ5m→左へ10m→中央へ5m」と全力で切り返す定番アジリティドリル。スプリント・シャッフル・バックペダルを交え、静かな減速と鋭い再加速を養う。",
            keyPoints = listOf(
                "コーン手前でドタバタと大股にならず、細かいステップで重心を低く落として素早く減速する",
                "切り返すときは外側の足で強く地面を押し、体を進行方向へ倒して一気に再加速する",
                "タイムを測ったり、2人同時スタートで競ったりすると集中力とゲーム性が高まる",
                "低学年は距離を3m-6m-3mに縮め、安全に方向転換できるペースから始める"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=5-10-5+pro+agility+shuttle+cone+drill+youth",
            targetLevel = "全体",
            estimatedMinutes = 10,
            isFavorite = false
        ),
        DrillNote(
            id = 77L,
            title = "ラダー・フットワーク（イン＆アウト／イッキーシャッフル）",
            category = "全体・アップ",
            description = "トレーニングラダー（または地面に引いた線）を使い、「イン＆アウト」や「イッキーシャッフル（2歩入れて1歩外）」など多彩なステップを行うドリル。守備や走塁に直結する接地リズムと重心操作を養う。",
            keyPoints = listOf(
                "かかとをベタッと着かず、母指球（足の裏の前側）で軽くリズミカルに地面を弾く",
                "腕をしっかり振り、下半身と上半身が連動した姿勢をキープする",
                "速く動くことよりも、まずはラダーを踏まずに正確なリズムでステップすることを優先する",
                "慣れてきたら足元を見すぎず前を向いて行い、実戦の視野に近い状態でステップを刻む"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=agility+ladder+in+and+out+ickey+shuffle+baseball",
            targetLevel = "全体",
            estimatedMinutes = 10,
            isFavorite = false
        ),
        DrillNote(
            id = 78L,
            title = "2ボール同時クロスキャッチ＆色反応",
            category = "全体・アップ",
            description = "2つのカラーボール（またはテニスボール）を同時にトスして両手を交差させて捕るクロスキャッチや、トス直後に指定された色だけを捕る反応ドリル。目と手の協応性（ハンドアイコーディネーション）を楽しく鍛える。",
            keyPoints = listOf(
                "クロスキャッチ：左右同時に投げられたボールに対し、腕を交差させて素早く左右逆の手で捕る",
                "色反応キャッチ：赤と青の2球を同時に投げ、指導者が叫んだ色のボールだけを正確にキャッチする",
                "ボールを体の前で捉え、指先まで柔らかく使ってしっかり握り込む",
                "失敗しても笑いながら何度も挑戦できるため、アップ時の集中スイッチ入れに最適"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=two+ball+hand+eye+coordination+reaction+drill+baseball",
            targetLevel = "低学年",
            estimatedMinutes = 10,
            isFavorite = false
        ),
        DrillNote(
            id = 79L,
            title = "アニマルウォーク＆片足ピタッと着地サーキット",
            category = "全体・アップ",
            description = "クマ歩き（ベアクロール）・クモ歩き（クラブウォーク）・カエルジャンプなどの動物歩きと、ジャンプ後に片足でピタッと止まる着地動作を組み合わせた基礎運動サーキット。体幹・股関節・バランス能力を総合的に育てる。",
            keyPoints = listOf(
                "クマ歩き：お尻を上げすぎず、手と反対の足をリズムよく前に出して体幹を安定させる",
                "クモ歩き：お腹を上にして手足で進み、肩甲骨周りと体幹の裏側をバランスよく刺激する",
                "片足ピタッと着地：前や横へ軽くジャンプした後、片足で膝を柔らかく曲げて3秒間ブレずに静止する",
                "リレー形式やサーキット形式にすると低学年・初心者でも夢中になって全身運動ができる"
            ),
            videoUrl = "https://www.youtube.com/results?search_query=youth+animal+walk+single+leg+landing+coordination+drill",
            targetLevel = "初心者",
            estimatedMinutes = 10,
            isFavorite = false
        )
    )
}
