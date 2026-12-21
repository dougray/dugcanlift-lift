package com.dugcanlift.macrocalc.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

/**
 * Stores the food log as a single JSON array in the app's private files
 * directory. Nothing leaves the device.
 *
 * Deliberately simple: no database, no annotation processing. Callers only
 * ever touch this class, so swapping in Room later is a contained change.
 */
class FoodRepository private constructor(context: Context) {

    /**
     * Serialises each read-modify-write below. `read()` and `write()` are each
     * synchronized, but two saves in flight could read the same file and the
     * slower one write last, losing the other's change.
     */
    private val writeLock = Mutex()

    private val file = File(context.applicationContext.filesDir, FILE_NAME)

    private val _entries = MutableStateFlow<List<FoodEntry>>(emptyList())
    val entries: StateFlow<List<FoodEntry>> = _entries.asStateFlow()

    /** Call once on startup. Safe to call again. */
    suspend fun load() = withContext(Dispatchers.IO) {
        _entries.value = read()
    }

    suspend fun add(entry: FoodEntry) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val updated = read() + entry
            write(updated)
            _entries.value = updated
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val updated = read().filterNot { it.id == id }
            write(updated)
            _entries.value = updated
        }
    }

    suspend fun update(entry: FoodEntry) = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val updated = read().map { if (it.id == entry.id) entry else it }
            write(updated)
            _entries.value = updated
        }
    }

    /** Wipes the log. Used by a "clear my data" action. */
    suspend fun clear() = withContext(Dispatchers.IO) {
        writeLock.withLock {
            write(emptyList())
            _entries.value = emptyList()
        }
    }

    /**
     * Adds only entries this device has never seen, matched on id, and returns
     * how many landed. Never overwrites an entry already here: a restore is
     * meant to fill gaps, not to rewind the device to the day the file was
     * written.
     */
    fun restoreMissing(incoming: List<FoodEntry>): Int {
        val existing = read()
        // Case-insensitive: see backupIdKey. distinctBy so a file listing the
        // same record twice adds it once.
        val known = existing.map { backupIdKey(it.id) }.toSet()
        val fresh = incoming.filter { backupIdKey(it.id) !in known }.distinctBy { backupIdKey(it.id) }
        if (fresh.isEmpty()) return 0
        val updated = existing + fresh
        write(updated)
        _entries.value = updated
        return fresh.size
    }


    /** What is on disk, for a restore to compare a file against. */
    fun stored(): List<FoodEntry> = read()

    /** The one thing a restore changes rather than adds: see [BackupStore.foodFromIos]. */
    fun restoreRepaired(repaired: List<FoodEntry>) {
        if (repaired.isEmpty()) return
        val byId = repaired.associateBy { backupIdKey(it.id) }
        val updated = read().map { byId[backupIdKey(it.id)] ?: it }
        write(updated)
        _entries.value = updated
    }

    /* ---------- file access ---------- */

    @Synchronized
    private fun read(): List<FoodEntry> {
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            (0 until array.length()).map { foodEntryFromJson(array.getJSONObject(it)) }
        } catch (e: Exception) {
            // A corrupt or truncated file shouldn't crash the app on launch.
            // Better to start empty than to die at startup.
            emptyList()
        }
    }

    @Synchronized
    private fun write(entries: List<FoodEntry>) {
        val array = JSONArray()
        entries.forEach { array.put(it.toJson()) }
        // Write to a temp file then rename, so an interrupted write can't
        // leave a half-written log behind.
        val temp = File(file.parentFile, "$FILE_NAME.tmp")
        temp.writeText(array.toString())
        temp.renameTo(file)
    }

    companion object {
        private const val FILE_NAME = "food_log.json"

        @Volatile
        private var instance: FoodRepository? = null

        fun get(context: Context): FoodRepository =
            instance ?: synchronized(this) {
                instance ?: FoodRepository(context).also { instance = it }
            }
    }
}

/** Entries for one day, newest first. */
fun List<FoodEntry>.forDate(date: String): List<FoodEntry> =
    filter { it.date == date }.sortedByDescending { it.loggedAt }
