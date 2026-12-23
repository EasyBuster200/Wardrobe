package io.github.easybuster200.wardrobe.update

import org.json.JSONObject

/** A published version of the app. [url] downloads its APK and [page] describes it. [sha256] is null if GitHub gave none. */
data class Release(val version: String, val url: String, val size: Long, val sha256: String?, val page: String) {
    fun isNewerThan(installed: String): Boolean {
        val a = numbers(version) ?: return false
        val b = numbers(installed) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val difference = (a.getOrNull(i) ?: 0).compareTo(b.getOrNull(i) ?: 0)
            if (difference != 0) return difference > 0
        }
        return false
    }

    companion object {
        /** Reads GitHub's description of a release, or null if it holds no app. */
        fun parse(json: String): Release? {
            val release = JSONObject(json)
            val version = release.getString("tag_name").removePrefix("v")
            if (numbers(version) == null) return null
            val assets = release.getJSONArray("assets")
            val apk = (0 until assets.length()).map(assets::getJSONObject).firstOrNull { it.getString("name").endsWith(".apk") }
                ?: return null
            return Release(
                version, apk.getString("browser_download_url"), apk.getLong("size"),
                apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
                release.getString("html_url"),
            )
        }

        private fun numbers(version: String): List<Int>? = version.split(".").map { it.toIntOrNull() ?: return null }
    }
}
