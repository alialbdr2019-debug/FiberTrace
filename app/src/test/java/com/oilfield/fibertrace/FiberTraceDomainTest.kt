package com.oilfield.fibertrace

import com.oilfield.fibertrace.data.db.CableRouteEntity
import com.oilfield.fibertrace.data.db.FaultCause
import com.oilfield.fibertrace.data.db.FaultReportEntity
import com.oilfield.fibertrace.data.db.FaultStatus
import com.oilfield.fibertrace.data.db.NodeType
import com.oilfield.fibertrace.data.db.RouteNodeEntity
import com.oilfield.fibertrace.data.export.ExportFormatters
import com.oilfield.fibertrace.domain.*
import org.junit.Assert.*
import org.junit.Test

class FiberTraceDomainTest {

    @Test
    fun haversineDistance_knownPoints_isAccurate() {
        // ~1 degree latitude is ~111.195 km
        val a = LatLng(30.0, 47.0)
        val b = LatLng(31.0, 47.0)
        val dist = GeoMath.haversineMeters(a, b)
        assertEquals(111_195.0, dist, 50.0)
    }

    @Test
    fun bearingAndCardinalDirection_eastIs90() {
        val a = LatLng(30.5, 47.5)
        val b = LatLng(30.5, 47.6)
        val bearing = GeoMath.bearingDegrees(a, b)
        assertEquals(90.0, bearing, 1.0)
        assertTrue(GeoMath.cardinalDirectionAr(bearing).contains("شرق"))
    }

    @Test
    fun dmsConversion_roundTripsCleanly() {
        val orig = 30.508542
        val dms = GeoMath.toDms(orig, isLatitude = true)
        val back = GeoMath.fromDms(dms.degrees, dms.minutes, dms.seconds, dms.hemisphere)
        assertEquals(orig, back, 1e-4)
    }

    @Test
    fun parseDoubleFlexible_handlesArabicDigitsAndCommas() {
        assertEquals(2.345, GeoMath.parseDoubleFlexible("٢٫٣٤٥")!!, 1e-6)
        assertEquals(12.5, GeoMath.parseDoubleFlexible("12,5")!!, 1e-6)
    }

    @Test
    fun otdrLocator_accountsForHelixAndSlackLoop() {
        val start = OtdrNode(1, "ODF-1", "محطة", 30.5000, 47.7000, slackMeters = 0.0)
        // Roughly 1000m north
        val mid = OtdrNode(2, "JC-01", "مفصل", 30.508993, 47.7000, slackMeters = 50.0)
        // Roughly 2000m north
        val end = OtdrNode(3, "ODF-2", "محطة", 30.517986, 47.7000, slackMeters = 0.0)
        val nodes = listOf(start, mid, end)

        // Segment 1 ground ~1000m, helix 1.0 -> optical 1000m, then 50m slack inside JC-01
        val insideSlack = OtdrCalculator.locateFault(
            nodes = nodes,
            measuredOpticalMeters = 1025.0,
            helixFactor = 1.0
        )
        assertEquals(OtdrResultStatus.INSIDE_SLACK_NODE, insideSlack.status)
        assertEquals("JC-01", insideSlack.previousNode?.name)
        assertEquals(mid.latitude, insideSlack.location!!.latitude, 1e-5)

        // 1150m optical = 1000m seg1 + 50m slack + 100m into seg2
        val afterSlack = OtdrCalculator.locateFault(
            nodes = nodes,
            measuredOpticalMeters = 1150.0,
            helixFactor = 1.0
        )
        assertEquals(OtdrResultStatus.ON_SEGMENT, afterSlack.status)
        assertEquals("JC-01", afterSlack.previousNode?.name)
        assertEquals("ODF-2", afterSlack.nextNode?.name)
        assertEquals(100.0, afterSlack.distanceFromPreviousNodeGroundMeters, 2.0)
    }

    @Test
    fun otdrLocator_reverseDirectionAndLaunchCableAndIor() {
        val a = OtdrNode(1, "A", "محطة", 30.5000, 47.7000, slackMeters = 0.0)
        val b = OtdrNode(2, "B", "محطة", 30.508993, 47.7000, slackMeters = 0.0)
        // ~1000m between A and B. Launch cable 200m, measured 700m -> net 500m from B
        val res = OtdrCalculator.locateFault(
            nodes = listOf(a, b),
            measuredOpticalMeters = 700.0,
            helixFactor = 1.0,
            reverseDirection = true,
            launchCableMeters = 200.0,
            iorUsed = 1.4682,
            iorCable = 1.4682
        )
        assertEquals(OtdrResultStatus.ON_SEGMENT, res.status)
        assertEquals("B", res.previousNode?.name)
        assertEquals(500.0, res.distanceFromPreviousNodeGroundMeters, 3.0)
    }

