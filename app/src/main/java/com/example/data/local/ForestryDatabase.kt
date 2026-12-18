package com.example.data.local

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
import com.example.data.SavedInventorySummary
import com.example.data.SurveyDocument
import com.example.data.WorkspaceBackupDocument
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "survey_records")
data class SurveyRecordEntity(
    @PrimaryKey val id: String = "active_survey",
    val title: String,
    val updatedAtMillis: Long,
    val payloadJson: String
)

@Dao
interface SurveyRecordDao {
    @Query("SELECT * FROM survey_records WHERE id = :id LIMIT 1")
    fun observeById(id: String = "active_survey"): Flow<SurveyRecordEntity?>

    @Query("SELECT * FROM survey_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: String = "active_survey"): SurveyRecordEntity?

    @Query("SELECT * FROM survey_records WHERE id != 'active_survey' ORDER BY updatedAtMillis DESC")
    fun observeSavedInventories(): Flow<List<SurveyRecordEntity>>

    @Query("SELECT * FROM survey_records WHERE id != 'active_survey' ORDER BY updatedAtMillis DESC")
    suspend fun getAllSavedInventories(): List<SurveyRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SurveyRecordEntity)

    @Query("DELETE FROM survey_records WHERE id = :id")
    suspend fun deleteById(id: String = "active_survey")
}

@Database(entities = [SurveyRecordEntity::class], version = 1, exportSchema = false)
abstract class ForestryDatabase : RoomDatabase() {
    abstract fun surveyRecordDao(): SurveyRecordDao

    companion object {
        @Volatile
        private var instance: ForestryDatabase? = null

        fun getInstance(context: Context): ForestryDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ForestryDatabase::class.java,
                    "stc_forestry_db"
                ).build().also { instance = it }
            }
        }
    }
}

class SurveyRepository(context: Context) {
    private val dao = ForestryDatabase.getInstance(context).surveyRecordDao()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val documentAdapter = moshi.adapter(SurveyDocument::class.java).indent("  ")
    private val workspaceBackupAdapter = moshi.adapter(WorkspaceBackupDocument::class.java).indent("  ")

    fun observeActiveSurvey(): Flow<SurveyDocument?> {
        return dao.observeById().map { entity ->
            entity?.let { deserializeSurvey(it.payloadJson) }
        }
    }

    fun observeSavedInventories(): Flow<List<SavedInventorySummary>> {
        return dao.observeSavedInventories().map { entities ->
            entities.map { entity -> toSummary(entity) }
        }
    }

    suspend fun getAllSavedInventories(): List<SavedInventorySummary> {
        return dao.getAllSavedInventories().map { toSummary(it) }
    }

    private fun toSummary(entity: SurveyRecordEntity): SavedInventorySummary {
        val doc = deserializeSurvey(entity.payloadJson)
        val b = doc?.blockInfo
        return SavedInventorySummary(
            id = entity.id,
            plantationName = b?.plantation?.trim()?.ifBlank { null } ?: entity.title,
            blockName = b?.block?.trim() ?: "",
            extentHa = b?.extentHa ?: 0.0,
            plotCount = doc?.plots?.size ?: 0,
            updatedAtMillis = entity.updatedAtMillis
        )
    }

    suspend fun loadActiveSurvey(): SurveyDocument? {
        val entity = dao.getById() ?: return null
        return deserializeSurvey(entity.payloadJson)
    }

    suspend fun loadInventoryById(id: String): SurveyDocument? {
        val entity = dao.getById(id) ?: return null
        return deserializeSurvey(entity.payloadJson)
    }

    suspend fun saveActiveSurvey(document: SurveyDocument) {
        val json = serializeSurvey(document)
        val title = document.blockInfo.plantation.trim().ifBlank { "Untitled Survey" }
        dao.upsert(
            SurveyRecordEntity(
                id = "active_survey",
                title = title,
                updatedAtMillis = System.currentTimeMillis(),
                payloadJson = json
            )
        )
    }

    suspend fun saveNamedInventory(inventoryId: String, document: SurveyDocument) {
        val safeId = inventoryId.trim().takeIf { it.isNotBlank() && it != "active_survey" } ?: return
        val plantationTitle = document.blockInfo.plantation.trim().ifBlank { return }
        val json = serializeSurvey(document.copy(inventoryId = safeId))
        dao.upsert(
            SurveyRecordEntity(
                id = safeId,
                title = plantationTitle,
                updatedAtMillis = System.currentTimeMillis(),
                payloadJson = json
            )
        )
    }

    suspend fun deleteSavedInventory(id: String) {
        if (id != "active_survey") {
            dao.deleteById(id)
        }
    }

    suspend fun clearActiveSurvey() {
        dao.deleteById()
    }

    suspend fun getAllSavedInventoryDocuments(): List<SurveyDocument> {
        return dao.getAllSavedInventories().mapNotNull { entity ->
            deserializeSurvey(entity.payloadJson)?.let { doc ->
                if (doc.inventoryId.isBlank()) doc.copy(inventoryId = entity.id) else doc
            }
        }
    }

    fun serializeSurvey(document: SurveyDocument): String = documentAdapter.toJson(document)

    fun deserializeSurvey(json: String): SurveyDocument? {
        return try {
            documentAdapter.fromJson(json)
        } catch (_: Exception) {
            null
        }
    }

    fun serializeWorkspaceBackup(backup: WorkspaceBackupDocument): String =
        workspaceBackupAdapter.toJson(backup)

    fun deserializeWorkspaceBackup(json: String): WorkspaceBackupDocument? {
        return try {
            val trimmed = json.trim()
            if (!trimmed.contains("\"activeDocument\"")) return null
            workspaceBackupAdapter.fromJson(trimmed)
        } catch (_: Exception) {
            null
        }
    }
}
