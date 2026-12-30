package com.oilfield.fibertrace.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.oilfield.fibertrace.domain.*
import com.oilfield.fibertrace.ui.MainViewModel
import com.oilfield.fibertrace.ui.components.*
import com.oilfield.fibertrace.ui.theme.*
import java.util.Locale

private enum class ToolkitTab(val labelAr: String) {
    COLOR_CODE("ألوان الألياف"),
    LINK_BUDGET("فقد الإشارة"),
    SLACK_IOR("الاحتياطي و IOR"),
    COORDS("الإحداثيات"),
    BACKUP("النسخ الاحتياطي")
}

@Composable
fun ToolsScreen(viewModel: MainViewModel) {
    var activeTab by remember { mutableStateOf(ToolkitTab.COLOR_CODE) }

    Column(modifier = Modifier.fillMaxSize()) {
        HeaderBanner(
            title = "الأدوات الهندسية السريعة",
            subtitle = "مرجع فني وحاسبات ميدانية تعمل بدون إنترنت"
        )

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ToolkitTab.entries) { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.labelAr, fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Normal) }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                ToolkitTab.COLOR_CODE -> FiberColorCodeTool()
                ToolkitTab.LINK_BUDGET -> LinkBudgetTool()
                ToolkitTab.SLACK_IOR -> SlackAndIorTool()
                ToolkitTab.COORDS -> CoordinateConverterTool(viewModel)
                ToolkitTab.BACKUP -> BackupRestoreTool(viewModel)
            }
        }
    }
}

