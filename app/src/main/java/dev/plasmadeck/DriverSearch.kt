package dev.plasmadeck

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class Candidate(val name: String, val size: Long, val url: String, val score: Int)

object DriverSearch {

    private val sources = listOf("The412Banner/Banners-Turnip")

    fun find(model: Int?): List<Candidate> {
        val found = mutableListOf<Candidate>()
        for (repo in sources) {
            val releases = JSONArray(get("https://api.github.com/repos/$repo/releases?per_page=12"))
            for (i in 0 until releases.length()) {
                val assets = releases.getJSONObject(i).getJSONArray("assets")
                for (j in 0 until assets.length()) {
                    val a = assets.getJSONObject(j)
                    val name = a.getString("name")
                    val lower = name.lowercase()
                    if (!lower.endsWith(".zip") || "wayland" in lower || "test" in lower) continue
                    found += Candidate(name, a.getLong("size"), a.getString("browser_download_url"), score(lower, model, i))
                }
            }
        }
        return found.sortedByDescending { it.score }.take(12)
    }

    private fun score(name: String, model: Int?, age: Int): Int {
        val a8 = model != null && model in 800..899
        var s = 100 - age
        if ("aio" in name) s += 60
        if ("a8xx" in name) s += if (a8) 80 else -80
        return s
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "PlasmaDeck")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        return conn.inputStream.bufferedReader().use { it.readText() }
    }
}
