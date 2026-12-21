package com.example.gamescontainer

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

data class GameInfo(
    val id: String,
    val name: String,
    val version: String,
    val engine: String,
    val entry: String,
    val orientation: String,
    val minPlayers: Int,
    val maxPlayers: Int,
    val modes: List<String>,
    val dir: File
)

class GameRepository(private val context: Context) {

    private val root: File
        get() = File(context.filesDir, "games").also { it.mkdirs() }

    fun list(): List<GameInfo> =
        (root.listFiles() ?: emptyArray())
            .filter { it.isDirectory }
            .mapNotNull { readManifest(it) }
            .sortedBy { it.name }

    fun find(id: String): GameInfo? = readManifest(File(root, id))

    fun delete(id: String) {
        File(root, id).deleteRecursively()
    }

    /** يفك ضغط حزمة اللعبة ويثبتها في مساحة التطبيق. */
    fun install(uri: Uri): Result<GameInfo> = runCatching {
        val tmp = File(context.cacheDir, "install_tmp")
        tmp.deleteRecursively()
        tmp.mkdirs()

        context.contentResolver.openInputStream(uri)!!.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val out = File(tmp, entry.name)
                    // حماية من zip-slip
                    if (!out.canonicalPath.startsWith(tmp.canonicalPath + File.separator)) {
                        throw SecurityException("مسار غير آمن داخل الحزمة")
                    }
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zip.copyTo(it) }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        // manifest.json في الجذر أو داخل مجلد وحيد
        var base = tmp
        if (!File(base, "manifest.json").exists()) {
            val subs = tmp.listFiles()?.filter { it.isDirectory && it.name != "__MACOSX" } ?: emptyList()
            if (subs.size == 1 && File(subs[0], "manifest.json").exists()) {
                base = subs[0]
            } else {
                throw IllegalArgumentException("لا يوجد manifest.json في الحزمة")
            }
        }

        val info = readManifest(base) ?: throw IllegalArgumentException("ملف manifest.json غير صالح")
        val target = File(root, info.id)
        target.deleteRecursively()
        if (!base.renameTo(target)) {
            base.copyRecursively(target, true)
        }
        tmp.deleteRecursively()
        readManifest(target) ?: throw IllegalStateException("فشل تثبيت اللعبة")
    }

    private fun readManifest(dir: File): GameInfo? {
        return try {
            val f = File(dir, "manifest.json")
            if (!f.exists()) return null
            val j = JSONObject(f.readText())

            val id = j.getString("id")
            if (!Regex("[A-Za-z0-9_-]+").matches(id)) return null

            val nameAny = j.opt("name")
            val name = when (nameAny) {
                is JSONObject -> nameAny.optString("ar", nameAny.optString("en", id))
                is String -> nameAny
                else -> id
            }

            val p = j.optJSONObject("players")
            val modesJson = j.optJSONArray("modes")
            val modes = ArrayList<String>()
            if (modesJson != null) {
                for (i in 0 until modesJson.length()) modes.add(modesJson.getString(i))
            }

            GameInfo(
                id = id,
                name = name,
                version = j.optString("version", "1.0.0"),
                engine = j.optString("engine", "html5"),
                entry = j.optString("entry", "index.html"),
                orientation = j.optString("orientation", "any"),
                minPlayers = p?.optInt("min", 2) ?: 2,
                maxPlayers = p?.optInt("max", 2) ?: 2,
                modes = modes,
                dir = dir
            )
        } catch (e: Exception) {
            null
        }
    }
}
