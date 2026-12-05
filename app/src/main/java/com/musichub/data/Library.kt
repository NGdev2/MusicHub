package com.musichub.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.musichub.core.Track
import com.musichub.core.isTrackId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

@Entity(tableName = "saved_tracks")
data class SavedTrack(
    @PrimaryKey val id: String,
    val title: String,
    val channel: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val savedAt: Long
) {
    fun track() = Track(id, title, channel, durationMs)
}

@Dao
interface SavedDao {
    @Query("SELECT * FROM saved_tracks ORDER BY savedAt DESC, id")
    fun observe(): Flow<List<SavedTrack>>

    @Query("SELECT * FROM saved_tracks WHERE id = :id LIMIT 1")
    fun find(id: String): SavedTrack?

    @Query("SELECT * FROM saved_tracks")
    fun all(): List<SavedTrack>

    @Upsert suspend fun put(track: SavedTrack)
    @Query("DELETE FROM saved_tracks WHERE id = :id") suspend fun remove(id: String)
}

@Database(entities = [SavedTrack::class], version = 1, exportSchema = true)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun saved(): SavedDao
}

class Library(private val directory: File, private val dao: SavedDao) {
    constructor(context: Context, dao: SavedDao) : this(File(context.filesDir, "audio"), dao)
    private val mutations = Mutex()
    val tracks = dao.observe()

    fun file(id: String): File {
        require(isTrackId(id))
        return File(directory, id + ".audio")
    }

    fun coverFile(id: String): File {
        require(isTrackId(id))
        return File(directory, id + ".jpg")
    }

    suspend fun saveCover(id: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        require(bytes.isNotEmpty() && bytes.size <= 512 * 1024)
        mutations.withLock {
            if (localFile(id) == null) return@withLock
            val target = coverFile(id)
            if (target.isFile && target.length() > 0) return@withLock
            val temporary = temporaryFile(id)
            try {
                temporary.writeBytes(bytes)
                if (!temporary.renameTo(target)) throw IOException("Cannot save cover")
            } finally {
                temporary.delete()
            }
        }
    }

    // Only call from a background thread (Media3 loader or worker).
    fun localFile(id: String): File? =
        dao.find(id)?.let { file(id).takeIf { file -> file.isFile && file.length() == it.sizeBytes } }

    fun temporaryFile(id: String): File {
        require(isTrackId(id))
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory)
            throw IOException("Cannot create audio directory")
        return File.createTempFile(id, ".part", directory)
    }

    suspend fun publish(track: Track, temporary: File) = withContext(Dispatchers.IO + NonCancellable) {
        mutations.withLock {
            val target = file(track.id)
            if (localFile(track.id) != null) return@withLock
            if (temporary.length() <= 0 || !temporary.renameTo(target)) throw IOException("Cannot save audio")
            try {
                dao.put(SavedTrack(track.id, track.title, track.channel, track.durationMs,
                    target.length(), System.currentTimeMillis()))
            } catch (error: Exception) {
                target.delete()
                throw error
            }
        }
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO + NonCancellable) {
        mutations.withLock {
            val target = file(id)
            if (target.exists() && !target.delete()) throw IOException("Cannot delete audio")
            dao.remove(id)
            coverFile(id).delete()
        }
    }

    suspend fun reconcile() = withContext(Dispatchers.IO) {
        mutations.withLock {
            val valid = mutableSetOf<String>()
            for (entry in dao.all()) {
                if (localFile(entry.id) != null) valid += entry.id
                else dao.remove(entry.id)
            }
            val staleBefore = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            directory.listFiles()?.forEach { file ->
                if (((file.name.endsWith(".audio") || file.name.endsWith(".jpg")) &&
                        file.name.substringBeforeLast('.') !in valid) ||
                    (file.name.endsWith(".part") && file.lastModified() < staleBefore)) file.delete()
            }
        }
    }
}
