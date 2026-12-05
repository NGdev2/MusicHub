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
import kotlinx.coroutines.flow.Flow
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

    @Upsert suspend fun put(track: SavedTrack)
    @Query("DELETE FROM saved_tracks WHERE id = :id") suspend fun remove(id: String)
}

@Database(entities = [SavedTrack::class], version = 1, exportSchema = true)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun saved(): SavedDao
}

class Library(context: Context, private val dao: SavedDao) {
    private val directory = File(context.filesDir, "audio")
    val tracks = dao.observe()

    fun file(id: String): File {
        require(isTrackId(id))
        return File(directory, id + ".audio")
    }

    // Only call from a background thread (Media3 loader or worker).
    fun localFile(id: String): File? =
        dao.find(id)?.let { file(id).takeIf { file -> file.isFile && file.length() == it.sizeBytes } }

    fun temporaryFile(id: String): File {
        require(isTrackId(id))
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create audio directory")
        return File(directory, id + ".part")
    }

    suspend fun publish(track: Track, temporary: File) = withContext(Dispatchers.IO) {
        val target = file(track.id)
        if (temporary.length() <= 0 || !temporary.renameTo(target)) throw IOException("Cannot save audio")
        try {
            dao.put(SavedTrack(track.id, track.title, track.channel, track.durationMs,
                target.length(), System.currentTimeMillis()))
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        val target = file(id)
        if (target.exists() && !target.delete()) throw IOException("Cannot delete audio")
        dao.remove(id)
    }
}
