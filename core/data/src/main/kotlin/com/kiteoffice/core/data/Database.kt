package com.kiteoffice.core.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val displayName: String,
    val extension: String,
    val kind: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val lastOpenedAt: Long? = null,
    val pinned: Boolean = false,
    val favorite: Boolean = false,
    val folder: String = "",
)

@Entity(tableName = "activity")
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long?,
    val action: String,
    val detail: String,
    val at: Long = System.currentTimeMillis(),
)

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY COALESCE(lastOpenedAt, modifiedAt) DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE pinned = 1 ORDER BY COALESCE(lastOpenedAt, modifiedAt) DESC")
    fun observePinned(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE favorite = 1 ORDER BY COALESCE(lastOpenedAt, modifiedAt) DESC")
    fun observeFavorites(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE kind = :kind ORDER BY COALESCE(lastOpenedAt, modifiedAt) DESC")
    fun observeByKind(kind: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE folder = :folder ORDER BY COALESCE(lastOpenedAt, modifiedAt) DESC")
    fun observeByFolder(folder: String): Flow<List<DocumentEntity>>

    @Query("SELECT DISTINCT folder FROM documents WHERE folder != '' ORDER BY folder ASC")
    fun observeFolders(): Flow<List<String>>

    @Query("SELECT * FROM documents WHERE displayName LIKE '%' || :query || '%' OR fileName LIKE '%' || :query || '%' OR extension LIKE '%' || :query || '%' ORDER BY COALESCE(lastOpenedAt, modifiedAt) DESC")
    fun search(query: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE fileName = :fileName LIMIT 1")
    suspend fun findByFileName(fileName: String): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(document: DocumentEntity): Long

    @Update
    suspend fun update(document: DocumentEntity)

    @Query("UPDATE documents SET folder = :folder WHERE id IN (:ids)")
    suspend fun updateFolderByIds(ids: List<Long>, folder: String)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM documents WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT * FROM activity ORDER BY at DESC LIMIT 30")
    fun observeActivity(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activity ORDER BY at DESC LIMIT :limit")
    fun observeRecentActivity(limit: Int): Flow<List<ActivityEntity>>

    @Insert
    suspend fun insertActivity(activity: ActivityEntity)

    @Query("DELETE FROM activity")
    suspend fun clearActivity()
}

@Database(entities = [DocumentEntity::class, ActivityEntity::class], version = 2, exportSchema = false)
abstract class KiteDatabase : RoomDatabase() {
    abstract fun documents(): DocumentDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE documents ADD COLUMN folder TEXT NOT NULL DEFAULT ''")
            }
        }

        fun create(context: Context): KiteDatabase = Room.databaseBuilder(context, KiteDatabase::class.java, "kite.db")
            .addMigrations(MIGRATION_1_2)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }
}

class DocumentRepository(private val dao: DocumentDao) {
    val documents: Flow<List<DocumentEntity>> = dao.observeAll().catch { emit(emptyList()) }
    val pinned: Flow<List<DocumentEntity>> = dao.observePinned().catch { emit(emptyList()) }
    val favorites: Flow<List<DocumentEntity>> = dao.observeFavorites().catch { emit(emptyList()) }
    val folders: Flow<List<String>> = dao.observeFolders().catch { emit(emptyList()) }
    val activity: Flow<List<ActivityEntity>> = dao.observeActivity().catch { emit(emptyList()) }

    fun observe(id: Long): Flow<DocumentEntity?> = dao.observeById(id).catch { emit(null) }
    fun observeByKind(kind: String): Flow<List<DocumentEntity>> = dao.observeByKind(kind).catch { emit(emptyList()) }
    fun observeByFolder(folder: String): Flow<List<DocumentEntity>> = dao.observeByFolder(folder).catch { emit(emptyList()) }
    fun search(query: String): Flow<List<DocumentEntity>> = dao.search(query.trim()).catch { emit(emptyList()) }
    fun observeRecentActivity(limit: Int = 60): Flow<List<ActivityEntity>> = dao.observeRecentActivity(limit).catch { emit(emptyList()) }

    suspend fun find(id: Long): DocumentEntity? = dao.findById(id)
    suspend fun findByFileName(fileName: String): DocumentEntity? = dao.findByFileName(fileName)

    suspend fun register(
        fileName: String,
        displayName: String,
        extension: String,
        kind: String,
        sizeBytes: Long,
        modifiedAt: Long,
        opened: Boolean = false,
        folder: String = "",
    ): DocumentEntity {
        val existing = dao.findByFileName(fileName)
        val base = existing ?: DocumentEntity(
            fileName = fileName,
            displayName = displayName,
            extension = extension,
            kind = kind,
            sizeBytes = sizeBytes,
            modifiedAt = modifiedAt,
            folder = folder,
        )
        val updated = base.copy(
            sizeBytes = sizeBytes,
            modifiedAt = modifiedAt,
            lastOpenedAt = if (opened) System.currentTimeMillis() else base.lastOpenedAt,
            folder = if (existing == null) folder else base.folder,
        )
        val id = dao.insert(updated)
        return updated.copy(id = existing?.id ?: id)
    }

    suspend fun markOpened(document: DocumentEntity) {
        dao.update(document.copy(lastOpenedAt = System.currentTimeMillis()))
        log("Opened", document.displayName, document.id)
    }

    suspend fun markSaved(document: DocumentEntity, sizeBytes: Long) {
        dao.update(document.copy(sizeBytes = sizeBytes, modifiedAt = System.currentTimeMillis()))
        log("Saved", document.displayName, document.id)
    }

    suspend fun togglePinned(document: DocumentEntity) = dao.update(document.copy(pinned = !document.pinned))
    suspend fun toggleFavorite(document: DocumentEntity) = dao.update(document.copy(favorite = !document.favorite))

    suspend fun setPinned(document: DocumentEntity, pinned: Boolean) = dao.update(document.copy(pinned = pinned))
    suspend fun setFavorite(document: DocumentEntity, favorite: Boolean) = dao.update(document.copy(favorite = favorite))

    suspend fun rename(document: DocumentEntity, newDisplayName: String): DocumentEntity {
        val updated = document.copy(displayName = newDisplayName)
        dao.update(updated)
        log("Renamed", newDisplayName, document.id)
        return updated
    }

    suspend fun renameFile(document: DocumentEntity, newFileName: String, newDisplayName: String): DocumentEntity {
        val updated = document.copy(fileName = newFileName, displayName = newDisplayName, modifiedAt = System.currentTimeMillis())
        dao.update(updated)
        log("Renamed", newDisplayName, document.id)
        return updated
    }

    suspend fun moveToFolder(document: DocumentEntity, folder: String): DocumentEntity {
        val clean = folder.trim()
        val updated = document.copy(folder = clean)
        dao.update(updated)
        log("Moved", if (clean.isBlank()) "${document.displayName} → Workspace" else "${document.displayName} → $clean", document.id)
        return updated
    }

    suspend fun moveMany(documents: List<DocumentEntity>, folder: String) {
        if (documents.isEmpty()) return
        val clean = folder.trim()
        dao.updateFolderByIds(documents.map { it.id }, clean)
        val label = if (clean.isBlank()) "Workspace" else clean
        log("Moved", "${documents.size} item${if (documents.size == 1) "" else "s"} → $label", null)
    }

    suspend fun remove(document: DocumentEntity) {
        dao.deleteById(document.id)
        log("Deleted", document.displayName, document.id)
    }

    suspend fun removeMany(documents: List<DocumentEntity>) {
        if (documents.isEmpty()) return
        dao.deleteByIds(documents.map { it.id })
        log("Deleted", "${documents.size} item${if (documents.size == 1) "" else "s"}", null)
    }

    suspend fun recordExport(document: DocumentEntity, targetLabel: String) {
        log("Exported", "${document.displayName} → $targetLabel", document.id)
    }

    suspend fun clearActivity() {
        dao.clearActivity()
    }

    suspend fun log(action: String, detail: String, documentId: Long? = null) {
        dao.insertActivity(ActivityEntity(documentId = documentId, action = action, detail = detail))
    }
}
