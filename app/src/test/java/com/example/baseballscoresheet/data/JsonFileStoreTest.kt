package com.example.baseballscoresheet.data

import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JsonFileStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Serializable
    data class SampleItem(
        val id: Int,
        val name: String
    )

    @Test
    fun readAndWriteList_roundTripsAndIgnoresUnknownKeys() {
        val store = JsonFileStore(tempFolder.newFolder("list_store"))
        val file = store.file("items.json")

        // 未存在時は空リスト
        assertEquals(emptyList<SampleItem>(), store.readList<SampleItem>(file))
        assertNull(store.lastError.value)

        val items = listOf(SampleItem(1, "Alpha"), SampleItem(2, "Beta"))
        assertTrue(store.writeList(file, items))
        // storageJson はコンパクト出力（改行なし）
        assertFalse(file.readText().contains("\n"))
        assertEquals(items, store.readList<SampleItem>(file))

        // 未知キーを含む整形 JSON でも読み込める
        file.writeText("""[{"id": 3, "name": "Gamma", "unknownField": true}]""")
        assertEquals(listOf(SampleItem(3, "Gamma")), store.readList<SampleItem>(file))
    }

    @Test
    fun readAndWriteObject_roundTripsAndDeletesWhenNull() {
        val store = JsonFileStore(tempFolder.newFolder("obj_store"))
        val file = store.file("settings.json")

        assertNull(store.readObject<SampleItem>(file))

        val item = SampleItem(42, "Config")
        assertTrue(store.writeObject(file, item))
        assertEquals(item, store.readObject<SampleItem>(file))

        // null を書き込むとファイルが削除される
        assertTrue(store.writeObject<SampleItem>(file, null))
        assertFalse(file.exists())
        assertNull(store.readObject<SampleItem>(file))
    }

    @Test
    fun corruptedList_quarantinesBlocksEmptyOverwriteAndRecoversOnValidWrite() {
        val dir = tempFolder.newFolder("corrupted_list")
        val store = JsonFileStore(dir)
        val file = store.file("broken_list.json")
        file.writeText("{ invalid json")

        val read = store.readList<SampleItem>(file)
        assertEquals(emptyList<SampleItem>(), read)
        val err = requireNotNull(store.lastError.value)
        assertEquals("broken_list.json", err.fileName)
        assertEquals("readList", err.operation)
        val quarantinedName = requireNotNull(err.quarantinedFileName)
        assertTrue(quarantinedName.startsWith("broken_list.json.corrupted."))
        assertTrue(File(dir, quarantinedName).exists())

        // 破損記録済みのファイルへの空リスト上書きはブロックされる
        assertFalse(store.writeList(file, emptyList<SampleItem>()))
        assertEquals("writeList_blocked_corrupted", store.lastError.value?.operation)

        // 非空データの書き込みは許可され、破損フラグが解除される
        val recovered = listOf(SampleItem(1, "Recovered"))
        assertTrue(store.writeList(file, recovered))
        assertEquals(recovered, store.readList<SampleItem>(file))

        // 解除後は空リストの書き込みも可能
        assertTrue(store.writeList(file, emptyList<SampleItem>()))
        assertEquals(emptyList<SampleItem>(), store.readList<SampleItem>(file))
    }

    @Test
    fun corruptedObject_quarantinesBlocksNullOverwriteAndRecoversOnValidWrite() {
        val dir = tempFolder.newFolder("corrupted_obj")
        val store = JsonFileStore(dir)
        val file = store.file("broken_obj.json")
        file.writeText("not-an-object")

        assertNull(store.readObject<SampleItem>(file))
        val err = requireNotNull(store.lastError.value)
        assertEquals("readObject", err.operation)
        assertNotNull(err.quarantinedFileName)

        // 破損状態のファイルへの null 書き込み（削除）はブロックされる
        assertFalse(store.writeObject<SampleItem>(file, null))
        assertEquals("writeObject_blocked_corrupted", store.lastError.value?.operation)

        // 正常オブジェクト書き込みで解除
        val valid = SampleItem(7, "OK")
        assertTrue(store.writeObject(file, valid))
        assertEquals(valid, store.readObject<SampleItem>(file))

        // 解除後は null 削除が可能
        assertTrue(store.writeObject<SampleItem>(file, null))
        assertFalse(file.exists())
    }

    @Test
    fun quarantineCorruptedFile_returnsNullForMissingFileAndAvoidsNameCollision() {
        val dir = tempFolder.newFolder("quarantine_collision")
        val store = JsonFileStore(dir)

        assertNull(store.quarantineCorruptedFile(store.file("missing.json")))

        val file = store.file("dup.json")
        file.writeText("bad1")
        val first = requireNotNull(store.quarantineCorruptedFile(file))
        assertTrue(first.exists())

        file.writeText("bad2")
        val second = requireNotNull(store.quarantineCorruptedFile(file))
        assertTrue(second.exists())
        assertTrue(first.name != second.name)
    }

    @Test
    fun writeTextAtomically_createsParentDirsOverwritesCleanlyAndLeavesNoTempFiles() {
        val baseDir = tempFolder.newFolder("atomic_store")
        val store = JsonFileStore(baseDir)
        val nestedTarget = File(baseDir, "nested/sub/data.json")

        store.writeTextAtomically(nestedTarget, """{"step":1}""")
        assertEquals("""{"step":1}""", nestedTarget.readText())

        // 既存ファイルへの上書きを複数回実行
        store.writeTextAtomically(nestedTarget, """{"step":2,"msg":"日本語"}""")
        assertEquals("""{"step":2,"msg":"日本語"}""", nestedTarget.readText())

        val leftoverTmp = nestedTarget.parentFile?.listFiles()?.filter {
            it.name.endsWith(".tmp") || it.name.endsWith(".bak")
        }.orEmpty()
        assertEquals(emptyList<File>(), leftoverTmp)
    }

    @Test
    fun readList_blankFileReturnsEmptyWithoutMarkingCorrupted() {
        val baseDir = tempFolder.newFolder("blank_json_test")
        val store = JsonFileStore(baseDir)
        val blankFile = File(baseDir, "blank.json").apply { writeText("   \n  ") }

        val read = store.readList<String>(blankFile)
        assertEquals(emptyList<String>(), read)
        // 空ファイルは破損扱いではないので空リストの保存がブロックされない
        assertEquals(true, store.writeList(blankFile, emptyList<String>()))
    }

    @Test
    fun readListAndObject_stripUtf8BomAndCoerceNullToDefault() {
        val dir = tempFolder.newFolder("bom_coerce")
        val store = JsonFileStore(dir)
        val listFile = store.file("items_bom.json").apply {
            writeText("\uFEFF[{\"id\":1,\"name\":\"太郎\"}]")
        }
        val items = store.readList<SampleItem>(listFile)
        assertEquals(listOf(SampleItem(1, "太郎")), items)

        val objFile = store.file("item_bom.json").apply {
            writeText("\uFEFF{\"id\":2,\"name\":\"花子\",\"extra\":true}")
        }
        val item = store.readObject<SampleItem>(objFile)
        assertEquals(SampleItem(2, "花子"), item)
        assertNull(store.lastError.value)
    }

    @Test
    fun readObject_blankFileReturnsNullWithoutQuarantine() {
        val store = JsonFileStore(tempFolder.newFolder("blank_obj"))
        val file = store.file("blank_settings.json").apply { writeText("   \n\t  ") }
        val result: SampleItem? = store.readObject(file)
        assertNull(result)
        assertTrue(file.exists())
        assertTrue(file.parentFile?.listFiles()?.none { it.name.contains(".corrupted.") } == true)
    }
}
