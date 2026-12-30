package com.oilfield.fibertrace.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CableRouteDao {
    @Query("SELECT * FROM cable_routes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CableRouteEntity>>

    @Query("SELECT * FROM cable_routes ORDER BY id ASC")
    suspend fun getAll(): List<CableRouteEntity>

    @Query("SELECT * FROM cable_routes WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<CableRouteEntity?>

    @Query("SELECT * FROM cable_routes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CableRouteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(route: CableRouteEntity): Long

    @Update
    suspend fun update(route: CableRouteEntity)

    @Delete
    suspend fun delete(route: CableRouteEntity)

    @Query("DELETE FROM cable_routes WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface RouteNodeDao {
    @Query("SELECT * FROM route_nodes WHERE routeId = :routeId ORDER BY orderIndex ASC, id ASC")
    fun observeByRoute(routeId: Long): Flow<List<RouteNodeEntity>>

    @Query("SELECT * FROM route_nodes ORDER BY routeId ASC, orderIndex ASC, id ASC")
    fun observeAll(): Flow<List<RouteNodeEntity>>

    @Query("SELECT * FROM route_nodes WHERE routeId = :routeId ORDER BY orderIndex ASC, id ASC")
    suspend fun getByRoute(routeId: Long): List<RouteNodeEntity>

    @Query("SELECT * FROM route_nodes ORDER BY routeId ASC, orderIndex ASC, id ASC")
    suspend fun getAll(): List<RouteNodeEntity>

    @Query("SELECT COALESCE(MAX(orderIndex), -1) + 1 FROM route_nodes WHERE routeId = :routeId")
    suspend fun nextOrderIndex(routeId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(node: RouteNodeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(nodes: List<RouteNodeEntity>)

    @Update
    suspend fun update(node: RouteNodeEntity)

    @Delete
    suspend fun delete(node: RouteNodeEntity)

    @Query("DELETE FROM route_nodes WHERE routeId = :routeId")
    suspend fun deleteByRoute(routeId: Long)
}

@Dao
interface FaultReportDao {
    @Query("SELECT * FROM fault_reports ORDER BY reportedAt DESC")
    fun observeAll(): Flow<List<FaultReportEntity>>

    @Query("SELECT * FROM fault_reports ORDER BY reportedAt DESC")
    suspend fun getAll(): List<FaultReportEntity>

    @Query("SELECT * FROM fault_reports WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<FaultReportEntity?>

    @Query("SELECT * FROM fault_reports WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FaultReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(fault: FaultReportEntity): Long

    @Update
    suspend fun update(fault: FaultReportEntity)

    @Delete
    suspend fun delete(fault: FaultReportEntity)
}
