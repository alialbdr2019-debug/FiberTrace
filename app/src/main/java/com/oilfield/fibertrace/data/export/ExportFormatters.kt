package com.oilfield.fibertrace.data.export

import com.oilfield.fibertrace.data.db.CableRouteEntity
import com.oilfield.fibertrace.data.db.FaultReportEntity
import com.oilfield.fibertrace.data.db.RouteNodeEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure Kotlin formatters for KML (Google Earth / OsmAnd / Organic Maps) and UTF-8 BOM CSV (Excel).
 */
object ExportFormatters {

    fun formatTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        sdf.timeZone = TimeZone.getDefault()
        return sdf.format(Date(millis))
    }

    fun formatDowntimeAr(reportedAt: Long, resolvedAt: Long?): String {
        if (resolvedAt == null || resolvedAt < reportedAt) return "غير مُغلق بعد"
        val totalMinutes = (resolvedAt - reportedAt) / 60_000L
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val mins = totalMinutes % 60
        return buildString {
            if (days > 0) append("$days يوم ")
            if (hours > 0) append("$hours ساعة ")
            append("$mins دقيقة")
        }.trim()
    }

    fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun escapeCsv(raw: String): String {
        val needsQuote = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        return if (needsQuote) "\"${raw.replace("\"", "\"\"")}\"" else raw
    }

    fun buildKml(
        documentName: String,
        routes: List<Pair<CableRouteEntity, List<RouteNodeEntity>>>,
        faults: List<FaultReportEntity> = emptyList()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
        sb.appendLine("  <Document>")
        sb.appendLine("    <name>${escapeXml(documentName)}</name>")
        sb.appendLine("""    <Style id="cableLine"><LineStyle><color>ff7d8a0e</color><width>4</width></LineStyle></Style>""")
        sb.appendLine("""    <Style id="nodePoint"><IconStyle><color>ff227ee6</color><scale>1.0</scale></IconStyle></Style>""")
        sb.appendLine("""    <Style id="faultPoint"><IconStyle><color>ff2f2fd3</color><scale>1.2</scale></IconStyle></Style>""")

        for ((route, nodes) in routes) {
            sb.appendLine("    <Folder>")
            sb.appendLine("      <name>${escapeXml(route.name)}</name>")
            if (nodes.size >= 2) {
                sb.appendLine("      <Placemark>")
                sb.appendLine("        <name>${escapeXml(route.name)} (${route.coreCount} Core)</name>")
                sb.appendLine("        <description>${escapeXml("${route.cableTypeEnum.labelAr} | Helix: ${route.helixFactor} | ${route.fieldArea}")}</description>")
                sb.appendLine("        <styleUrl>#cableLine</styleUrl>")
                sb.appendLine("        <LineString><tessellate>1</tessellate><coordinates>")
                val coords = nodes.joinToString(" ") {
                    String.format(Locale.US, "%.7f,%.7f,0", it.longitude, it.latitude)
                }
                sb.appendLine("          $coords")
                sb.appendLine("        </coordinates></LineString>")
                sb.appendLine("      </Placemark>")
            }
            for (node in nodes) {
                sb.appendLine("      <Placemark>")
                sb.appendLine("        <name>${escapeXml("${node.nodeTypeEnum.shortCode}: ${node.name}")}</name>")
                val desc = buildString {
                    append(node.nodeTypeEnum.labelAr)
                    if (node.slackMeters > 0) append(" | Slack: ${node.slackMeters}m")
                    if (node.spliceLossDb > 0) append(" | Loss: ${node.spliceLossDb} dB")
                    if (node.notes.isNotBlank()) append(" | ${node.notes}")
                }
                sb.appendLine("        <description>${escapeXml(desc)}</description>")
                sb.appendLine("        <styleUrl>#nodePoint</styleUrl>")
                sb.appendLine("        <Point><coordinates>${String.format(Locale.US, "%.7f,%.7f,0", node.longitude, node.latitude)}</coordinates></Point>")
                sb.appendLine("      </Placemark>")
            }
            sb.appendLine("    </Folder>")
        }

        val locatedFaults = faults.filter { it.latitude != null && it.longitude != null }
        if (locatedFaults.isNotEmpty()) {
            sb.appendLine("    <Folder>")
            sb.appendLine("      <name>الأعطال المسجلة</name>")
            for (f in locatedFaults) {
                sb.appendLine("      <Placemark>")
                sb.appendLine("        <name>${escapeXml(f.title)}</name>")
                sb.appendLine("        <description>${escapeXml("${f.statusEnum.labelAr} | ${f.causeEnum.labelAr} | ${f.landmarkHint}")}</description>")
                sb.appendLine("        <styleUrl>#faultPoint</styleUrl>")
                sb.appendLine("        <Point><coordinates>${String.format(Locale.US, "%.7f,%.7f,0", f.longitude, f.latitude)}</coordinates></Point>")
                sb.appendLine("      </Placemark>")
            }
            sb.appendLine("    </Folder>")
        }

        sb.appendLine("  </Document>")
        sb.appendLine("</kml>")
        return sb.toString()
    }

    /**
     * Generates a CSV report with UTF-8 BOM so Microsoft Excel displays Arabic text cleanly.
     */
    fun buildFaultsCsv(faults: List<FaultReportEntity>): String {
        val bom = "\uFEFF"
        val header = listOf(
            "رقم البلاغ",
            "العنوان",
            "المسار",
            "الحالة",
            "الأهمية",
            "السبب",
            "مسافة OTDR (م)",
            "من النهاية",
            "خط العرض",
            "خط الطول",
            "أقرب معلم",
            "الشعيرات المتأثرة",
            "الفقد قبل (dB)",
            "الفقد بعد (dB)",
            "الفني المسؤول",
            "وقت البلاغ",
            "وقت الإصلاح",
            "مدة التوقف",
            "الوصف",
            "إجراء الإصلاح"
        ).joinToString(",") { escapeCsv(it) }

        val sb = StringBuilder(bom)
        sb.appendLine(header)
        for (f in faults) {
            val row = listOf(
                f.ticketNumber.ifBlank { "#${f.id}" },
                f.title,
                f.routeNameSnapshot,
                f.statusEnum.labelAr,
                f.severityEnum.labelAr,
                f.causeEnum.labelAr,
                f.otdrDistanceMeters?.let { String.format(Locale.US, "%.1f", it) } ?: "",
                if (f.measuredFromEnd) "نعم" else "لا",
                f.latitude?.let { String.format(Locale.US, "%.6f", it) } ?: "",
                f.longitude?.let { String.format(Locale.US, "%.6f", it) } ?: "",
                f.landmarkHint,
                f.affectedCores,
                f.lossBeforeDb?.let { String.format(Locale.US, "%.2f", it) } ?: "",
                f.lossAfterDb?.let { String.format(Locale.US, "%.2f", it) } ?: "",
                f.technicianName,
                formatTimestamp(f.reportedAt),
                f.resolvedAt?.let { formatTimestamp(it) } ?: "",
                formatDowntimeAr(f.reportedAt, f.resolvedAt),
                f.description,
                f.repairAction
            ).joinToString(",") { escapeCsv(it) }
            sb.appendLine(row)
        }
        return sb.toString()
    }
}
