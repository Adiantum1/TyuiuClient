package com.example.tyuiuclient

import android.content.Context
import android.content.Intent
import android.util.AtomicFile
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

const val PRIVATE_FILES_URL = "https://educon2.tyuiu.ru/user/files.php"
private const val DEFAULT_PRIVATE_QUOTA = 100L * 1024L * 1024L

data class PrivateFileItem(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val isFolder: Boolean,
    val downloadUrl: String?,
)

data class PrivateFilesData(
    val path: String,
    val items: List<PrivateFileItem>,
    val usedBytes: Long,
    val quotaBytes: Long,
    val quotaFromServer: Boolean,
    val quotaEstimate: Boolean,
)

/** Uses the same read-only draft listing as Moodle's own file manager. */
object PrivateFilesParser {
    fun load(html: String, path: String, requestText: (String) -> String): PrivateFilesData {
        val doc = Jsoup.parse(html, PRIVATE_FILES_URL)
        val itemId = doc.selectFirst("input[name=files_filemanager]")
            ?.attr("value")?.toLongOrNull()?.takeIf { it > 0 }
            ?: error("Educon не предоставил данные личных файлов.")
        val sesskey = doc.selectFirst("input[name=sesskey]")?.attr("value")
            ?.takeIf { it.isNotBlank() }
            ?: Regex("""["']sesskey["']\s*:\s*["']([^"']+)["']""")
                .find(html)?.groupValues?.getOrNull(1)
            ?: error("Сессия Educon недоступна.")
        val serverLimit = doc.select("[data-areamaxbytes]").asSequence()
            .mapNotNull { it.attr("data-areamaxbytes").toLongOrNull() }.firstOrNull()
            ?: doc.select("a[href*=draftfiles_manager.php], object[data*=draftfiles_manager.php]")
                .asSequence().mapNotNull { el ->
                    val raw = el.absUrl(if (el.hasAttr("href")) "href" else "data")
                    raw.toHttpUrlOrNull()?.queryParameter("areamaxbytes")?.toLongOrNull()
                }.firstOrNull()
            ?: Regex("""["']?areamaxbytes["']?\s*:\s*(-?\d+)""")
                .find(html)?.groupValues?.getOrNull(1)?.toLongOrNull()
        val normalPath = normalizeFolder(path)
        val url = "https://educon2.tyuiu.ru/repository/draftfiles_ajax.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "list")
            .addQueryParameter("itemid", itemId.toString())
            .addQueryParameter("filepath", normalPath)
            .addQueryParameter("sesskey", sesskey)
            .build().toString()
        // Never surface exceptions containing the authenticated request URL.
        val response = try { requestText(url) } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error("Не удалось получить личные файлы из Educon.") }
        val data = runCatching { JSONObject(response) }.getOrElse {
            error("Educon вернул неожиданный формат личных файлов.")
        }
        check(!data.has("error") && !data.has("exception")) { "Educon не разрешил просмотр личных файлов." }
        val listing = data.optJSONArray("list") ?: error("Educon не вернул список личных файлов.")
        val usedWithoutReferences = data.optString("filesize_without_references").toLongOrNull()
        val total = data.optString("filesize").toLongOrNull()
            ?: error("Educon не вернул объём личных файлов.")
        val entries = (0 until listing.length()).mapNotNull { index ->
            val item = listing.optJSONObject(index) ?: return@mapNotNull null
            val folder = item.optString("type") == "folder"
            val itemPath = normalizeFolder(item.optString("filepath").ifBlank { normalPath })
            val name = if (folder) item.optString("fullname").ifBlank {
                itemPath.trimEnd('/').substringAfterLast('/')
            } else item.optString("filename").ifBlank { item.optString("fullname") }
            if (name.isBlank() || (!folder && name == ".")) return@mapNotNull null
            val rawUrl = item.optString("url").replace("&amp;", "&")
            val fileUrl = rawUrl.toHttpUrlOrNull()?.takeIf {
                it.isHttps && it.host == "educon2.tyuiu.ru" &&
                    (it.encodedPath.startsWith("/draftfile.php/") || it.encodedPath == "/draftfile.php")
            }?.toString()
            PrivateFileItem(name, itemPath, item.optLong("size", 0).coerceAtLeast(0), folder, fileUrl)
        }.sortedWith(compareByDescending<PrivateFileItem> { it.isFolder }.thenBy { it.name.lowercase() })
        return PrivateFilesData(
            normalPath, entries, (usedWithoutReferences ?: total).coerceAtLeast(0),
            serverLimit?.takeIf { it != 0L } ?: DEFAULT_PRIVATE_QUOTA,
            serverLimit != null && serverLimit != 0L,
            usedWithoutReferences == null,
        )
    }

    private fun normalizeFolder(path: String): String {
        val parts = path.split('/').filter { it.isNotBlank() }
        check(parts.none { it == "." || it == ".." || it.contains('\\') }) { "Некорректная папка Educon." }
        return if (parts.isEmpty()) "/" else parts.joinToString("/", prefix = "/", postfix = "/")
    }
}

