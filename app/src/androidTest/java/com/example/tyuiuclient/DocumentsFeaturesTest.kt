package com.example.tyuiuclient

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DocumentsFeaturesTest {
    @Test
    fun privateListingParsesQuotaFoldersAndFilesWithoutNetwork() {
        val html = """
            <form><input type="hidden" name="files_filemanager" value="4321">
            <input type="hidden" name="sesskey" value="test-only">
            <script>var options = {"areamaxbytes":104857600};</script></form>
        """.trimIndent()
        val result = PrivateFilesParser.load(html, "/Учёба/") { raw ->
            val url = raw.toHttpUrl()
            assertEquals("educon2.tyuiu.ru", url.host)
            assertEquals("list", url.queryParameter("action"))
            assertEquals("4321", url.queryParameter("itemid"))
            assertEquals("/Учёба/", url.queryParameter("filepath"))
            """{"filesize":3145728,"list":[
                {"type":"folder","filename":".","filepath":"/Учёба/Тест/","fullname":"Тест"},
                {"type":"file","filename":"Лекция.pdf","filepath":"/Учёба/","size":3145728,"url":"https://educon2.tyuiu.ru/draftfile.php/100/user/draft/4321/a.pdf"},
                {"type":"file","filename":"external.txt","filepath":"/Учёба/","url":"https://example.com/a"}
            ]}"""
        }
        assertEquals(3145728L, result.usedBytes)
        assertEquals(104857600L, result.quotaBytes)
        assertTrue(result.quotaFromServer)
        assertTrue(result.items.first().isFolder)
        assertEquals("/Учёба/Тест/", result.items.first().path)
        assertNull(result.items.first { it.name == "external.txt" }.downloadUrl)
        assertNotNull(result.items.first { it.name == "Лекция.pdf" }.downloadUrl)
    }

    @Test
    fun savedFilesIsolatedByAccountAndResourceId() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val a = "test-a-" + UUID.randomUUID()
        val b = "test-b-" + UUID.randomUUID()
        try {
            val one = SavedDocumentStore.save(context, a, "resource1", "Лекция", "../../тест.pdf", byteArrayOf(1,2))
            val two = SavedDocumentStore.save(context, b, "resource1", "Лекция", "тест.pdf", byteArrayOf(3))
            val different = SavedDocumentStore.save(context, a, "resource2", "Лекция 2", "тест.pdf", byteArrayOf(4))
            assertEquals("тест.pdf", one.name)
            assertNotEquals(one.absolutePath, two.absolutePath)
            assertNotEquals(one.absolutePath, different.absolutePath)
            assertArrayEquals(byteArrayOf(1,2), SavedDocumentStore.find(context,a,"resource1")!!.readBytes())
            assertArrayEquals(byteArrayOf(3), SavedDocumentStore.find(context,b,"resource1")!!.readBytes())
            assertEquals(2, SavedDocumentStore.list(context,a).size)
            assertEquals(1, SavedDocumentStore.list(context,b).size)
            // Replacing an existing resource should update, not duplicate.
            SavedDocumentStore.save(context,a,"resource1","Новая лекция","новый.pdf",byteArrayOf(5))
            assertEquals(2, SavedDocumentStore.list(context,a).size)
            assertFalse(one.exists())
            assertArrayEquals(byteArrayOf(5), SavedDocumentStore.find(context,a,"resource1")!!.readBytes())
            val document = SavedDocumentStore.list(context,a).first { it.title == "Новая лекция" }
            assertTrue(SavedDocumentStore.delete(context,a,document.id))
            assertNull(SavedDocumentStore.find(context,a,"resource1"))
            assertNotNull(SavedDocumentStore.find(context,b,"resource1"))
        } finally {
            listOf(a,b).forEach { account ->
                SavedDocumentStore.list(context, account).forEach { SavedDocumentStore.delete(context,account,it.id) }
            }
        }
    }
}
