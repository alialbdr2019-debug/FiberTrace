package com.oilfield.fibertrace.domain

/**
 * Pure domain representation of an ordered route node used by the OTDR fault locator.
 */
data class OtdrNode(
    val id: Long,
    val name: String,
    val typeLabel: String,
    val latitude: Double,
    val longitude: Double,
    val slackMeters: Double = 0.0
) {
    val location: LatLng get() = LatLng(latitude, longitude)
}

enum class OtdrResultStatus {
    ON_SEGMENT,
    INSIDE_SLACK_NODE,
    BEFORE_START,
    BEYOND_END,
    INSUFFICIENT_NODES
}

data class OtdrCalculationResult(
    val status: OtdrResultStatus,
    val location: LatLng?,
    val measuredOpticalMeters: Double,
    val correctedOpticalMeters: Double,
    val netOpticalMetersAfterLaunch: Double,
    val totalRouteGroundMeters: Double,
    val totalRouteOpticalMeters: Double,
    val totalRouteSlackMeters: Double,
    val cumulativeGroundMetersToFault: Double,
    val cumulativeSlackMetersToFault: Double,
    val previousNode: OtdrNode?,
    val nextNode: OtdrNode?,
    val distanceFromPreviousNodeGroundMeters: Double,
    val distanceToNextNodeGroundMeters: Double,
    val segmentIndexInOrderedPath: Int,
    val segmentFraction: Double,
    val overflowMeters: Double = 0.0,
    val messageAr: String
)

data class RouteMetrics(
    val totalGroundMeters: Double,
    val totalSlackMeters: Double,
    val totalOpticalMeters: Double
)

object OtdrCalculator {

    fun computeRouteMetrics(nodes: List<OtdrNode>, helixFactor: Double): RouteMetrics {
        if (nodes.isEmpty()) return RouteMetrics(0.0, 0.0, 0.0)
        val safeHelix = helixFactor.coerceAtLeast(1.0)
        var ground = 0.0
        var slack = 0.0
        for (i in nodes.indices) {
            slack += nodes[i].slackMeters.coerceAtLeast(0.0)
            if (i < nodes.lastIndex) {
                ground += GeoMath.haversineMeters(nodes[i].location, nodes[i + 1].location)
            }
        }
        val optical = ground * safeHelix + slack
        return RouteMetrics(ground, slack, optical)
    }