data class SavedDocument(
    val id: String,
    val title: String,
    val file: File,
    val sizeBytes: Long,
    val savedAt: Long,
)

/** Stores account-specific documents in durable app-private storage (not the OS cache). */
object SavedDocumentStore {
    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun accountDir(context: Context, accountId: String): File {
        require(accountId.isNotBlank()) { "Нет активного аккаунта." }
        return File(File(context.filesDir, "saved_documents"), hash(accountId))
    }

    private fun entryDir(context: Context, accountId: String, id: String): File {
        require(id.matches(Regex("[a-f0-9]{64}"))) { "Некорректный ID документа." }
        return File(accountDir(context, accountId), id)
    }

    private fun safeName(name: String): String {
        val safe = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[\p{Cntrl}/\\:*?"<>|]"""), "_").trim()
        if (safe.isBlank() || safe == "." || safe == "..") return "document"
        if (safe.toByteArray(Charsets.UTF_8).size <= 220) return safe
        // Android filesystems typically limit a single filename to 255 bytes, not characters.
        fun truncateUtf8(value: String, maxBytes: Int): String {
            var end = minOf(value.length, maxBytes)
            while (end > 0) {
                val part = value.substring(0, end)
                if (!Character.isHighSurrogate(part.last()) && part.toByteArray(Charsets.UTF_8).size <= maxBytes) {
                    return part
                }
                end--
            }
            return ""
        }
        val dot = safe.lastIndexOf('.')
        val ext = if (dot > 0) truncateUtf8(safe.substring(dot), 35) else ""
        val base = if (dot > 0) safe.substring(0, dot) else safe
        return truncateUtf8(base, 220 - ext.toByteArray(Charsets.UTF_8).size).ifBlank { "document" } + ext
    }

    @Synchronized
    fun save(context: Context, accountId: String, sourceKey: String, title: String, fileName: String, bytes: ByteArray): File {
        val id = hash(sourceKey)
        val dir = entryDir(context, accountId, id)
        val content = File(dir, "content")
        check(content.exists() || content.mkdirs()) { "Не удалось создать папку документа." }
        val cleanName = safeName(fileName)
        val file = File(content, cleanName)
        val before = readEntry(dir)
        // Temporary file and rename keep any previous copy usable if a download/write fails.
        val staging = File(content, ".pending-${UUID.randomUUID()}")
        try {
            staging.outputStream().use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            check(staging.renameTo(file)) { "Не удалось сохранить документ." }
            val metadata = JSONObject().put("title", title.ifBlank { cleanName })
                .put("fileName", cleanName).put("savedAt", System.currentTimeMillis())
            val atomic = AtomicFile(File(dir, "metadata.json"))
            val output = atomic.startWrite()
            try {
                output.write(metadata.toString().toByteArray(Charsets.UTF_8))
                atomic.finishWrite(output)
            } catch (e: Exception) {
                atomic.failWrite(output)
                throw e
            }
            if (before != null && before.file != file) before.file.delete()
            return file
        } finally {
            if (staging.exists()) staging.delete()
        }
    }

    @Synchronized
    fun list(context: Context, accountId: String): List<SavedDocument> =
        accountDir(context, accountId).listFiles()
            ?.filter { it.isDirectory && it.name.matches(Regex("[a-f0-9]{64}")) }
            ?.mapNotNull { readEntry(it) }?.sortedByDescending { it.savedAt }.orEmpty()

    @Synchronized
    fun find(context: Context, accountId: String, sourceKey: String): File? =
        readEntry(entryDir(context, accountId, hash(sourceKey)))?.file

    @Synchronized
    fun delete(context: Context, accountId: String, id: String): Boolean {
        val dir = entryDir(context, accountId, id)
        val document = readEntry(dir) ?: return false
        if (!document.file.delete()) return false
        AtomicFile(File(dir, "metadata.json")).delete()
        File(dir, "content").delete()
        dir.delete()
        return true
    }

    private fun readEntry(dir: File): SavedDocument? = runCatching {
        val json = JSONObject(AtomicFile(File(dir, "metadata.json")).readFully().toString(Charsets.UTF_8))
        val name = json.getString("fileName")
        if (safeName(name) != name) return null
        val file = File(File(dir, "content"), name)
        if (!file.isFile) return null
        SavedDocument(dir.name, json.optString("title", name), file, file.length(), json.optLong("savedAt"))
    }.getOrNull()
}

