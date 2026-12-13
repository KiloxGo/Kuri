package com.kiloxgo.kuri

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

internal data class Release(val version: String, val link: String)

/** 和 GitHub 上最新的 Release 比较。只在点「检查更新」时联网，下载和安装交给浏览器和系统。 */
internal object Updates {
    private const val Latest = "https://api.github.com/repos/KiloxGo/Kuri/releases/latest"

    suspend fun latest(): Release = parse(Http.outside(Latest))

    fun parse(json: String): Release = try {
        JSONObject(json).let { data ->
            val link = data.getString("html_url")
            if (!link.startsWith("$SourceUrl/releases/")) throw IOException("没有读到版本信息")
            Release(data.getString("tag_name").removePrefix("v"), link)
        }
    } catch (_: JSONException) {
        throw IOException("没有读到版本信息")
    }

    /** 逐段按数字比较，0.1.10 比 0.1.9 新。 */
    fun newer(release: String, current: String): Boolean {
        fun parts(text: String) = text.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val (left, right) = parts(release) to parts(current)
        repeat(maxOf(left.size, right.size)) { index ->
            val order = left.getOrElse(index) { 0 }.compareTo(right.getOrElse(index) { 0 })
            if (order != 0) return order > 0
        }
        return false
    }
}