    @Test
    fun otdrLocator_beyondEndAndInsufficientNodes() {
        val a = OtdrNode(1, "A", "محطة", 30.5000, 47.7000)
        assertEquals(
            OtdrResultStatus.INSUFFICIENT_NODES,
            OtdrCalculator.locateFault(listOf(a), 100.0).status
        )
        val b = OtdrNode(2, "B", "محطة", 30.5010, 47.7000)
        val beyond = OtdrCalculator.locateFault(listOf(a, b), 5000.0, helixFactor = 1.0)
        assertEquals(OtdrResultStatus.BEYOND_END, beyond.status)
        assertTrue(beyond.overflowMeters > 4000.0)
    }

    @Test
    fun fiberColorCode_tia598c_verifiedPositions() {
        val c1 = FiberColorCode.lookup(1, 48)!!
        assertEquals("Blue", c1.tubeColor.nameEn)
        assertEquals("Blue", c1.fiberColor.nameEn)

        val c13 = FiberColorCode.lookup(13, 48)!!
        assertEquals(2, c13.tubeNumber)
        assertEquals("Orange", c13.tubeColor.nameEn)
        assertEquals("Blue", c13.fiberColor.nameEn)

        val c37 = FiberColorCode.lookup(37, 96)!!
        assertEquals(4, c37.tubeNumber)
        assertEquals("Brown", c37.tubeColor.nameEn)
        assertEquals("Blue", c37.fiberColor.nameEn)

        val c288 = FiberColorCode.lookup(288, 288)!!
        assertTrue(c288.hasBinderGroup)
        assertEquals(2, c288.binderGroupNumber)
        assertEquals("Aqua", c288.fiberColor.nameEn)

        assertNull(FiberColorCode.lookup(49, 48))
    }

    @Test
    fun opticalBudget_passMarginalFail() {
        val pass = OpticalBudgetCalculator.calculate(
            OpticalBudgetInput(
                distanceKm = 10.0,
                attenuationDbPerKm = 0.22,
                spliceCount = 5,
                lossPerSpliceDb = 0.1,
                connectorCount = 2,
                lossPerConnectorDb = 0.5,
                txPowerDbm = -3.0,
                rxSensitivityDbm = -24.0,
                safetyMarginDb = 3.0
            )
        )
        assertEquals(3.7, pass.totalLossDb, 1e-6)
        assertEquals(LinkStatus.PASS, pass.status)

        val fail = OpticalBudgetCalculator.calculate(
            OpticalBudgetInput(
                distanceKm = 100.0,
                attenuationDbPerKm = 0.35,
                spliceCount = 10,
                lossPerSpliceDb = 0.2,
                connectorCount = 4,
                lossPerConnectorDb = 0.5,
                txPowerDbm = -5.0,
                rxSensitivityDbm = -20.0,
                safetyMarginDb = 3.0
            )
        )
        assertEquals(LinkStatus.FAIL, fail.status)
    }

    @Test
    fun kmlAndCsvFormatters_produceValidOutput() {
        val route = CableRouteEntity(id = 1, name = "خط <الرميلة> الرئيسي", coreCount = 48)
        val nodes = listOf(
            RouteNodeEntity(1, 1, 0, "ODF-1", NodeType.STATION_ODF.name, 30.5, 47.7),
            RouteNodeEntity(2, 1, 1, "JC-1", NodeType.JOINT_CLOSURE.name, 30.51, 47.71, slackMeters = 20.0)
        )
        val fault = FaultReportEntity(
            id = 1,
            ticketNumber = "FT-101",
            title = "قطع كابل, بئر 7",
            routeNameSnapshot = route.name,
            status = FaultStatus.OPEN.name,
            cause = FaultCause.EXCAVATION.name,
            latitude = 30.505,
            longitude = 47.705
        )
        val kml = ExportFormatters.buildKml("Test", listOf(route to nodes), listOf(fault))
        assertTrue(kml.contains("<LineString>"))
        assertTrue(kml.contains("&lt;الرميلة&gt;"))
        assertTrue(kml.contains("47.7050000,30.5050000,0"))

        val csv = ExportFormatters.buildFaultsCsv(listOf(fault))
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"قطع كابل, بئر 7\""))
    }
}