fun openSavedDocument(context: Context, file: File) {
    check(file.isFile) { "Файл не найден." }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Открыть файл"))
}

private fun formatDocumentBytes(bytes: Long): String =
    if (bytes >= 1024L * 1024) String.format(Locale.getDefault(), "%.1f МБ", bytes / (1024.0 * 1024))
    else if (bytes >= 1024) String.format(Locale.getDefault(), "%.1f КБ", bytes / 1024.0)
    else "$bytes Б"

@Composable
private fun DocumentGlyph(folder: Boolean = false) {
    val tint = if (folder) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    Surface(color = tint.copy(alpha = 0.14f), shape = RoundedCornerShape(12.dp), modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(if (folder) Icons.Default.Folder else Icons.Default.Description, contentDescription = null,
                tint = tint, modifier = Modifier.size(24.dp))
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedDocumentsScreen(accountId: String, bgMode: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var documents by remember(accountId) { mutableStateOf<List<SavedDocument>?>(null) }
    var errorText by remember(accountId) { mutableStateOf<String?>(null) }
    var reload by remember(accountId) { mutableIntStateOf(0) }
    var pendingDelete by remember(accountId) { mutableStateOf<SavedDocument?>(null) }
    LaunchedEffect(accountId, reload) {
        try {
            documents = withContext(Dispatchers.IO) { SavedDocumentStore.list(context, accountId) }
            errorText = null
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { errorText = "Не удалось прочитать сохранённые документы." }
    }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = "Сохранённые документы",
                contentInset = SecondaryWideInset,
                onBack = onBack,
                actions = { IconButton(onClick = { reload++ }) { Icon(Icons.Default.Refresh, contentDescription = "Обновить") } },
            )
        }
    ) { padding ->
        val list = documents
        EdgeFadedLazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = secondaryListPadding(),
            verticalArrangement = Arrangement.spacedBy(SecondaryMajorGap)
        ) {
            item {
                SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryStatusChip("Доступно без интернета", color = MaterialTheme.colorScheme.primary, icon = Icons.Default.Download)
                        if (list != null) {
                            Text("${list.size} • ${formatDocumentBytes(list.sumOf { it.sizeBytes })}",
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text("Документы, открытые из курсов Educon или сохранённые из личных файлов.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            errorText?.let { error ->
                item {
                    SecondaryGlassCard(modifier = Modifier.fillMaxWidth(), accent = MaterialTheme.colorScheme.error) {
                        Text(error, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            when {
                list == null && errorText == null -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.lightForegroundPlate(10.dp))
                    }
                }
                list != null && list.isEmpty() -> item {
                    SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Description, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                            Text("Пока нет сохранённых документов.", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                list != null -> {
                    item { SecondarySectionHeading("Локальные копии") }
                    items(list, key = { it.id }) { document ->
                        SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                                    DocumentGlyph()
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(document.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface)
                                        Text(document.file.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        SecondaryStatusChip(formatDocumentBytes(document.sizeBytes), color = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    TextButton(onClick = {
                                        try { openSavedDocument(context, document.file) }
                                        catch (_: Exception) { errorText = "Не удалось открыть документ." }
                                    }) {
                                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Открыть")
                                    }
                                    TextButton(onClick = { pendingDelete = document },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Удалить")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    pendingDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить локальную копию?") },
            text = { Text("${doc.title} останется на Educon, если не удалён там.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        try {
                            val deleted = withContext(Dispatchers.IO) { SavedDocumentStore.delete(context, accountId, doc.id) }
                            if (deleted) reload++ else errorText = "Не удалось удалить локальную копию."
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { errorText = "Не удалось удалить локальную копию." }
                    }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Отмена") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateFilesScreen(
    client: TyuiuClient,
    login: String,
    password: String,
    accountId: String,
    bgMode: Int,
    onBack: () -> Unit,
    onManage: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var path by remember(accountId) { mutableStateOf("/") }
    var reload by remember(accountId) { mutableIntStateOf(0) }
    var data by remember(accountId) { mutableStateOf<PrivateFilesData?>(null) }
    var loading by remember(accountId) { mutableStateOf(true) }
    var downloading by remember(accountId) { mutableStateOf(false) }
    var errorText by remember(accountId) { mutableStateOf<String?>(null) }
    var savedMessage by remember(accountId) { mutableStateOf<String?>(null) }
    LaunchedEffect(accountId, path, reload) {
        data = null
        loading = true
        errorText = null
        try {
            data = withContext(Dispatchers.IO) { client.fetchPrivateFiles(login, password, path) }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { errorText = "Не удалось загрузить личные файлы Educon. Попробуйте обновить или открыть сайт." }
        finally { loading = false }
    }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = "Личные файлы",
                contentInset = SecondaryWideInset,
                onBack = onBack,
                actions = { IconButton(onClick = { reload++ }, enabled = !loading && !downloading) { Icon(Icons.Default.Refresh, contentDescription = "Обновить") } },
            )
        }
    ) { padding ->
        val listing = data
        EdgeFadedLazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = secondaryListPadding(),
            verticalArrangement = Arrangement.spacedBy(SecondaryMajorGap)
        ) {
            item {
                SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Text("Личное хранилище Educon", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (listing != null) {
                            val quota = listing.quotaBytes
                            val quotaText = if (quota < 0L) "без лимита" else formatDocumentBytes(quota)
                            Text("${formatDocumentBytes(listing.usedBytes)} / $quotaText",
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            if (quota > 0L) {
                                LinearProgressIndicator(
                                    progress = { (listing.usedBytes.toDouble() / quota).coerceIn(0.0, 1.0).toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(7.dp),
                                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                )
                            }
                            if (!listing.quotaFromServer) Text("100 МБ — ожидаемый лимит; фактический лимит не предоставлен Educon.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (listing.quotaEstimate) Text("Общий размер файлов, включая возможные ссылки.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = onManage, enabled = !downloading && !loading, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Управлять файлами на сайте")
                        }
                    }
                }
            }
            item {
                SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(24.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Папка", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(path, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                        if (path != "/") TextButton(onClick = {
                            val parent = path.trimEnd('/').substringBeforeLast('/', "")
                            path = if (parent.isBlank()) "/" else "$parent/"
                        }, enabled = !loading && !downloading) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(19.dp))
                            Text("Вверх")
                        }
                    }
                }
            }
            if (loading || downloading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            errorText?.let { error ->
                item {
                    SecondaryGlassCard(modifier = Modifier.fillMaxWidth(), accent = MaterialTheme.colorScheme.error) {
                        Text(error, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            savedMessage?.let { message ->
                item {
                    SecondaryGlassCard(modifier = Modifier.fillMaxWidth(), accent = MaterialTheme.colorScheme.primary) {
                        Text(message, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (listing != null) {
                item { SecondarySectionHeading("Содержимое папки", subtitle = "Элементов: ${listing.items.size}") }
                if (listing.items.isEmpty()) item {
                    SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("В папке нет файлов.", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                items(listing.items, key = { "${it.path}:${it.name}" }) { item ->
                    SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                                DocumentGlyph(folder = item.isFolder)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    SecondaryStatusChip(
                                        if (item.isFolder) "Папка" else formatDocumentBytes(item.sizeBytes),
                                        color = if (item.isFolder) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
                            if (item.isFolder) {
                                TextButton(onClick = { path = item.path; savedMessage = null }, enabled = !loading && !downloading) {
                                    Text("Открыть папку")
                                }
                            } else {
                                TextButton(enabled = item.downloadUrl != null && !loading && !downloading, onClick = {
                                    val url = item.downloadUrl ?: return@TextButton
                                    downloading = true
                                    errorText = null
                                    savedMessage = null
                                    scope.launch {
                                        try {
                                            val file = withContext(Dispatchers.IO) {
                                                val (_, bytes) = client.downloadResourceFile(login, password, url)
                                                SavedDocumentStore.save(context, accountId, "private:${item.path}${item.name}", item.name, item.name, bytes)
                                            }
                                            savedMessage = "Сохранено в «Сохранённых документах»."
                                            openSavedDocument(context, file)
                                        } catch (e: CancellationException) { throw e }
                                        catch (_: Exception) { errorText = "Не удалось скачать или открыть файл." }
                                        finally { downloading = false }
                                    }
                                }) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Сохранить и открыть")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
