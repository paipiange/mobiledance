package com.paipiange.mobiledance.storage

import androidx.room.withTransaction
import com.paipiange.mobiledance.launcher.AppKey
import com.paipiange.mobiledance.launcher.LaunchableApp
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * 桌面布局仓库：只持久化正常态布局（网格索引），舞蹈动画不写库。
 * 所有多步修改在一个事务内完成并递增 layout_revision。
 */
class LayoutRepository(
    private val db: LauncherDatabase,
    private val dao: LayoutDao
) {
    fun observePages(): Flow<List<WorkspacePageEntity>> = dao.pages()
    fun observeItems(pageId: String): Flow<List<WorkspaceItemEntity>> = dao.itemsForPage(pageId)
    fun observeDock(): Flow<List<WorkspaceItemEntity>> = dao.itemsInContainer(CONTAINER_DOCK)
    fun observeMeta(): Flow<LayoutMetaEntity?> = dao.meta()

    suspend fun metaSnapshot(): LayoutMetaEntity? = dao.metaSnapshot()

    suspend fun itemsSnapshot(pageId: String): List<WorkspaceItemEntity> = dao.itemsForPageSnapshot(pageId)

    suspend fun dockSnapshot(): List<WorkspaceItemEntity> = dao.itemsInContainerSnapshot(CONTAINER_DOCK)

    suspend fun pagesSnapshot(): List<WorkspacePageEntity> = dao.pagesSnapshot()

    /** 首次初始化：原子化填充 2 页工作区 + 4 个 Dock 位。 */
    suspend fun ensureInitialized(apps: List<LaunchableApp>, cols: Int, rows: Int) {
        db.withTransaction {
            val meta = dao.metaSnapshot()
            if (meta != null && meta.initialized == 1) return@withTransaction
            val pageCapacity = cols * rows
            dao.upsertPage(WorkspacePageEntity("page_0", 0))
            dao.upsertPage(WorkspacePageEntity("page_1", 1))
            // Dock：排序后的前 4 个应用
            val dockApps = apps.take(4)
            dockApps.forEachIndexed { slot, app ->
                dao.upsertItem(
                    WorkspaceItemEntity(
                        itemId = UUID.randomUUID().toString(),
                        componentFlat = app.key.componentFlat,
                        userSerial = app.key.userSerial,
                        container = CONTAINER_DOCK,
                        pageId = null,
                        cellX = slot,
                        cellY = 0
                    )
                )
            }
            // 工作区：最多 2 页，每页 pageCapacity 个
            val workspaceApps = apps.drop(4)
            val maxItems = pageCapacity * 2
            workspaceApps.take(maxItems).forEachIndexed { index, app ->
                val pageIndex = index / pageCapacity
                val inPage = index % pageCapacity
                dao.upsertItem(
                    WorkspaceItemEntity(
                        itemId = UUID.randomUUID().toString(),
                        componentFlat = app.key.componentFlat,
                        userSerial = app.key.userSerial,
                        container = CONTAINER_WORKSPACE,
                        pageId = "page_$pageIndex",
                        cellX = inPage % cols,
                        cellY = inPage / cols
                    )
                )
            }
            dao.upsertMeta(
                LayoutMetaEntity(
                    schemaVersion = 1,
                    layoutRevision = 1,
                    gridColumns = cols,
                    gridRows = rows,
                    initialized = 1
                )
            )
        }
    }

    /** 添加应用到当前页第一个空格；返回新 itemId，页满返回 null。 */
    suspend fun addToWorkspace(pageId: String, app: LaunchableApp, cols: Int, rows: Int): String? {
        return db.withTransaction {
            var target: Pair<Int, Int>? = null
            outer@ for (y in 0 until rows) {
                for (x in 0 until cols) {
                    if (dao.workspaceItemAt(pageId, x, y) == null) {
                        target = x to y
                        break@outer
                    }
                }
            }
            val (cx, cy) = target ?: return@withTransaction null
            val itemId = UUID.randomUUID().toString()
            dao.upsertItem(
                WorkspaceItemEntity(
                    itemId = itemId,
                    componentFlat = app.key.componentFlat,
                    userSerial = app.key.userSerial,
                    container = CONTAINER_WORKSPACE,
                    pageId = pageId,
                    cellX = cx,
                    cellY = cy
                )
            )
            dao.bumpRevision()
            itemId
        }
    }

    /**
     * 移动/交换：item 移动到目标位置；目标位置已有其它图标时两者互换。
     * 支持工作区格位与 Dock 槽位互迁。
     */
    suspend fun relocate(
        itemId: String,
        targetContainer: String,
        targetPageId: String?,
        targetCellX: Int,
        targetCellY: Int
    ): Boolean {
        return db.withTransaction {
            val item = dao.itemById(itemId) ?: return@withTransaction false
            if (item.container == targetContainer && item.pageId == targetPageId &&
                item.cellX == targetCellX && item.cellY == targetCellY
            ) {
                return@withTransaction true
            }
            val occupant = if (targetContainer == CONTAINER_DOCK) {
                dao.dockItemAt(targetCellX)
            } else {
                dao.workspaceItemAt(targetPageId ?: "", targetCellX, targetCellY)
            }
            if (occupant != null && occupant.itemId != itemId) {
                // 互换：占用者回到 item 的原位置
                dao.upsertItem(
                    occupant.copy(
                        container = item.container,
                        pageId = item.pageId,
                        cellX = item.cellX,
                        cellY = item.cellY
                    )
                )
            }
            dao.upsertItem(
                item.copy(
                    container = targetContainer,
                    pageId = targetPageId,
                    cellX = targetCellX,
                    cellY = targetCellY
                )
            )
            dao.bumpRevision()
            true
        }
    }

    suspend fun removeItem(itemId: String) {
        db.withTransaction {
            dao.deleteItem(itemId)
            dao.bumpRevision()
        }
    }

    /** 应用被卸载：移除其全部布局项（工作区与 Dock），并清理空页。 */
    suspend fun removePackage(packageName: String) {
        db.withTransaction {
            dao.deleteByComponentPrefix("$packageName/%")
            dao.bumpRevision()
        }
        prunePages()
    }

    /** 清理最后一页之外的空页（首页保留）。 */
    suspend fun prunePages() {
        db.withTransaction {
            val pages = dao.pagesSnapshot()
            for (page in pages.reversed()) {
                if (page.pageId == "page_0") continue
                val items = dao.itemsForPageSnapshot(page.pageId)
                if (items.isEmpty()) dao.deletePage(page.pageId)
            }
        }
    }

    /** 行数增加：仅更新元数据，不需要迁移。 */
    suspend fun setRows(newRows: Int) {
        db.withTransaction {
            val meta = dao.metaSnapshot() ?: return@withTransaction
            dao.upsertMeta(meta.copy(gridRows = newRows))
            dao.bumpRevision()
        }
    }

    /** 行数缩减时，把越界项按稳定顺序迁移到新页。 */
    suspend fun migrateForRows(newRows: Int): Int {
        return db.withTransaction {
            var moved = 0
            val pages = dao.pagesSnapshot()
            val allItems = dao.allItemsSnapshot()
            val workspace = allItems.filter { it.container == CONTAINER_WORKSPACE }
            val overflow = workspace.filter { it.cellY >= newRows }.sortedWith(
                compareBy({ it.pageId }, { it.cellY }, { it.cellX })
            )
            if (overflow.isNotEmpty()) {
                var lastPage = pages.size
                var pageItems = dao.itemsForPageSnapshot("page_${lastPage - 1}").size
                var targetPage = lastPage - 1
                for (item in overflow) {
                    var targetCellY = dao.maxCellY("page_$targetPage")?.plus(1) ?: 0
                    if (targetCellY >= newRows) {
                        // 该页也满：开新页
                        targetPage = lastPage
                        dao.upsertPage(WorkspacePageEntity("page_$targetPage", lastPage))
                        lastPage++
                        targetCellY = 0
                    }
                    dao.upsertItem(item.copy(pageId = "page_$targetPage", cellY = targetCellY))
                    moved++
                }
            }
            val meta = dao.metaSnapshot()
            if (meta != null) {
                dao.upsertMeta(meta.copy(gridRows = newRows))
                dao.bumpRevision()
            }
            moved
        }
    }

    fun toKey(item: WorkspaceItemEntity): AppKey =
        AppKey(item.componentFlat, item.userSerial)
}
