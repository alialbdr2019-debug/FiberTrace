package com.oilfield.fibertrace.data.repository

import androidx.room.withTransaction
import com.oilfield.fibertrace.data.db.*
import kotlinx.coroutines.flow.Flow

data class RouteWithNodes(
    val route: CableRouteEntity,
    val nodes: List<RouteNodeEntity>
)

data class FullBackupData(
    val routes: List<CableRouteEntity>,
    val nodes: List<RouteNodeEntity>,
    val faults: List<FaultReportEntity>
)

class FiberRepository(private val db: FiberTraceDatabase) {
    private val routeDao = db.cableRouteDao()
    private val nodeDao = db.routeNodeDao()
    private val faultDao = db.faultReportDao()

    fun observeRoutes(): Flow<List<CableRouteEntity>> = routeDao.observeAll()
    fun observeRoute(id: Long): Flow<CableRouteEntity?> = routeDao.observeById(id)
    fun observeNodesForRoute(routeId: Long): Flow<List<RouteNodeEntity>> = nodeDao.observeByRoute(routeId)
    fun observeAllNodes(): Flow<List<RouteNodeEntity>> = nodeDao.observeAll()
    fun observeFaults(): Flow<List<FaultReportEntity>> = faultDao.observeAll()
    fun observeFault(id: Long): Flow<FaultReportEntity?> = faultDao.observeById(id)

    suspend fun getRoute(id: Long): CableRouteEntity? = routeDao.getById(id)
    suspend fun getNodesForRoute(routeId: Long): List<RouteNodeEntity> = nodeDao.getByRoute(routeId)
    suspend fun getAllRoutes(): List<CableRouteEntity> = routeDao.getAll()
    suspend fun getAllNodes(): List<RouteNodeEntity> = nodeDao.getAll()
    suspend fun getAllFaults(): List<FaultReportEntity> = faultDao.getAll()
    suspend fun getFault(id: Long): FaultReportEntity? = faultDao.getById(id)

    suspend fun saveRoute(route: CableRouteEntity): Long {
        val now = System.currentTimeMillis()
        return if (route.id == 0L) {
            routeDao.insert(route.copy(createdAt = now, updatedAt = now))
        } else {
            routeDao.update(route.copy(updatedAt = now))
            route.id
        }
    }

    suspend fun deleteRoute(routeId: Long) {
        routeDao.deleteById(routeId)
    }

    suspend fun saveNode(node: RouteNodeEntity): Long {
        return db.withTransaction {
            val savedId = if (node.id == 0L) {
                val nextIndex = nodeDao.nextOrderIndex(node.routeId)
                nodeDao.insert(node.copy(orderIndex = nextIndex))
            } else {
                nodeDao.update(node)
                node.id
            }
            routeDao.getById(node.routeId)?.let { r ->
                routeDao.update(r.copy(updatedAt = System.currentTimeMillis()))
            }
            savedId
        }
    }

    suspend fun deleteNode(node: RouteNodeEntity) {
        db.withTransaction {
            nodeDao.delete(node)
            val remaining = nodeDao.getByRoute(node.routeId)
            val reindexed = remaining.mapIndexed { idx, item -> item.copy(orderIndex = idx) }
            nodeDao.insertAll(reindexed)
            routeDao.getById(node.routeId)?.let { r ->
                routeDao.update(r.copy(updatedAt = System.currentTimeMillis()))
            }
        }
    }

    suspend fun moveNode(routeId: Long, nodeId: Long, moveUp: Boolean) {
        db.withTransaction {
            val nodes = nodeDao.getByRoute(routeId).toMutableList()
            val index = nodes.indexOfFirst { it.id == nodeId }
            if (index == -1) return@withTransaction
            val targetIndex = if (moveUp) index - 1 else index + 1
            if (targetIndex !in nodes.indices) return@withTransaction
            val item = nodes.removeAt(index)
            nodes.add(targetIndex, item)
            val reindexed = nodes.mapIndexed { idx, n -> n.copy(orderIndex = idx) }
            nodeDao.insertAll(reindexed)
            routeDao.getById(routeId)?.let { r ->
                routeDao.update(r.copy(updatedAt = System.currentTimeMillis()))
            }
        }
    }

    suspend fun saveFault(fault: FaultReportEntity): Long {
        return if (fault.id == 0L) {
            faultDao.insert(fault)
        } else {
            faultDao.update(fault)
            fault.id
        }
    }

    suspend fun deleteFault(fault: FaultReportEntity) {
        faultDao.delete(fault)
    }

    suspend fun exportAllData(): FullBackupData {
        return FullBackupData(
            routes = routeDao.getAll(),
            nodes = nodeDao.getAll(),
            faults = faultDao.getAll()
        )
    }

    /**
     * Imports a route backup appending routes, remapping node & fault foreign keys safely.
     * Returns count of imported routes and faults.
     */
    suspend fun importBackup(data: FullBackupData): Pair<Int, Int> {
        return db.withTransaction {
            val routeIdMap = mutableMapOf<Long, Long>()
            for (route in data.routes) {
                val newId = routeDao.insert(route.copy(id = 0))
                routeIdMap[route.id] = newId
            }
            for (node in data.nodes) {
                val newRouteId = routeIdMap[node.routeId] ?: continue
                nodeDao.insert(node.copy(id = 0, routeId = newRouteId))
            }
            var faultCount = 0
            for (fault in data.faults) {
                val mappedRouteId = fault.routeId?.let { routeIdMap[it] }
                faultDao.insert(fault.copy(id = 0, routeId = mappedRouteId, photoPaths = ""))
                faultCount++
            }
            routeIdMap.size to faultCount
        }
    }
}