@Composable
private fun FiberColorCodeTool() {
    var cableSize by remember { mutableIntStateOf(48) }
    var coreText by remember { mutableStateOf("1") }

    val coreNumber = coreText.toIntOrNull()
    val result = coreNumber?.let { FiberColorCode.lookup(it, cableSize) }

    SectionCard {
        Text(
            text = "ترميز ألوان الألياف القياسي (TIA-598-C)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Text("سعة الكابل (عدد الشعيرات):", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(FiberColorCode.supportedCounts) { count ->
                FilterChip(
                    selected = cableSize == count,
                    onClick = { cableSize = count },
                    label = { Text("$count") }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = coreText,
            onValueChange = { if (it.length <= 3) coreText = it.filter { ch -> ch.isDigit() } },
            label = { Text("رقم الشعيرة (1 إلى $cableSize)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))
        if (result != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "الشعيرة رقم ${result.coreNumber} من أصل ${result.cableSize}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (result.hasBinderGroup && result.binderColor != null) {
                        ColorSwatchRow(
                            title = "مجموعة الربط (Binder #${result.binderGroupNumber})",
                            color = result.binderColor
                        )
                    }
                    ColorSwatchRow(
                        title = "لون الأنبوب (Buffer Tube #${result.tubeNumber})",
                        color = result.tubeColor
                    )
                    ColorSwatchRow(
                        title = "لون الشعيرة (Fiber #${result.fiberInTube})",
                        color = result.fiberColor
                    )
                }
            }
        } else {
            Text(
                text = "أدخل رقم شعيرة بين 1 و $cableSize",
                color = FaultRed,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    SectionCard {
        Text(
            text = "جدول الألوان القياسي (1 - 12)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        FiberColorCode.colors.forEach { c ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${c.position}",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(26.dp)
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(c.hexColor))
                        .border(1.dp, Color(0xFF94A3B8), CircleShape)
                )
                Spacer(Modifier.width(10.dp))
                Text(c.nameAr, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(c.nameEn, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(title: String, color: FiberColor) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(color.hexColor))
                .border(1.5.dp, Color(0xFF64748B), RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = "${color.nameAr} (${color.nameEn})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LinkBudgetTool() {
    var distanceKm by remember { mutableStateOf("5") }
    var atten by remember { mutableStateOf("0.22") }
    var wavelength by remember { mutableIntStateOf(1550) }
    var splices by remember { mutableStateOf("4") }
    var spliceLoss by remember { mutableStateOf("0.1") }
    var connectors by remember { mutableStateOf("2") }
    var connectorLoss by remember { mutableStateOf("0.5") }
    var txPower by remember { mutableStateOf("-3") }
    var rxSens by remember { mutableStateOf("-24") }
    var margin by remember { mutableStateOf("3") }

    val result = remember(distanceKm, atten, splices, spliceLoss, connectors, connectorLoss, txPower, rxSens, margin) {
        OpticalBudgetCalculator.calculate(
            OpticalBudgetInput(
                distanceKm = GeoMath.parseDoubleFlexible(distanceKm) ?: 0.0,
                attenuationDbPerKm = GeoMath.parseDoubleFlexible(atten) ?: 0.22,
                spliceCount = splices.toIntOrNull() ?: 0,
                lossPerSpliceDb = GeoMath.parseDoubleFlexible(spliceLoss) ?: 0.1,
                connectorCount = connectors.toIntOrNull() ?: 0,
                lossPerConnectorDb = GeoMath.parseDoubleFlexible(connectorLoss) ?: 0.5,
                txPowerDbm = GeoMath.parseDoubleFlexible(txPower) ?: -3.0,
                rxSensitivityDbm = GeoMath.parseDoubleFlexible(rxSens) ?: -24.0,
                safetyMarginDb = GeoMath.parseDoubleFlexible(margin) ?: 3.0
            )
        )
    }

    SectionCard {
        Text(
            text = "حاسبة ميزانية القدرة الضوئية (Optical Link Budget)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                1310 to OpticalBudgetCalculator.ATTENUATION_1310_NM,
                1550 to OpticalBudgetCalculator.ATTENUATION_1550_NM,
                1625 to OpticalBudgetCalculator.ATTENUATION_1625_NM
            ).forEach { (wl, defaultAtt) ->
                FilterChip(
                    selected = wavelength == wl,
                    onClick = {
                        wavelength = wl
                        atten = defaultAtt.toString()
                    },
                    label = { Text("$wl nm") }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecimalField("المسافة (كم)", distanceKm, { distanceKm = it }, Modifier.weight(1f))
            DecimalField("فقد الكابل (dB/km)", atten, { atten = it }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecimalField("عدد اللحامات", splices, { splices = it }, Modifier.weight(1f), integer = true)
            DecimalField("فقد اللحام (dB)", spliceLoss, { spliceLoss = it }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecimalField("عدد الوصلات (Conn.)", connectors, { connectors = it }, Modifier.weight(1f), integer = true)
            DecimalField("فقد الوصلة (dB)", connectorLoss, { connectorLoss = it }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecimalField("قدرة الإرسال Tx (dBm)", txPower, { txPower = it }, Modifier.weight(1f))
            DecimalField("حساسية الاستقبال Rx", rxSens, { rxSens = it }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        DecimalField("هامش الأمان المطلوب (dB)", margin, { margin = it }, Modifier.fillMaxWidth())

        Spacer(Modifier.height(12.dp))
        val statusColor = when (result.status) {
            LinkStatus.PASS -> HealthyGreen
            LinkStatus.MARGINAL -> SafetyAmber
            LinkStatus.FAIL -> FaultRed
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = statusColor.copy(alpha = 0.1f),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = result.status.labelAr,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricChip("إجمالي الفقد", String.format(Locale.US, "%.2f dB", result.totalLossDb), statusColor, Modifier.weight(1f))
                    MetricChip("Rx المتوقعة", String.format(Locale.US, "%.2f dBm", result.expectedRxDbm), NavyPrimary, Modifier.weight(1f))
                    MetricChip("الهامش الفائض", String.format(Locale.US, "%+.2f dB", result.excessMarginDb), statusColor, Modifier.weight(1f))
                }
                Text(
                    text = String.format(
                        Locale.US,
                        "تفصيل الفقد: كابل %.2f dB  |  لحامات %.2f dB  |  وصلات %.2f dB",
                        result.fiberLossDb,
                        result.spliceLossDb,
                        result.connectorLossDb
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SlackAndIorTool() {
    var groundM by remember { mutableStateOf("1000") }
    var helix by remember { mutableStateOf("1.015") }
    var slackM by remember { mutableStateOf("60") }

    val estimatedOptical = remember(groundM, helix, slackM) {
        OpticalBudgetCalculator.groundToOpticalMeters(
            GeoMath.parseDoubleFlexible(groundM) ?: 0.0,
            GeoMath.parseDoubleFlexible(helix) ?: 1.015,
            GeoMath.parseDoubleFlexible(slackM) ?: 0.0
        )
    }

    var otdrReading by remember { mutableStateOf("2500") }
    var iorUsed by remember { mutableStateOf("1.4677") }
    var iorActual by remember { mutableStateOf("1.4682") }
    val corrected = remember(otdrReading, iorUsed, iorActual) {
        OpticalBudgetCalculator.correctDistanceForIor(
            GeoMath.parseDoubleFlexible(otdrReading) ?: 0.0,
            GeoMath.parseDoubleFlexible(iorUsed) ?: 1.4677,
            GeoMath.parseDoubleFlexible(iorActual) ?: 1.4682
        )
    }

    SectionCard {
        Text(
            text = "حساب طول الكابل الضوئي مع الاحتياطي واللف",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecimalField("المسافة الأرضية (م)", groundM, { groundM = it }, Modifier.weight(1f))
            DecimalField("معامل اللف Helix", helix, { helix = it }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        DecimalField("مجموع الاحتياطيات Slack (م)", slackM, { slackM = it }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        MetricChip(
            label = "الطول الضوئي المتوقع على جهاز OTDR",
            value = GeoMath.formatDistanceAr(estimatedOptical),
            accentColor = SignalTeal,
            modifier = Modifier.fillMaxWidth()
        )
    }

    SectionCard {
        Text(
            text = "تصحيح قراءة OTDR حسب معامل الانكسار (IOR)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "إذا كان الفني قد قاس الكابل بإعداد IOR مختلف عن مواصفات الكابل الفعلية، تحسب هذه الأداة المسافة الصحيحة.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        DecimalField("قراءة OTDR المقاسة (م)", otdrReading, { otdrReading = it }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecimalField("IOR المستخدم بالجهاز", iorUsed, { iorUsed = it }, Modifier.weight(1f))
            DecimalField("IOR الفعلي للكابل", iorActual, { iorActual = it }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        val diff = corrected - (GeoMath.parseDoubleFlexible(otdrReading) ?: 0.0)
        MetricChip(
            label = "المسافة المصحّحة (الفرق: ${String.format(Locale.US, "%+.2f م", diff)})",
            value = GeoMath.formatDistanceAr(corrected),
            accentColor = SafetyAmber,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CoordinateConverterTool(viewModel: MainViewModel) {
    val gpsFix by viewModel.currentGpsFix.collectAsState()
    var lat1 by remember { mutableStateOf("") }
    var lng1 by remember { mutableStateOf("") }
    var lat2 by remember { mutableStateOf("") }
    var lng2 by remember { mutableStateOf("") }

    val p1 = remember(lat1, lng1) {
        val la = GeoMath.parseDoubleFlexible(lat1)
        val lo = GeoMath.parseDoubleFlexible(lng1)
        if (la != null && lo != null) LatLng(la, lo).takeIf { it.isValid() } else null
    }
    val p2 = remember(lat2, lng2) {
        val la = GeoMath.parseDoubleFlexible(lat2)
        val lo = GeoMath.parseDoubleFlexible(lng2)
        if (la != null && lo != null) LatLng(la, lo).takeIf { it.isValid() } else null
    }

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "تحويل الإحداثيات وحساب المسافة والاتجاه",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            if (gpsFix != null) {
                TextButton(onClick = {
                    lat1 = String.format(Locale.US, "%.6f", gpsFix!!.latitude)
                    lng1 = String.format(Locale.US, "%.6f", gpsFix!!.longitude)
                }) {
                    Text("موقعي")
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecimalField("خط العرض 1 (Lat)", lat1, { lat1 = it }, Modifier.weight(1f))
            DecimalField("خط الطول 1 (Lng)", lng1, { lng1 = it }, Modifier.weight(1f))
        }
        if (p1 != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "DMS: ${GeoMath.toDms(p1.latitude, true).format()}  |  ${GeoMath.toDms(p1.longitude, false).format()}",
                style = MaterialTheme.typography.bodySmall,
                color = SignalTeal,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DecimalField("خط العرض 2 (Lat)", lat2, { lat2 = it }, Modifier.weight(1f))
            DecimalField("خط الطول 2 (Lng)", lng2, { lng2 = it }, Modifier.weight(1f))
        }
        if (p1 != null && p2 != null) {
            val d = GeoMath.haversineMeters(p1, p2)
            val b = GeoMath.bearingDegrees(p1, p2)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricChip("المسافة المباشرة", GeoMath.formatDistanceAr(d), NavyPrimary, Modifier.weight(1f))
                MetricChip("الاتجاه (Azimuth)", "${String.format(Locale.US, "%.1f°", b)}\n${GeoMath.cardinalDirectionAr(b)}", SafetyAmber, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BackupRestoreTool(viewModel: MainViewModel) {
    val context = LocalContext.current
    val routes by viewModel.routes.collectAsState()
    val nodes by viewModel.allNodes.collectAsState()
    val faults by viewModel.faults.collectAsState()

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importJsonBackup(context, uri)
        }
    }

    SectionCard {
        Text(
            text = "ملخص البيانات المحفوظة محلياً",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricChip("المسارات", "${routes.size}", NavyPrimary, Modifier.weight(1f))
            MetricChip("النقاط والمفاصل", "${nodes.size}", SignalTeal, Modifier.weight(1f))
            MetricChip("بلاغات الأعطال", "${faults.size}", FaultRed, Modifier.weight(1f))
        }
    }

    SectionCard {
        Text(
            text = "المشاركة والنسخ الاحتياطي (أوفلاين)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "جميع البيانات محفوظة محلياً على الجهاز فقط. يمكنك تصدير نسخة JSON ومشاركتها مع باقي أعضاء الشعبة عبر واتساب أو تيليجرام أو بلوتوث، أو استيراد نسخة من جهاز آخر.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { viewModel.exportJsonBackup(context) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
        ) {
            Icon(Icons.Default.UploadFile, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("تصدير ومشاركة نسخة احتياطية (JSON)")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Download, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("استيراد نسخة احتياطية (JSON)")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { viewModel.exportAllKml(context) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Map, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("تصدير جميع المسارات والأعطال (KML)")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { viewModel.exportFaultsCsv(context) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.TableChart, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("تصدير سجل الأعطال (Excel / CSV)")
        }
    }
}

@Composable
private fun DecimalField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    integer: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1) },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal
        ),
        singleLine = true,
        modifier = modifier
    )
}
