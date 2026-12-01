package com.idm.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query(
        """
        SELECT * FROM downloads
        ORDER BY
          CASE status
            WHEN 'RUNNING' THEN 0
            WHEN 'QUEUED' THEN 1
            WHEN 'PAUSED' THEN 2
            WHEN 'FAILED' THEN 3
            WHEN 'COMPLETED' THEN 4
            ELSE 5
          END,
          priority DESC, created_at DESC
        """
    )
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getById(id: Long): DownloadEntity?

    @Query(
        "SELECT * FROM downloads WHERE status = 'QUEUED' " +
            "ORDER BY priority DESC, created_at ASC"
    )
    suspend fun queuedDownloads(): List<DownloadEntity>

    @Query("SELECT * FROM segments WHERE download_id = :downloadId ORDER BY segment_index ASC")
    suspend fun getSegments(downloadId: Long): List<SegmentEntity>

    @Query("SELECT COALESCE(SUM(downloaded), 0) FROM segments WHERE download_id = :downloadId")
    suspend fun sumSegments(downloadId: Long): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<SegmentEntity>)

    @Update
    suspend fun update(download: DownloadEntity)

    @Update
    suspend fun updateSegments(segments: List<SegmentEntity>)

    @Delete
    suspend fun delete(download: DownloadEntity)

    @Query("DELETE FROM segments WHERE download_id = :downloadId")
    suspend fun deleteSegments(downloadId: Long)

    @Query("UPDATE downloads SET downloaded_bytes = :bytes, speed_bps = :speed WHERE id = :id")
    suspend fun updateProgress(id: Long, bytes: Long, speed: Long)

    @Query("UPDATE segments SET downloaded = :bytes WHERE id = :id")
    suspend fun updateSegmentProgress(id: Long, bytes: Long)

    @Query("UPDATE downloads SET status = :status, error = :error WHERE id = :id")
    suspend fun updateStatus(id: Long, status: DownloadStatus, error: String?)

    @Query(
        "UPDATE downloads SET status = :status, total_bytes = :total, " +
            "downloaded_bytes = :bytes, mime_type = :mime, supports_ranges = :ranges, " +
            "file_name = :fileName, file_path = :filePath, public_uri = :publicUri, " +
            "completed_at = :completedAt, speed_bps = :speed, error = :error WHERE id = :id"
    )
    suspend fun updateMetadata(
        id: Long,
        status: DownloadStatus,
        total: Long,
        bytes: Long,
        mime: String?,
        ranges: Boolean,
        fileName: String,
        filePath: String,
        publicUri: String?,
        completedAt: Long?,
        speed: Long,
        error: String?
    )

    @Query("UPDATE downloads SET public_uri = :uri WHERE id = :id")
    suspend fun updatePublicUri(id: Long, uri: String?)

    @Query("UPDATE downloads SET status = 'PAUSED' WHERE status = 'RUNNING'")
    suspend fun pauseInterruptedDownloads()

    @Query("SELECT COUNT(*) FROM downloads WHERE status IN ('QUEUED','RUNNING')")
    suspend fun countPending(): Int

    /** Dipakai agar dua unduhan tidak memakai path/nama file yang sama. */
    @Query(
        "SELECT COUNT(*) FROM downloads WHERE id != :excludeId " +
            "AND (file_path = :path OR file_name = :name)"
    )
    suspend fun countNameConflicts(path: String, name: String, excludeId: Long): Int

    @Query("DELETE FROM downloads")
    suspend fun clearAll()
}
