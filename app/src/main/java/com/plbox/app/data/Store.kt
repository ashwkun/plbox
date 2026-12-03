package com.plbox.app.data

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** A tiny key → text store that survives process death (SeasonIndex, player names). */
interface DiskStore {
    fun read(key: String): String?
    fun write(key: String, value: String)
}

/** [DiskStore] as one file per key under [dir]. Writes are atomic (temp file + rename). */
class FileStore(private val dir: File) : DiskStore {
    override fun read(key: String): String? = runCatching { file(key).takeIf { it.exists() }?.readText() }.getOrNull()

    override fun write(key: String, value: String) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "${safe(key)}.tmp")
            tmp.writeText(value)
            tmp.renameTo(file(key))
        }
    }

    private fun file(key: String) = File(dir, "${safe(key)}.json")
    private fun safe(key: String) = key.replace(Regex("[^A-Za-z0-9._-]"), "_")
}

/** In-memory [DiskStore] for tests. */
class MemoryStore : DiskStore {
    val map = ConcurrentHashMap<String, String>()
    override fun read(key: String): String? = map[key]
    override fun write(key: String, value: String) {
        map[key] = value
    }
}
