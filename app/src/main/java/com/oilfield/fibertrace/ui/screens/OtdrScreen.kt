package com.oilfield.fibertrace.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.oilfield.fibertrace.data.db.CableRouteEntity
import com.oilfield.fibertrace.data.export.ShareHelper
import com.oilfield.fibertrace.domain.*
import com.oilfield.fibertrace.ui.MainViewModel
import com.oilfield.fibertrace.ui.components.*
import com.oilfield.fibertrace.ui.theme.*
import java.util.Locale

@Composable
fun OtdrScreen(
    viewModel: MainViewModel,
    onRequestLocationPermission: () -> Unit,
    onNavigateToRoutes: () -> Unit,
    onCreateFaultFromResult: () -> Unit
) {
    val context = LocalContext.current
    val routes by viewModel.routes.collectAsState()
    val nodesByRoute by viewModel.nodesByRoute.collectAsState()
    val selectedRouteId by viewModel.selectedOtdrRouteId.collectAsState()
    val otdrResult by viewModel.otdrResult.collectAsState()
    val gpsFix by viewModel.currentGpsFix.collectAsState()
    val hasPermission by viewModel.hasLocationPermission.collectAsState()

    val activeRoute: CableRouteEntity? = remember(routes, selectedRouteId) {
        routes.firstOrNull { it.id == selectedRouteId } ?: routes.firstOrNull()
    }
    val activeNodes = remember(activeRoute, nodesByRoute) {
        activeRoute?.let { nodesByRoute[it.id] }.orEmpty()
    }

    var distanceText by remember { mutableStateOf("") }
    var useKm by remember { mutableStateOf(true) }
    var reverseDirection by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var launchCableText by remember { mutableStateOf("0") }
    var helixText by remember(activeRoute?.id) {
        mutableStateOf(activeRoute?.helixFactor?.toString() ?: "1.015")
    }
    var iorUsedText by remember(activeRoute?.id) {
        mutableStateOf(activeRoute?.ior1550?.toString() ?: "1.4682")
    }
    var iorCableText by remember(activeRoute?.id) {
        mutableStateOf(activeRoute?.ior1550?.toString() ?: "1.4682")
    }
    var inputError by remember { mutableStateOf<String?>(null) }

    val routeMetrics = remember(activeNodes, activeRoute) {
        OtdrCalculator.computeRouteMetrics(
            activeNodes.map {
                OtdrNode(it.id, it.name, it.nodeTypeEnum.labelAr, it.latitude, it.longitude, it.slackMeters)
            },
            activeRoute?.helixFactor ?: 1.015
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HeaderBanner(
            title = "تحديد موقع القطع (OTDR)",
            subtitle = "تحويل قراءة الجهاز إلى إحداثيات GPS دقيقة أوفلاين"
        ) {
            if (!hasPermission) {
                IconButton(onClick = onRequestLocationPermission) {
                    Icon(Icons.Default.LocationOff, contentDescription = "تفعيل GPS", tint = SafetyAmber)
                }
            } else {
                Icon(
                    imageVector = Icons.Default.GpsFixed,
                    contentDescription = "GPS جاهز",
                    tint = if (gpsFix != null) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (routes.isEmpty()) {
                SectionCard {
                    EmptyStateBox(
                        icon = Icons.Default.Route,
                        title = "لا توجد مسارات كابلات مسجّلة بعد",
                        subtitle = "ابدأ بإضافة مسار الكابل الضوئي وإدخال إحداثياته يدوياً أو بتتبع GPS بالموقع لتحديد أي قطع فور حدوثه.",
                        actionLabel = "إضافة أول مسار",
                        onAction = onNavigateToRoutes
                    )
                }
            } else {

            // Route picker + metrics
            SectionCard {
                Text(
                    text = "1. اختر المسار",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                SimpleDropdownField(
                    label = "مسار الكابل الضوئي",
                    items = routes,
                    selectedItem = activeRoute,
                    itemLabel = { "${it.name} (${it.coreCount} Core)" },
                    onItemSelected = { r ->
                        viewModel.selectOtdrRoute(r.id)
                        viewModel.updateOtdrResult(null)
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricChip("النقاط", "${activeNodes.size}", NavyPrimary, Modifier.weight(1f))
                    MetricChip("الطول الأرضي", GeoMath.formatDistanceAr(routeMetrics.totalGroundMeters), SignalTeal, Modifier.weight(1f))
                    MetricChip("الاحتياطي", GeoMath.formatDistanceAr(routeMetrics.totalSlackMeters), SafetyAmber, Modifier.weight(1f))
                    MetricChip("الضوئي الكلي", GeoMath.formatDistanceAr(routeMetrics.totalOpticalMeters), NavyPrimary, Modifier.weight(1f))
                }
                if (activeNodes.size < 2) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "تنبيه: هذا المسار يحتوي أقل من نقطتين. أضف نقاطه من تبويب «المسارات».",
                        style = MaterialTheme.typography.bodySmall,
                        color = FaultRed
                    )
                }
            }

            // OTDR reading input card
            SectionCard {
                Text(
                    text = "2. قراءة جهاز OTDR",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = distanceText,
                        onValueChange = {
                            distanceText = it
                            inputError = null
                        },
                        label = { Text(if (useKm) "المسافة (كم)" else "المسافة (متر)") },
                        placeholder = { Text(if (useKm) "مثال: 2.345" else "مثال: 2345") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = useKm,
                            onClick = { useKm = true },
                            label = { Text("كم") }
                        )
                        FilterChip(
                            selected = !useKm,
                            onClick = { useKm = false },
                            label = { Text("متر") }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                // Direction selector
                val startName = activeNodes.firstOrNull()?.name ?: "البداية"
                val endName = activeNodes.lastOrNull()?.name ?: "النهاية"
                Text(
                    text = "اتجاه القياس:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !reverseDirection,
                        onClick = { reverseDirection = false },
                        label = { Text("من $startName", maxLines = 1) },
                        leadingIcon = if (!reverseDirection) {
                            { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = reverseDirection,
                        onClick = { reverseDirection = true },
                        label = { Text("من $endName", maxLines = 1) },
                        leadingIcon = if (reverseDirection) {
                            { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = { showAdvanced = !showAdvanced },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Icon(
                        imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("إعدادات متقدمة (Helix / كابل الإطلاق / IOR)")
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = helixText,
                                onValueChange = { helixText = it },
                                label = { Text("معامل اللف Helix") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = launchCableText,
                                onValueChange = { launchCableText = it },
                                label = { Text("كابل الإطلاق (م)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = iorUsedText,
                                onValueChange = { iorUsedText = it },
                                label = { Text("IOR بالجهاز") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = iorCableText,
                                onValueChange = { iorCableText = it },
                                label = { Text("IOR الفعلي للكابل") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (inputError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(inputError!!, color = FaultRed, style = MaterialTheme.typography.bodySmall)
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val route = activeRoute ?: return@Button
                        val rawVal = GeoMath.parseDoubleFlexible(distanceText)
                        if (rawVal == null || rawVal < 0.0) {
                            inputError = "يرجى إدخال مسافة صحيحة أكبر من أو تساوي صفر"
                            return@Button
                        }
                        val opticalMeters = if (useKm) rawVal * 1000.0 else rawVal
                        val helix = GeoMath.parseDoubleFlexible(helixText) ?: route.helixFactor
                        val launch = GeoMath.parseDoubleFlexible(launchCableText) ?: 0.0
                        val iorUsed = GeoMath.parseDoubleFlexible(iorUsedText) ?: route.ior1550
                        val iorCable = GeoMath.parseDoubleFlexible(iorCableText) ?: route.ior1550

                        val calc = OtdrCalculator.locateFault(
                            nodes = activeNodes.map {
                                OtdrNode(it.id, it.name, it.nodeTypeEnum.labelAr, it.latitude, it.longitude, it.slackMeters)
                            },
                            measuredOpticalMeters = opticalMeters,
                            helixFactor = helix,
                            reverseDirection = reverseDirection,
                            launchCableMeters = launch,
                            iorUsed = iorUsed,
                            iorCable = iorCable
                        )
                        viewModel.updateOtdrResult(calc)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SafetyAmber)
                ) {
                    Icon(Icons.Default.MyLocation, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("تحديد موقع القطع على الخريطة", fontWeight = FontWeight.Bold)
                }
            }

            // Calculation result card
            otdrResult?.let { res ->
                val badgeColor = when (res.status) {
                    OtdrResultStatus.ON_SEGMENT -> FaultRed
                    OtdrResultStatus.INSIDE_SLACK_NODE -> SafetyAmber
                    OtdrResultStatus.BEFORE_START, OtdrResultStatus.BEYOND_END -> WarningGold
                    OtdrResultStatus.INSUFFICIENT_NODES -> SlateText
                }

                SectionCard(containerColor = badgeColor.copy(alpha = 0.05f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "نتيجة تحديد القطع",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                        StatusBadge(
                            text = when (res.status) {
                                OtdrResultStatus.ON_SEGMENT -> "على المسار"
                                OtdrResultStatus.INSIDE_SLACK_NODE -> "داخل الاحتياطي"
                                OtdrResultStatus.BEYOND_END -> "خارج طول المسار"
                                OtdrResultStatus.BEFORE_START -> "قبل البداية"
                                OtdrResultStatus.INSUFFICIENT_NODES -> "بيانات ناقصة"
                            },
                            color = badgeColor
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = res.messageAr,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    res.location?.let { loc ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "إحداثيات GPS المتوقعة للقطع",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = GeoMath.formatLatLng(loc, 6),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NavyPrimary
                                )
                                Text(
                                    text = "${GeoMath.toDms(loc.latitude, true).format()}  |  ${GeoMath.toDms(loc.longitude, false).format()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Distance & bearing from technician's current GPS
                        gpsFix?.let { fix ->
                            val distFromMe = GeoMath.haversineMeters(fix.latLng, loc)
                            val bearing = GeoMath.bearingDegrees(fix.latLng, loc)
                            val dir = GeoMath.cardinalDirectionAr(bearing)
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SignalTeal.copy(alpha = 0.1f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Explore, null, tint = SignalTeal)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "من موقعك الحالي: ${GeoMath.formatDistanceAr(distFromMe)} باتجاه $dir (${String.format(Locale.US, "%.0f°", bearing)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = SignalTeal
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricChip("المسافة الأرضية", GeoMath.formatDistanceAr(res.cumulativeGroundMetersToFault), NavyPrimary, Modifier.weight(1f))
                            MetricChip("الاحتياطي المحتسب", GeoMath.formatDistanceAr(res.cumulativeSlackMetersToFault), SafetyAmber, Modifier.weight(1f))
                            MetricChip("OTDR المصححة", GeoMath.formatDistanceAr(res.netOpticalMetersAfterLaunch), SignalTeal, Modifier.weight(1f))
                        }

                        // Offline mini map preview
                        Spacer(Modifier.height(12.dp))
                        if (activeRoute != null) {
                            OfflineMapCanvas(
                                routes = listOf(MapRouteLayer(activeRoute, activeNodes, SignalTeal)),
                                otdrPoint = loc,
                                otdrLabel = "القطع المتوقع",
                                userLocation = gpsFix?.latLng,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(230.dp)
                            )
                        }

                        // Quick actions
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    ShareHelper.copyToClipboard(context, "OTDR GPS", GeoMath.formatLatLng(loc), "تم نسخ الإحداثيات")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("نسخ")
                            }
                            OutlinedButton(
                                onClick = {
                                    ShareHelper.openInExternalMap(context, loc, "موقع القطع - ${activeRoute?.name ?: ""}")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Navigation, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("توجيه")
                            }
                            OutlinedButton(
                                onClick = {
                                    val msg = buildString {
                                        appendLine("تحديد قطع كابل ضوئي — تطبيق مسار الألياف")
                                        appendLine("المسار: ${activeRoute?.name ?: ""}")
                                        appendLine("قراءة OTDR: ${GeoMath.formatDistanceAr(res.measuredOpticalMeters)}")
                                        appendLine("النتيجة: ${res.messageAr}")
                                        appendLine("الإحداثيات: ${GeoMath.formatLatLng(loc)}")
                                    }
                                    ShareHelper.shareText(context, msg, "مشاركة موقع القطع")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة")
                            }
                        }

                        if (activeRoute != null) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    viewModel.prepareFaultFromOtdr(activeRoute, res, reverseDirection)
                                    onCreateFaultFromResult()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = FaultRed)
                            ) {
                                Icon(Icons.Default.ReportProblem, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("تسجيل بلاغ عطل من هذه النقطة", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
