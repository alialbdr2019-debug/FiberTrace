package com.oilfield.fibertrace.domain

enum class LinkStatus(val labelAr: String) {
    PASS("ناجح — إشارة ممتازة"),
    MARGINAL("مقبول بحذر — هامش ضعيف"),
    FAIL("فاشل — فقد الإشارة أعلى من المسموح")
}

data class OpticalBudgetInput(
    val distanceKm: Double,
    val attenuationDbPerKm: Double,
    val spliceCount: Int,
    val lossPerSpliceDb: Double,
    val connectorCount: Int,
    val lossPerConnectorDb: Double,
    val txPowerDbm: Double,
    val rxSensitivityDbm: Double,
    val safetyMarginDb: Double = 3.0
)

data class OpticalBudgetResult(
    val fiberLossDb: Double,
    val spliceLossDb: Double,
    val connectorLossDb: Double,
    val totalLossDb: Double,
    val powerBudgetDb: Double,
    val expectedRxDbm: Double,
    val excessMarginDb: Double,
    val status: LinkStatus
)

object OpticalBudgetCalculator {
    const val ATTENUATION_1310_NM = 0.35
    const val ATTENUATION_1550_NM = 0.22
    const val ATTENUATION_1625_NM = 0.25

    fun calculate(input: OpticalBudgetInput): OpticalBudgetResult {
        val fiberLoss = input.distanceKm.coerceAtLeast(0.0) * input.attenuationDbPerKm.coerceAtLeast(0.0)
        val spliceLoss = input.spliceCount.coerceAtLeast(0) * input.lossPerSpliceDb.coerceAtLeast(0.0)
        val connectorLoss = input.connectorCount.coerceAtLeast(0) * input.lossPerConnectorDb.coerceAtLeast(0.0)
        val totalLoss = fiberLoss + spliceLoss + connectorLoss
        val powerBudget = input.txPowerDbm - input.rxSensitivityDbm
        val expectedRx = input.txPowerDbm - totalLoss
        val excessMargin = powerBudget - totalLoss - input.safetyMarginDb.coerceAtLeast(0.0)

        val status = when {
            excessMargin >= 0.0 -> LinkStatus.PASS
            (powerBudget - totalLoss) >= 0.0 -> LinkStatus.MARGINAL
            else -> LinkStatus.FAIL
        }

        return OpticalBudgetResult(
            fiberLossDb = fiberLoss,
            spliceLossDb = spliceLoss,
            connectorLossDb = connectorLoss,
            totalLossDb = totalLoss,
            powerBudgetDb = powerBudget,
            expectedRxDbm = expectedRx,
            excessMarginDb = excessMargin,
            status = status
        )
    }

    /**
     * Corrects an OTDR distance reading when the instrument used a different IOR than the cable spec.
     * Formula: d_true = d_measured * (IOR_used / IOR_actual)
     */
    fun correctDistanceForIor(
        measuredMeters: Double,
        iorUsed: Double,
        iorActual: Double
    ): Double {
        if (iorActual <= 0.0 || iorUsed <= 0.0) return measuredMeters
        return measuredMeters * (iorUsed / iorActual)
    }

    /**
     * Estimates total optical cable length from physical trench distance, helix factor, and slack loops.
     */
    fun groundToOpticalMeters(
        groundMeters: Double,
        helixFactor: Double,
        totalSlackMeters: Double
    ): Double {
        return groundMeters.coerceAtLeast(0.0) * helixFactor.coerceAtLeast(1.0) +
            totalSlackMeters.coerceAtLeast(0.0)
    }

    /**
     * Estimates physical trench distance from optical OTDR length, helix factor, and slack loops.
     */
    fun opticalToGroundMeters(
        opticalMeters: Double,
        helixFactor: Double,
        totalSlackMeters: Double
    ): Double {
        val safeHelix = helixFactor.coerceAtLeast(1.0)
        return ((opticalMeters - totalSlackMeters.coerceAtLeast(0.0)) / safeHelix).coerceAtLeast(0.0)
    }
}