    /**
     * Converts an OTDR reading (in optical meters) into an exact GPS coordinate along [nodes].
     *
     * Accounts for:
     * - Measurement direction (start→end or reverse end→start)
     * - Optional IOR correction: d_corrected = d_measured * (iorUsed / iorCable)
     * - Launch cable / pulse suppressor subtraction
     * - Coiled slack loops stored at individual manholes/joint closures
     * - Cable helix / over-length factor along buried/aerial segments
     */
    fun locateFault(
        nodes: List<OtdrNode>,
        measuredOpticalMeters: Double,
        helixFactor: Double = 1.015,
        reverseDirection: Boolean = false,
        launchCableMeters: Double = 0.0,
        iorUsed: Double = 1.4682,
        iorCable: Double = 1.4682
    ): OtdrCalculationResult {
        if (nodes.size < 2) {
            return OtdrCalculationResult(
                status = OtdrResultStatus.INSUFFICIENT_NODES,
                location = nodes.firstOrNull()?.location,
                measuredOpticalMeters = measuredOpticalMeters,
                correctedOpticalMeters = measuredOpticalMeters,
                netOpticalMetersAfterLaunch = measuredOpticalMeters - launchCableMeters,
                totalRouteGroundMeters = 0.0,
                totalRouteOpticalMeters = 0.0,
                totalRouteSlackMeters = nodes.sumOf { it.slackMeters.coerceAtLeast(0.0) },
                cumulativeGroundMetersToFault = 0.0,
                cumulativeSlackMetersToFault = 0.0,
                previousNode = nodes.firstOrNull(),
                nextNode = null,
                distanceFromPreviousNodeGroundMeters = 0.0,
                distanceToNextNodeGroundMeters = 0.0,
                segmentIndexInOrderedPath = -1,
                segmentFraction = 0.0,
                messageAr = "يجب إضافة نقطتين على الأقل في المسار (بداية ونهاية) لحساب موقع القطع."
            )
        }

        val safeHelix = helixFactor.coerceAtLeast(1.0)
        val iorRatio = if (iorCable > 0.0 && iorUsed > 0.0) iorUsed / iorCable else 1.0
        val correctedOptical = measuredOpticalMeters * iorRatio
        val netOptical = correctedOptical - launchCableMeters.coerceAtLeast(0.0)

        val ordered = if (reverseDirection) nodes.reversed() else nodes
        val metrics = computeRouteMetrics(ordered, safeHelix)

        if (netOptical < 0.0) {
            val startNode = ordered.first()
            return OtdrCalculationResult(
                status = OtdrResultStatus.BEFORE_START,
                location = startNode.location,
                measuredOpticalMeters = measuredOpticalMeters,
                correctedOpticalMeters = correctedOptical,
                netOpticalMetersAfterLaunch = netOptical,
                totalRouteGroundMeters = metrics.totalGroundMeters,
                totalRouteOpticalMeters = metrics.totalOpticalMeters,
                totalRouteSlackMeters = metrics.totalSlackMeters,
                cumulativeGroundMetersToFault = 0.0,
                cumulativeSlackMetersToFault = 0.0,
                previousNode = startNode,
                nextNode = ordered[1],
                distanceFromPreviousNodeGroundMeters = 0.0,
                distanceToNextNodeGroundMeters = GeoMath.haversineMeters(startNode.location, ordered[1].location),
                segmentIndexInOrderedPath = 0,
                segmentFraction = 0.0,
                overflowMeters = -netOptical,
                messageAr = "المسافة بعد طرح كابل الإطلاق أقل من صفر — تحقق من كون القطع داخل المحطة أو وصلة البداية."
            )
        }

        var remaining = netOptical
        var cumGround = 0.0
        var cumSlack = 0.0

        for (i in ordered.indices) {
            val node = ordered[i]
            val nodeSlack = node.slackMeters.coerceAtLeast(0.0)

            // Check if the fault falls within the coiled slack stored at this node.
            if (nodeSlack > 0.0 && remaining <= nodeSlack) {
                val nextNode = ordered.getOrNull(i + 1)
                val distNext = if (nextNode != null) GeoMath.haversineMeters(node.location, nextNode.location) else 0.0
                return OtdrCalculationResult(
                    status = OtdrResultStatus.INSIDE_SLACK_NODE,
                    location = node.location,
                    measuredOpticalMeters = measuredOpticalMeters,
                    correctedOpticalMeters = correctedOptical,
                    netOpticalMetersAfterLaunch = netOptical,
                    totalRouteGroundMeters = metrics.totalGroundMeters,
                    totalRouteOpticalMeters = metrics.totalOpticalMeters,
                    totalRouteSlackMeters = metrics.totalSlackMeters,
                    cumulativeGroundMetersToFault = cumGround,
                    cumulativeSlackMetersToFault = cumSlack + remaining,
                    previousNode = node,
                    nextNode = nextNode,
                    distanceFromPreviousNodeGroundMeters = 0.0,
                    distanceToNextNodeGroundMeters = distNext,
                    segmentIndexInOrderedPath = i,
                    segmentFraction = 0.0,
                    messageAr = "القطع يقع على الأرجح داخل احتياطي الكابل (Slack) عند النقطة: ${node.name} (${GeoMath.formatDistanceAr(remaining)} داخل الاحتياطي)."
                )
            }
            remaining -= nodeSlack
            cumSlack += nodeSlack

            if (i == ordered.lastIndex) {
                val prev = ordered[i - 1]
                val lastSeg = GeoMath.haversineMeters(prev.location, node.location)
                return if (remaining <= 0.0001) {
                    OtdrCalculationResult(
                        status = OtdrResultStatus.ON_SEGMENT,
                        location = node.location,
                        measuredOpticalMeters = measuredOpticalMeters,
                        correctedOpticalMeters = correctedOptical,
                        netOpticalMetersAfterLaunch = netOptical,
                        totalRouteGroundMeters = metrics.totalGroundMeters,
                        totalRouteOpticalMeters = metrics.totalOpticalMeters,
                        totalRouteSlackMeters = metrics.totalSlackMeters,
                        cumulativeGroundMetersToFault = cumGround,
                        cumulativeSlackMetersToFault = cumSlack,
                        previousNode = prev,
                        nextNode = node,
                        distanceFromPreviousNodeGroundMeters = lastSeg,
                        distanceToNextNodeGroundMeters = 0.0,
                        segmentIndexInOrderedPath = i - 1,
                        segmentFraction = 1.0,
                        messageAr = "القطع يقع تماماً عند نقطة النهاية: ${node.name}."
                    )
                } else {
                    OtdrCalculationResult(
                        status = OtdrResultStatus.BEYOND_END,
                        location = node.location,
                        measuredOpticalMeters = measuredOpticalMeters,
                        correctedOpticalMeters = correctedOptical,
                        netOpticalMetersAfterLaunch = netOptical,
                        totalRouteGroundMeters = metrics.totalGroundMeters,
                        totalRouteOpticalMeters = metrics.totalOpticalMeters,
                        totalRouteSlackMeters = metrics.totalSlackMeters,
                        cumulativeGroundMetersToFault = cumGround,
                        cumulativeSlackMetersToFault = cumSlack,
                        previousNode = node,
                        nextNode = null,
                        distanceFromPreviousNodeGroundMeters = 0.0,
                        distanceToNextNodeGroundMeters = 0.0,
                        segmentIndexInOrderedPath = i - 1,
                        segmentFraction = 1.0,
                        overflowMeters = remaining,
                        messageAr = "قراءة OTDR تتجاوز طول المسار المسجّل بمقدار ${GeoMath.formatDistanceAr(remaining)}. تحقق من الاحتياطيات غير المسجلة أو معامل IOR أو كابل الإطلاق."
                    )
                }
            }

            val nextNode = ordered[i + 1]
            val segGround = GeoMath.haversineMeters(node.location, nextNode.location)
            val segOptical = segGround * safeHelix

            if (remaining <= segOptical) {
                val fraction = if (segOptical > 0.0) (remaining / segOptical).coerceIn(0.0, 1.0) else 0.0
                val faultPoint = GeoMath.interpolate(node.location, nextNode.location, fraction)
                val distFromPrev = segGround * fraction
                val distToNext = segGround * (1.0 - fraction)
                val origSegIdx = if (reverseDirection) (nodes.lastIndex - 1 - i) else i
                val origFrac = if (reverseDirection) (1.0 - fraction) else fraction

                return OtdrCalculationResult(
                    status = OtdrResultStatus.ON_SEGMENT,
                    location = faultPoint,
                    measuredOpticalMeters = measuredOpticalMeters,
                    correctedOpticalMeters = correctedOptical,
                    netOpticalMetersAfterLaunch = netOptical,
                    totalRouteGroundMeters = metrics.totalGroundMeters,
                    totalRouteOpticalMeters = metrics.totalOpticalMeters,
                    totalRouteSlackMeters = metrics.totalSlackMeters,
                    cumulativeGroundMetersToFault = cumGround + distFromPrev,
                    cumulativeSlackMetersToFault = cumSlack,
                    previousNode = node,
                    nextNode = nextNode,
                    distanceFromPreviousNodeGroundMeters = distFromPrev,
                    distanceToNextNodeGroundMeters = distToNext,
                    segmentIndexInOrderedPath = origSegIdx,
                    segmentFraction = origFrac,
                    messageAr = "القطع على بُعد ${GeoMath.formatDistanceAr(distFromPrev)} بعد «${node.name}» و ${GeoMath.formatDistanceAr(distToNext)} قبل «${nextNode.name}»."
                )
            }

            remaining -= segOptical
            cumGround += segGround
        }

        // Unreachable fallback
        val last = ordered.last()
        return OtdrCalculationResult(
            status = OtdrResultStatus.BEYOND_END,
            location = last.location,
            measuredOpticalMeters = measuredOpticalMeters,
            correctedOpticalMeters = correctedOptical,
            netOpticalMetersAfterLaunch = netOptical,
            totalRouteGroundMeters = metrics.totalGroundMeters,
            totalRouteOpticalMeters = metrics.totalOpticalMeters,
            totalRouteSlackMeters = metrics.totalSlackMeters,
            cumulativeGroundMetersToFault = metrics.totalGroundMeters,
            cumulativeSlackMetersToFault = metrics.totalSlackMeters,
            previousNode = last,
            nextNode = null,
            distanceFromPreviousNodeGroundMeters = 0.0,
            distanceToNextNodeGroundMeters = 0.0,
            segmentIndexInOrderedPath = nodes.lastIndex - 1,
            segmentFraction = 1.0,
            overflowMeters = remaining,
            messageAr = "قراءة OTDR تتجاوز طول المسار المسجّل."
        )
    }
}
