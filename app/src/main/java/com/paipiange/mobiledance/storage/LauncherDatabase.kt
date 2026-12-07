package com.paipiange.mobiledance.storage

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.ColumnInfo
import kotlinx.coroutines.flow.Flow

const val CONTAINER_WORKSPACE = "WORKSPACE"
const val CONTAINER_DOCK = "DOCK"

@Entity(tableName = "workspace_pages")
data class WorkspacePageEntity(
    @PrimaryKey @ColumnInfo(name = "page_id") val pageId: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int
)

@Entity(tableName = "workspace_items")
data class WorkspaceItemEntity(
    @PrimaryKey @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "component_flat") val componentFlat: String,
    @ColumnInfo(name = "user_serial") val userSerial: Long,
    @ColumnInfo(name = "container") val container: String,
    @ColumnInfo(name = "page_id") val pageId: String?,
    @ColumnInfo(name = "cell_x") val cellX: Int,
    @ColumnInfo(name = "cell_y") val cellY: Int,
    @ColumnInfo(name = "span_x") val spanX: Int = 1,
    @ColumnInfo(name = "span_y") val spanY: Int = 1,
    @ColumnInfo(name = "rank") val rank: Int = 0
)

@Entity(tableName = "layout_meta")
data class LayoutMetaEntity(
    @PrimaryKey @ColumnInfo(name = "singleton_id") val singletonId: Int = 1,
    @ColumnInfo(name = "schema_version") val schemaVersion: Int,
    @ColumnInfo(name = "layout_revision") val layoutRevision: Long,
    @ColumnInfo(name = "grid_columns") val gridColumns: Int,
    @ColumnInfo(name = "grid_rows") val gridRows: Int,
    @ColumnInfo(name = "initialized") val initialized: Int
)

@Dao
interface LayoutDao {

    @Query("SELECT * FROM workspace_pages ORDER BY sort_order ASC")
    fun pages(): Flow<List<WorkspacePageEntity>>

    @Query("SELECT * FROM workspace_pages ORDER BY sort_order ASC")
    suspend fun pagesSnapshot(): List<WorkspacePageEntity>

    @Query("SELECT * FROM workspace_items WHERE page_id = :pageId ORDER BY cell_y ASC, cell_x ASC")
    fun itemsForPage(pageId: String): Flow<List<WorkspaceItemEntity>>

    @Query("SELECT * FROM workspace_items WHERE page_id = :pageId ORDER BY cell_y ASC, cell_x ASC")
    suspend fun itemsForPageSnapshot(pageId: String): List<WorkspaceItemEntity>

    @Query("SELECT * FROM workspace_items WHERE container = :container ORDER BY cell_y ASC, cell_x ASC")
    fun itemsInContainer(container: String): Flow<List<WorkspaceItemEntity>>

    @Query("SELECT * FROM workspace_items WHERE container = :container ORDER BY cell_y ASC, cell_x ASC")
    suspend fun itemsInContainerSnapshot(container: String): List<WorkspaceItemEntity>

    @Query("SELECT * FROM workspace_items")
    suspend fun allItemsSnapshot(): List<WorkspaceItemEntity>

    @Query("SELECT * FROM workspace_items WHERE item_id = :itemId")
    suspend fun itemById(itemId: String): WorkspaceItemEntity?

    @Query("SELECT * FROM workspace_items WHERE container = 'WORKSPACE' AND page_id = :pageId AND cell_x = :cellX AND cell_y = :cellY")
    suspend fun workspaceItemAt(pageId: String, cellX: Int, cellY: Int): WorkspaceItemEntity?

    @Query("SELECT * FROM workspace_items WHERE container = 'DOCK' AND cell_x = :slot")
    suspend fun dockItemAt(slot: Int): WorkspaceItemEntity?

    @Query("SELECT * FROM layout_meta WHERE singleton_id = 1")
    fun meta(): Flow<LayoutMetaEntity?>

    @Query("SELECT * FROM layout_meta WHERE singleton_id = 1")
    suspend fun metaSnapshot(): LayoutMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPage(page: WorkspacePageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: WorkspaceItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeta(meta: LayoutMetaEntity)

    @Query("DELETE FROM workspace_items WHERE item_id = :itemId")
    suspend fun deleteItem(itemId: String)

    @Query("DELETE FROM workspace_items WHERE component_flat LIKE :pattern")
    suspend fun deleteByComponentPrefix(pattern: String)

    @Query("DELETE FROM workspace_pages WHERE page_id = :pageId")
    suspend fun deletePage(pageId: String)

    @Query("UPDATE layout_meta SET layout_revision = layout_revision + 1 WHERE singleton_id = 1")
    suspend fun bumpRevision()

    @Query("SELECT MAX(cell_y) FROM workspace_items WHERE container = 'WORKSPACE' AND page_id = :pageId")
    suspend fun maxCellY(pageId: String): Int?
}

@Database(
    entities = [WorkspacePageEntity::class, WorkspaceItemEntity::class, LayoutMetaEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun layoutDao(): LayoutDao
}
