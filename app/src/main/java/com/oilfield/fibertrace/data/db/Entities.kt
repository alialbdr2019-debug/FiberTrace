package com.oilfield.fibertrace.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class CableType(val labelAr: String) {
    ARMORED_BURIED("مسلّح مدفون (Direct Buried)"),
    DUCT("داخل أنابيب (Duct/HDPE)"),
    AERIAL_ADSS("هوائي (ADSS)"),
    SUBSEA_CROSSING("عبور مائي / نهر")
}

enum class NodeType(val labelAr: String, val shortCode: String) {
    STATION_ODF("محطة / ODF", "ODF"),
    JOINT_CLOSURE("مفصل لحام (Joint)", "JC"),
    MANHOLE("منهول (Manhole)", "MH"),
    HANDHOLE("غرفة سحب (Handhole)", "HH"),
    SLACK_LOOP("كابل احتياطي (Slack)", "SL"),
    CROSSING("معبر طريق / أنبوب", "CR"),
    WAYPOINT("نقطة مسار (GPS)", "WP")
}

enum class FaultStatus(val labelAr: String) {
    OPEN("مفتوح"),
    IN_PROGRESS("قيد الإصلاح"),
    RESOLVED("مُغلق")
}

enum class FaultSeverity(val labelAr: String) {
    CRITICAL("حرج"),
    MEDIUM("متوسط"),
    LOW("منخفض")
}

enum class FaultCause(val labelAr: String) {
    FULL_CUT("قطع كامل"),
    EXCAVATION("حفريات / آليات"),
    BEND_PRESSURE("التواء / ضغط شديد"),
    WATER_INGRESS("دخول مياه / رطوبة"),
    SPLICE_FAILURE("تلف مفصل لحام"),
    RODENT_DAMAGE("قوارض"),
    HEAT_FIRE("حرارة / حريق"),
    UNKNOWN("غير محدد")
}

@Entity(tableName = "cable_routes")
data class CableRouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val code: String = "",
    val fieldArea: String = "",
    val coreCount: Int = 48,
    val cableType: String = CableType.ARMORED_BURIED.name,
    val helixFactor: Double = 1.015,
    val ior1310: Double = 1.4677,
    val ior1550: Double = 1.4682,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val cableTypeEnum: CableType
        get() = CableType.entries.firstOrNull { it.name == cableType } ?: CableType.ARMORED_BURIED
}

@Entity(
    tableName = "route_nodes",
    foreignKeys = [
        ForeignKey(
            entity = CableRouteEntity::class,
            parentColumns = ["id"],
            childColumns = ["routeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("routeId")]
)
data class RouteNodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routeId: Long,
    val orderIndex: Int,
    val name: String,
    val nodeType: String = NodeType.WAYPOINT.name,
    val latitude: Double,
    val longitude: Double,
    val slackMeters: Double = 0.0,
    val spliceLossDb: Double = 0.0,
    val notes: String = "",
    val photoPath: String? = null,
    val recordedAt: Long = System.currentTimeMillis()
) {
    val nodeTypeEnum: NodeType
        get() = NodeType.entries.firstOrNull { it.name == nodeType } ?: NodeType.WAYPOINT
}

@Entity(
    tableName = "fault_reports",
    foreignKeys = [
        ForeignKey(
            entity = CableRouteEntity::class,
            parentColumns = ["id"],
            childColumns = ["routeId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("routeId")]
)
data class FaultReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ticketNumber: String = "",
    val title: String,
    val routeId: Long? = null,
    val routeNameSnapshot: String = "",
    val status: String = FaultStatus.OPEN.name,
    val severity: String = FaultSeverity.CRITICAL.name,
    val cause: String = FaultCause.FULL_CUT.name,
    val otdrDistanceMeters: Double? = null,
    val measuredFromEnd: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val landmarkHint: String = "",
    val affectedCores: String = "",
    val lossBeforeDb: Double? = null,
    val lossAfterDb: Double? = null,
    val technicianName: String = "",
    val description: String = "",
    val repairAction: String = "",
    /** Pipe-separated local file paths inside internal app storage. */
    val photoPaths: String = "",
    val reportedAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null
) {
    val statusEnum: FaultStatus
        get() = FaultStatus.entries.firstOrNull { it.name == status } ?: FaultStatus.OPEN

    val severityEnum: FaultSeverity
        get() = FaultSeverity.entries.firstOrNull { it.name == severity } ?: FaultSeverity.CRITICAL

    val causeEnum: FaultCause
        get() = FaultCause.entries.firstOrNull { it.name == cause } ?: FaultCause.UNKNOWN

    val photoPathList: List<String>
        get() = photoPaths.split("|").map { it.trim() }.filter { it.isNotEmpty() }
}
