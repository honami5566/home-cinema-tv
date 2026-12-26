package com.honami.tv.server

import android.content.Context
import com.honami.tv.data.model.MediaItem
import com.honami.tv.data.model.SourceType
import com.honami.tv.data.repository.MediaRepository
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject

sealed interface CompanionCommand {
    data class OpenMediaDetail(val item: MediaItem) : CompanionCommand
    data class SearchKeyword(val keyword: String) : CompanionCommand
    data object SourcesUpdated : CompanionCommand
}

@Serializable
private data class SourceDto(
    val id: String,
    val name: String,
    val url: String,
    val type: String,
    val enabled: Boolean
)

class LanCompanionServer(
    private val context: Context,
    private val repository: MediaRepository,
    port: Int = DEFAULT_PORT
) : NanoHTTPD(port) {

    companion object {
        const val DEFAULT_PORT = 9978
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _commands = MutableSharedFlow<CompanionCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<CompanionCommand> = _commands.asSharedFlow()

    val serverUrl: String
        get() = "http://${NetworkUtils.getLocalIpv4Address()}:$listeningPort"

    fun startSafely(): Boolean {
        return runCatching {
            if (!wasStarted()) {
                start(SOCKET_READ_TIMEOUT, false)
            }
            true
        }.getOrDefault(false)
    }

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri ?: "/"
        val method = session.method

        return try {
            when {
                method == Method.GET && (uri == "/" || uri == "/index.html") -> serveIndexHtml()
                method == Method.GET && uri == "/api/status" -> handleStatus()
                method == Method.GET && uri == "/api/sources" -> handleListSources()
                method == Method.POST && uri == "/api/sources" -> handleAddSource(session)
                method == Method.POST && uri == "/api/sources/batch" -> handleBatchImportSources(session)
                method == Method.POST && uri == "/api/sources/toggle" -> handleToggleSource(session)
                method == Method.POST && uri == "/api/sources/delete" -> handleDeleteSource(session)
                method == Method.POST && uri == "/api/sources/test" -> handleTestSource(session)
                method == Method.GET && uri == "/api/search" -> handleSearch(session)
                method == Method.POST && uri == "/api/push" -> handlePushToTv(session)
                method == Method.GET && uri == "/api/backup" -> handleExportBackup()
                method == Method.POST && uri == "/api/restore" -> handleImportBackup(session)
                else -> jsonError(Response.Status.NOT_FOUND, "接口不存在: $uri")
            }
        } catch (e: Exception) {
            jsonError(Response.Status.INTERNAL_ERROR, e.message ?: "服务器内部错误")
        }
    }

    private fun serveIndexHtml(): Response {
        val html = context.assets.open("companion/index.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
    }

    private fun handleStatus(): Response = runBlocking(Dispatchers.IO) {
        val count = repository.getAllSources().count { it.enabled }
        val payload = JSONObject()
            .put("ok", true)
            .put("appName", "家庭影院")
            .put("enabledSources", count)
        jsonOk(payload.toString())
    }

    private fun handleListSources(): Response = runBlocking(Dispatchers.IO) {
        val list = repository.getAllSources().map {
            SourceDto(it.id, it.name, it.url, it.type, it.enabled)
        }
        jsonOk(json.encodeToString(list))
    }

    private fun handleAddSource(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = readBodyJson(session)
        val name = body.optString("name").trim()
        val url = body.optString("url").trim()
        val typeCode = body.optString("type", SourceType.VOD_JSON.code)

        if (url.isBlank() || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            return@runBlocking jsonError(Response.Status.BAD_REQUEST, "请输入以 http:// 或 https:// 开头的有效地址")
        }

        val created = repository.addOrUpdateSource(
            name = name.ifBlank { "外部数据源" },
            url = url,
            type = SourceType.fromCode(typeCode)
        )
        _commands.tryEmit(CompanionCommand.SourcesUpdated)
        jsonOk(
            JSONObject()
                .put("ok", true)
                .put("id", created.id)
                .put("message", "数据源「${created.name}」已添加到电视")
                .toString()
        )
    }

    private fun handleBatchImportSources(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val raw = readRawPostBody(session).trim()
        val arr = runCatching {
            if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw).optJSONArray("sources")
        }.getOrNull() ?: return@runBlocking jsonError(
            Response.Status.BAD_REQUEST,
            "JSON 格式有误，应为 [{\"name\":\"...\",\"url\":\"...\",\"type\":\"vod_json\"}]"
        )

        var imported = 0
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url").ifBlank { obj.optString("api") }.trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) continue
            val name = obj.optString("name").ifBlank { "导入源 ${i + 1}" }
            val typeCode = obj.optString("type").ifBlank {
                if (url.lowercase().endsWith(".m3u") || url.lowercase().endsWith(".m3u8")) {
                    SourceType.M3U.code
                } else {
                    SourceType.VOD_JSON.code
                }
            }
            repository.addOrUpdateSource(name, url, SourceType.fromCode(typeCode))
            imported++
        }
        if (imported > 0) {
            _commands.tryEmit(CompanionCommand.SourcesUpdated)
        }
        jsonOk(
            JSONObject()
                .put("ok", true)
                .put("count", imported)
                .put("message", "成功导入 $imported 个数据源")
                .toString()
        )
    }

    private fun handleToggleSource(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = readBodyJson(session)
        val id = body.optString("id")
        val enabled = body.optBoolean("enabled", true)
        if (id.isBlank()) return@runBlocking jsonError(Response.Status.BAD_REQUEST, "缺少 id")
        repository.toggleSource(id, enabled)
        _commands.tryEmit(CompanionCommand.SourcesUpdated)
        jsonOk("""{"ok":true}""")
    }

    private fun handleDeleteSource(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = readBodyJson(session)
        val id = body.optString("id")
        if (id.isBlank()) return@runBlocking jsonError(Response.Status.BAD_REQUEST, "缺少 id")
        repository.deleteSource(id)
        _commands.tryEmit(CompanionCommand.SourcesUpdated)
        jsonOk("""{"ok":true}""")
    }

    private fun handleTestSource(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = readBodyJson(session)
        val url = body.optString("url").trim()
        val type = SourceType.fromCode(body.optString("type", SourceType.VOD_JSON.code))
        if (url.isBlank()) return@runBlocking jsonError(Response.Status.BAD_REQUEST, "请先填写地址")
        val (ok, msg) = repository.testSource(url, type)
        jsonOk(JSONObject().put("ok", ok).put("message", msg).toString())
    }

    private fun handleSearch(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val keyword = session.parameters["q"]?.firstOrNull()?.trim().orEmpty()
        if (keyword.isEmpty()) return@runBlocking jsonOk("[]")
        val results = repository.searchAllSources(keyword).take(40)
        jsonOk(json.encodeToString(results))
    }

    private fun handlePushToTv(session: IHTTPSession): Response {
        val raw = readRawPostBody(session)
        val body = runCatching { JSONObject(raw) }.getOrNull()
            ?: return jsonError(Response.Status.BAD_REQUEST, "无效请求体")

        val itemObj = body.optJSONObject("item")
        val keyword = body.optString("keyword").trim()

        return when {
            itemObj != null -> {
                val item = runCatching { json.decodeFromString<MediaItem>(itemObj.toString()) }.getOrNull()
                    ?: return jsonError(Response.Status.BAD_REQUEST, "影片参数解析失败")
                _commands.tryEmit(CompanionCommand.OpenMediaDetail(item))
                jsonOk(JSONObject().put("ok", true).put("message", "已推送《${item.title}》到电视").toString())
            }
            keyword.isNotEmpty() -> {
                _commands.tryEmit(CompanionCommand.SearchKeyword(keyword))
                jsonOk(JSONObject().put("ok", true).put("message", "已将搜索词「$keyword」推送到电视").toString())
            }
            else -> jsonError(Response.Status.BAD_REQUEST, "请提供影片信息或搜索关键词")
        }
    }

    private fun handleExportBackup(): Response = runBlocking(Dispatchers.IO) {
        val backupJson = repository.exportBackupJson()
        val response = newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", backupJson)
        response.addHeader("Content-Disposition", "attachment; filename=\"home-cinema-backup.json\"")
        response
    }

    private fun handleImportBackup(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val raw = readRawPostBody(session)
        val result = repository.importBackupJson(raw)
        result.fold(
            onSuccess = { msg ->
                _commands.tryEmit(CompanionCommand.SourcesUpdated)
                jsonOk(JSONObject().put("ok", true).put("message", msg).toString())
            },
            onFailure = { err ->
                jsonError(Response.Status.BAD_REQUEST, "恢复失败: ${err.message}")
            }
        )
    }

    private fun readRawPostBody(session: IHTTPSession): String {
        val map = HashMap<String, String>()
        session.parseBody(map)
        return map["postData"].orEmpty()
    }

    private fun readBodyJson(session: IHTTPSession): JSONObject {
        val raw = readRawPostBody(session)
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    private fun jsonOk(body: String): Response =
        newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", body)

    private fun jsonError(status: Response.Status, message: String): Response {
        val payload = JSONObject().put("ok", false).put("message", message).toString()
        return newFixedLengthResponse(status, "application/json; charset=utf-8", payload)
    }
}
