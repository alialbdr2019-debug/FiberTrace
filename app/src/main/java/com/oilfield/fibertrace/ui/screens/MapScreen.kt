package com.oilfield.fibertrace.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oilfield.fibertrace.data.export.ShareHelper
import com.oilfield.fibertrace.domain.GeoMath
import com.oilfield.fibertrace.domain.LatLng
import com.oilfield.fibertrace.ui.MainViewModel
import com.oilfield.fibertrace.ui.components.*
import com.oilfield.fibertrace.ui.theme.*

private val routePalette = listOf(
    SignalTeal,
    NavyPrimary,
    Color(0xFF2563EB),
    Color(0xFF7C3AED),
    Color(0xFF059669),
    Color(0xFFB45309)
)

@Composable
fun MapScreen(
    viewModel: MainViewModel,
    onRequestLocationPermission: () -> Unit,
    onOpenRoute: (Long) -> Unit
) {
    val context = LocalContext.current
    val routes by viewModel.routes.collectAsState()
    val nodesByRoute by viewModel.nodesByRoute.collectAsState()
    val faults by viewModel.faults.collectAsState()
    val otdrResult by viewModel.otdrResult.collectAsState()
    val gpsFix by viewModel.currentGpsFix.collectAsState()
    val hasPermission by viewModel.hasLocationPermission.collectAsState()

    var filterRouteId by remember { mutableStateOf<Long?>(null) }
    var showNodes by remember { mutableStateOf(true) }
    var showFaults by remember { mutableStateOf(true) }
    var showLabels by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<MapSelection?>(null) }

    val layers = remember(routes, nodesByRoute, filterRouteId) {
        routes
            .filter { filterRouteId == null || it.id == filterRouteId }
            .mapIndexed { idx, r ->
                MapRouteLayer(
                    route = r,
                    nodes = nodesByRoute[r.id].orEmpty(),
                    color = routePalette[idx % routePalette.size]
                )
            }
    }

    val visibleFaults = remember(faults, filterRouteId) {
        faults.filter { filterRouteId == null || it.routeId == filterRouteId }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HeaderBanner(
            title = "خريطة المسارات أوفلاين",
            subtitle = "${routes.size} مسار  •  ${faults.count { it.statusEnum.name != "RESOLVED" }} عطل نشط"
        ) {
            if (!hasPermission) {
                IconButton(onClick = onRequestLocationPermission) {
                    Icon(Icons.Default.LocationOff, contentDescription = "تفعيل GPS", tint = SafetyAmber)
                }
            }
            IconButton(onClick = { viewModel.exportAllKml(context) }) {
                Icon(Icons.Default.Share, contentDescription = "تصدير KML", tint = Color.White)
            }
        }

        // Layer toggles & route filter bar
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = showNodes,
                    onClick = { showNodes = !showNodes },
                    label = { Text("النقاط") },
                    leadingIcon = { Icon(Icons.Default.Place, null, Modifier.size(16.dp)) }
                )
            }
            item {
                FilterChip(
                    selected = showFaults,
                    onClick = { showFaults = !showFaults },
                    label = { Text("الأعطال") },
                    leadingIcon = { Icon(Icons.Default.ReportProblem, null, Modifier.size(16.dp)) }
                )
            }
            item {
                FilterChip(
                    selected = showLabels,
                    onClick = { showLabels = !showLabels },
                    label = { Text("الأسماء") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null, Modifier.size(16.dp)) }
                )
            }
            item {
                FilterChip(
                    selected = filterRouteId == null,
                    onClick = { filterRouteId = null },
                    label = { Text("الكل") }
                )
            }
            items(routes, key = { it.id }) { route ->
                FilterChip(
                    selected = filterRouteId == route.id,
                    onClick = { filterRouteId = if (filterRouteId == route.id) null else route.id },
                    label = { Text(route.name) }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp)
        ) {
            OfflineMapCanvas(
                routes = layers,
                faults = visibleFaults,
                otdrPoint = otdrResult?.location,
                otdrLabel = "القطع (OTDR)",
                userLocation = gpsFix?.latLng,
                showNodes = showNodes,
                showLabels = showLabels,
                showFaults = showFaults,
                modifier = Modifier.fillMaxSize(),
                onSelect = { selected = it }
            )

            // Inspector card at bottom when an item is tapped
            selected?.let { sel ->
                SectionCard(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (sel) {
                            is MapSelection.NodeSelected -> {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${sel.node.nodeTypeEnum.shortCode}: ${sel.node.name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${sel.route.name} • ${sel.node.nodeTypeEnum.labelAr}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = buildString {
                                            append(GeoMath.formatLatLng(LatLng(sel.node.latitude, sel.node.longitude)))
                                            if (sel.node.slackMeters > 0) append(" • احتياطي ${sel.node.slackMeters} م")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NavyPrimary
                                    )
                                }
                            }
                            is MapSelection.FaultSelected -> {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sel.fault.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = FaultRed
                                    )
                                    Text(
                                        text = "${sel.fault.statusEnum.labelAr} • ${sel.fault.causeEnum.labelAr}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (sel.fault.latitude != null && sel.fault.longitude != null) {
                                        Text(
                                            text = GeoMath.formatLatLng(LatLng(sel.fault.latitude, sel.fault.longitude)),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                            is MapSelection.OtdrFaultSelected -> {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sel.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = FaultRed
                                    )
                                    Text(
                                        text = GeoMath.formatLatLng(sel.point),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { selected = null }) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق")
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val pt = when (sel) {
                            is MapSelection.NodeSelected -> LatLng(sel.node.latitude, sel.node.longitude)
                            is MapSelection.FaultSelected -> if (sel.fault.latitude != null && sel.fault.longitude != null) LatLng(sel.fault.latitude, sel.fault.longitude) else null
                            is MapSelection.OtdrFaultSelected -> sel.point
                        }
                        val label = when (sel) {
                            is MapSelection.NodeSelected -> sel.node.name
                            is MapSelection.FaultSelected -> sel.fault.title
                            is MapSelection.OtdrFaultSelected -> sel.label
                        }
                        if (pt != null) {
                            OutlinedButton(
                                onClick = { ShareHelper.copyToClipboard(context, "GPS", GeoMath.formatLatLng(pt)) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("نسخ")
                            }
                            Button(
                                onClick = { ShareHelper.openInExternalMap(context, pt, label) },
                                colors = ButtonDefaults.buttonColors(containerColor = SignalTeal),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("توجيه")
                            }
                        }
                        if (sel is MapSelection.NodeSelected) {
                            OutlinedButton(
                                onClick = { onOpenRoute(sel.route.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("المسار")
                            }
                        }
                    }
                }
            }
        }
    }
}
