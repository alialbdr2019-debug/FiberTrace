package com.oilfield.fibertrace.data.export

import com.oilfield.fibertrace.data.db.CableRouteEntity
import com.oilfield.fibertrace.data.db.FaultReportEntity
import com.oilfield.fibertrace.data.db.RouteNodeEntity
import com.oilfield.fibertrace.data.repository.FullBackupData
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {

    private const val BACKUP_VERSION = 1

    fun toJson(data: FullBackupData): String {
        val root = JSONObject()
        root.put("app", "FiberTrace")
        root.put("version", BACKUP_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val routesArr = JSONArray()
        for (r in data.routes) {
            routesArr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("code", r.code)
                    put("fieldArea", r.fieldArea)
                    put("coreCount", r.coreCount)
                    put("cableType", r.cableType)
                    put("helixFactor", r.helixFactor)
                    put("ior1310", r.ior1310)
                    put("ior1550", r.ior1550)
                    put("notes", r.notes)
                    put("createdAt", r.createdAt)
                    put("updatedAt", r.updatedAt)
                }
            )
        }
        root.put("routes", routesArr)

        val nodesArr = JSONArray()
        for (n in data.nodes) {
            nodesArr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("routeId", n.routeId)
                    put("orderIndex", n.orderIndex)
                    put("name", n.name)
                    put("nodeType", n.nodeType)
                    put("latitude", n.latitude)
                    put("longitude", n.longitude)
                    put("slackMeters", n.slackMeters)
                    put("spliceLossDb", n.spliceLossDb)
                    put("notes", n.notes)
                    put("recordedAt", n.recordedAt)
                }
            )
        }
        root.put("nodes", nodesArr)

        val faultsArr = JSONArray()
        for (f in data.faults) {
            faultsArr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("ticketNumber", f.ticketNumber)
                    put("title", f.title)
                    if (f.routeId != null) put("routeId", f.routeId) else put("routeId", JSONObject.NULL)
                    put("routeNameSnapshot", f.routeNameSnapshot)
                    put("status", f.status)
                    put("severity", f.severity)
                    put("cause", f.cause)
                    if (f.otdrDistanceMeters != null) put("otdrDistanceMeters", f.otdrDistanceMeters)
                    put("measuredFromEnd", f.measuredFromEnd)
                    if (f.latitude != null) put("latitude", f.latitude)
                    if (f.longitude != null) put("longitude", f.longitude)
                    put("landmarkHint", f.landmarkHint)
                    put("affectedCores", f.affectedCores)
                    if (f.lossBeforeDb != null) put("lossBeforeDb", f.lossBeforeDb)
                    if (f.lossAfterDb != null) put("lossAfterDb", f.lossAfterDb)
                    put("technicianName", f.technicianName)
                    put("description", f.description)
                    put("repairAction", f.repairAction)
                    put("reportedAt", f.reportedAt)
                    if (f.resolvedAt != null) put("resolvedAt", f.resolvedAt)
                }
            )
        }
        root.put("faults", faultsArr)

        return root.toString(2)
    }

    fun fromJson(json: String): FullBackupData {
        val root = JSONObject(json)
        val routes = mutableListOf<CableRouteEntity>()
        val nodes = mutableListOf<RouteNodeEntity>()
        val faults = mutableListOf<FaultReportEntity>()

        val routesArr = root.optJSONArray("routes") ?: JSONArray()
        for (i in 0 until routesArr.length()) {
            val o = routesArr.getJSONObject(i)
            routes.add(
                CableRouteEntity(
                    id = o.optLong("id", 0L),
                    name = o.optString("name", "مسار مستورد"),
                    code = o.optString("code", ""),
                    fieldArea = o.optString("fieldArea", ""),
                    coreCount = o.optInt("coreCount", 48),
                    cableType = o.optString("cableType", "ARMORED_BURIED"),
                    helixFactor = o.optDouble("helixFactor", 1.015),
                    ior1310 = o.optDouble("ior1310", 1.4677),
                    ior1550 = o.optDouble("ior1550", 1.4682),
                    notes = o.optString("notes", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }

        val nodesArr = root.optJSONArray("nodes") ?: JSONArray()
        for (i in 0 until nodesArr.length()) {
            val o = nodesArr.getJSONObject(i)
            nodes.add(
                RouteNodeEntity(
                    id = o.optLong("id", 0L),
                    routeId = o.optLong("routeId", 0L),
                    orderIndex = o.optInt("orderIndex", i),
                    name = o.optString("name", "نقطة ${i + 1}"),
                    nodeType = o.optString("nodeType", "WAYPOINT"),
                    latitude = o.getDouble("latitude"),
                    longitude = o.getDouble("longitude"),
                    slackMeters = o.optDouble("slackMeters", 0.0),
                    spliceLossDb = o.optDouble("spliceLossDb", 0.0),
                    notes = o.optString("notes", ""),
                    recordedAt = o.optLong("recordedAt", System.currentTimeMillis())
                )
            )
        }

        val faultsArr = root.optJSONArray("faults") ?: JSONArray()
        for (i in 0 until faultsArr.length()) {
            val o = faultsArr.getJSONObject(i)
            faults.add(
                FaultReportEntity(
                    id = o.optLong("id", 0L),
                    ticketNumber = o.optString("ticketNumber", ""),
                    title = o.optString("title", "عطل"),
                    routeId = if (o.isNull("routeId")) null else o.optLong("routeId"),
                    routeNameSnapshot = o.optString("routeNameSnapshot", ""),
                    status = o.optString("status", "OPEN"),
                    severity = o.optString("severity", "CRITICAL"),
                    cause = o.optString("cause", "FULL_CUT"),
                    otdrDistanceMeters = if (o.has("otdrDistanceMeters") && !o.isNull("otdrDistanceMeters")) o.optDouble("otdrDistanceMeters") else null,
                    measuredFromEnd = o.optBoolean("measuredFromEnd", false),
                    latitude = if (o.has("latitude") && !o.isNull("latitude")) o.optDouble("latitude") else null,
                    longitude = if (o.has("longitude") && !o.isNull("longitude")) o.optDouble("longitude") else null,
                    landmarkHint = o.optString("landmarkHint", ""),
                    affectedCores = o.optString("affectedCores", ""),
                    lossBeforeDb = if (o.has("lossBeforeDb") && !o.isNull("lossBeforeDb")) o.optDouble("lossBeforeDb") else null,
                    lossAfterDb = if (o.has("lossAfterDb") && !o.isNull("lossAfterDb")) o.optDouble("lossAfterDb") else null,
                    technicianName = o.optString("technicianName", ""),
                    description = o.optString("description", ""),
                    repairAction = o.optString("repairAction", ""),
                    reportedAt = o.optLong("reportedAt", System.currentTimeMillis()),
                    resolvedAt = if (o.has("resolvedAt") && !o.isNull("resolvedAt")) o.optLong("resolvedAt") else null
                )
            )
        }

        return FullBackupData(routes = routes, nodes = nodes, faults = faults)
    }
}
