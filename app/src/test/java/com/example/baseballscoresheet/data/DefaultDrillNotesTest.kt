package com.example.baseballscoresheet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultDrillNotesTest {

    @Test
    fun allDefaultDrillsHaveUniqueIdsAndValidFields() {
        val drills = DefaultDrillNotes.all()
        assertTrue("デフォルトドリルは30件以上あること", drills.size >= 30)

        val ids = drills.map { it.id }
        assertEquals("IDに重複がないこと", drills.size, ids.toSet().size)

        val titles = drills.map { it.title.trim() }
        assertEquals("タイトルに重複がないこと", drills.size, titles.toSet().size)

        drills.forEach { note ->
            assertTrue("タイトルが空でないこと: id=${note.id}", note.title.isNotBlank())
            assertTrue("説明が空でないこと: id=${note.id}", note.description.isNotBlank())
            assertTrue("ポイントが1件以上あること: id=${note.id}", note.keyPoints.isNotEmpty())
            assertTrue("目安時間が正の値であること: id=${note.id}", note.estimatedMinutes > 0)
        }
    }

    @Test
    fun allCategoriesAreCovered() {
        val drills = DefaultDrillNotes.all()
        val categories = drills.map { it.category }.toSet()
        val expected = setOf("守備", "打撃", "走塁", "バッテリー", "サイン・戦術", "全体・アップ", "ルール・基礎")
        assertTrue("全7カテゴリが網羅されていること: actual=$categories", categories.containsAll(expected))
    }

    @Test
    fun juniorAndHandlingDrillsAreIncluded() {
        val drills = DefaultDrillNotes.all()
        assertTrue("SEED_VERSION が 3 以上であること", DefaultDrillNotes.SEED_VERSION >= 3)
        assertTrue("デフォルトドリルは55件以上あること: actual=${drills.size}", drills.size >= 55)

        val handlingDrills = drills.filter { it.title.contains("ハンドリング") }
        assertTrue("ソロ編・ペア編のハンドリングドリルが含まれること", handlingDrills.size >= 2)
        assertTrue("ソロ編が含まれること", handlingDrills.any { it.title.contains("ソロ") })
        assertTrue("ペア編が含まれること", handlingDrills.any { it.title.contains("ペア") })

        val juniorAndBeginnerCount = drills.count { it.targetLevel == "低学年" || it.targetLevel == "初心者" }
        assertTrue("低学年・初心者向けドリルが15件以上あること: actual=$juniorAndBeginnerCount", juniorAndBeginnerCount >= 15)
    }

    @Test
    fun modernUsAndCoordinationDrillsAreIncluded() {
        val drills = DefaultDrillNotes.all()
        assertTrue("SEED_VERSION が 4 以上であること", DefaultDrillNotes.SEED_VERSION >= 4)
        assertEquals("デフォルトドリルは79件であること", 79, drills.size)

        val expectedNewIds = (58L..79L).toSet()
        val actualIds = drills.map { it.id }.toSet()
        assertTrue("新規固定ID 58..79 がすべて含まれること", actualIds.containsAll(expectedNewIds))

        val newDrills = drills.filter { it.id in expectedNewIds }
        assertEquals("新規ドリルは22件であること", 22, newDrills.size)
        newDrills.forEach { note ->
            assertTrue("新規ドリルのkeyPointsは3件以上であること: id=${note.id}", note.keyPoints.size >= 3)
            assertTrue("新規ドリルのvideoUrlはhttpsスキームであること: id=${note.id}", note.videoUrl.startsWith("https://"))
        }

        // カテゴリ別追加件数の確認（既存57件＋新規22件）
        assertEquals("守備は19件（既存11+新規8）であること", 19, drills.count { it.category == "守備" })
        assertEquals("打撃は15件（既存10+新規5）であること", 15, drills.count { it.category == "打撃" })
        assertEquals("バッテリーは7件（既存6+新規1）であること", 7, drills.count { it.category == "バッテリー" })
        assertEquals("サイン・戦術は7件（既存5+新規2）であること", 7, drills.count { it.category == "サイン・戦術" })
        assertEquals("全体・アップは17件（既存11+新規6）であること", 17, drills.count { it.category == "全体・アップ" })
    }
}
