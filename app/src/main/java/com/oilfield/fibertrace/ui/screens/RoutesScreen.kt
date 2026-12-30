package com.oilfield.fibertrace.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.oilfield.fibertrace.data.db.CableType
import com.oilfield.fibertrace.data.db.NodeType
import com.oilfield.fibertrace.data.db.RouteNodeEntity
import com.oilfield.fibertrace.data.export.ShareHelper
import com.oilfield.fibertrace.domain.*
import com.oilfield.fibertrace.ui.MainViewModel
import com.oilfield.fibertrace.ui.components.*
import com.oilfield.fibertrace.ui.theme.*
import java.io.File
import java.util.Locale

@Composable
fun RoutesScreen(
    viewModel: MainViewModel,
    initialRouteId: Long? = null,
    onRequestLocationPermission: () -> Unit,
    onClearInitialRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val routes by viewModel.routes.collectAsState()
    val nodesByRoute by viewModel.nodesByRoute.collectAsState()
    val trackingState by viewModel.trackingState.collectAsState()
    val gpsFix by viewModel.currentGpsFix.collectAsState()
    val hasPermission by viewModel.hasLocationPermission.collectAsState()

    var openRouteId by remember { mutableStateOf(initialRouteId) }
    LaunchedEffect(initialRouteId) {
        if (initialRouteId != null) {
            openRouteId = initialRouteId
            onClearInitialRoute()
        }
    }

    var editingRoute by remember { mutableStateOf<CableRouteEntity?>(null) }
    var showRouteDialog by remember { mutableStateOf(false) }
    var routeToDelete by remember { mutableStateOf<CableRouteEntity?>(null) }

    val activeRoute = routes.firstOrNull { it.id == openRouteId }

    if (activeRoute != null) {
        val nodes = nodesByRoute[activeRoute.id].orEmpty()
        RouteDetailView(
            route = activeRoute,
            nodes = nodes,
            isTrackingThisRoute = trackingState.isTracking && trackingState.routeId == activeRoute.id,
            gpsFixLatLng = gpsFix?.latLng,
            gpsAccuracy = gpsFix?.accuracyMeters,
            hasLocationPermission = hasPermission,
            onRequestLocationPermission = onRequestLocationPermission,
            onBack = { openRouteId = null },
            onEditRoute = {
                editingRoute = activeRoute
                showRouteDialog = true
            },
            onDeleteRoute = { routeToDelete = activeRoute },
            onExportKml = { viewModel.exportSingleRouteKml(context, activeRoute) },
            onStartTracking = { dist -> viewModel.startRouteTracking(activeRoute.id, dist) },
            onStopTracking = { viewModel.stopRouteTracking() },
            onQuickCapture = { type, name, slack ->
                viewModel.recordCurrentPointManually(activeRoute.id, type, name, slack)
            },
            onSaveNode = { viewModel.saveNode(it) },
            onDeleteNode = { viewModel.deleteNode(it) },
            onMoveNode = { nodeId, up -> viewModel.moveNode(activeRoute.id, nodeId, up) },
            onGetCurrentFix = { viewModel.getBestCurrentFix() }
        )
    } else {
        Scaffold(
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        editingRoute = null
                        showRouteDialog = true
                    },
                    containerColor = SafetyAmber,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "مسار جديد")
                }
            }
        ) { pad ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
            ) {
                HeaderBanner(
                    title = "مسارات الكابلات والمفاصل",
                    subtitle = "توثيق المسارات وإدخال النقاط يدوياً أو بتتبع GPS"
                )

                if (routes.isEmpty()) {
                    EmptyStateBox(
                        icon = Icons.Default.Route,
                        title = "لا توجد مسارات بعد",
                        subtitle = "أضف مسار كابل ضوئي جديد، ثم أدخل المحطات والمنهولات ونقاط اللحام يدوياً أو سجّل المسار مباشرة بالمشي أو السيارة عبر GPS.",
                        actionLabel = "إضافة مسار جديد",
                        onAction = {
                            editingRoute = null
                            showRouteDialog = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp, 14.dp, 14.dp, 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(routes, key = { it.id }) { route ->
                            val rNodes = nodesByRoute[route.id].orEmpty()
                            val metrics = remember(rNodes, route.helixFactor) {
                                OtdrCalculator.computeRouteMetrics(
                                    rNodes.map { OtdrNode(it.id, it.name, it.nodeTypeEnum.labelAr, it.latitude, it.longitude, it.slackMeters) },
                                    route.helixFactor
                                )
                            }
                            val isTracking = trackingState.isTracking && trackingState.routeId == route.id

                            SectionCard(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = route.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (isTracking) {
                                                Spacer(Modifier.width(8.dp))
                                                StatusBadge("يتتبع الآن", FaultRed)
                                            }
                                        }
                                        Text(
                                            text = buildString {
                                                append("${route.coreCount} Core • ${route.cableTypeEnum.labelAr}")
                                                if (route.fieldArea.isNotBlank()) append(" • ${route.fieldArea}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { openRouteId = route.id }) {
                                        Icon(Icons.Default.ChevronLeft, contentDescription = "فتح المسار")
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MetricChip("النقاط", "${rNodes.size}", NavyPrimary, Modifier.weight(1f))
                                    MetricChip("أرضي", GeoMath.formatDistanceAr(metrics.totalGroundMeters), SignalTeal, Modifier.weight(1f))
                                    MetricChip("احتياطي", GeoMath.formatDistanceAr(metrics.totalSlackMeters), SafetyAmber, Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { openRouteId = route.id },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                    ) {
                                        Icon(Icons.Default.EditLocationAlt, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("إدارة النقاط وتتبع GPS")
                                    }
                                    OutlinedIconButton(onClick = { viewModel.exportSingleRouteKml(context, route) }) {
                                        Icon(Icons.Default.Share, contentDescription = "مشاركة KML")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRouteDialog) {
        RouteEditorDialog(
            existing = editingRoute,
            onDismiss = { showRouteDialog = false },
            onSave = { route ->
                viewModel.saveRoute(route) { savedId ->
                    if (editingRoute == null) openRouteId = savedId
                }
                showRouteDialog = false
            }
        )
    }

    routeToDelete?.let { route ->
        AlertDialog(
            onDismissRequest = { routeToDelete = null },
            title = { Text("حذف المسار") },
            text = { Text("هل أنت متأكد من حذف المسار «${route.name}» وجميع نقاطه؟") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteRoute(route)
                        openRouteId = null
                        routeToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FaultRed)
                ) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { routeToDelete = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun RouteDetailView(
    route: CableRouteEntity,
    nodes: List<RouteNodeEntity>,
    isTrackingThisRoute: Boolean,
    gpsFixLatLng: LatLng?,
    gpsAccuracy: Float?,
    hasLocationPermission: Boolean,
    onRequestLocationPermission: () -> Unit,
    onBack: () -> Unit,
    onEditRoute: () -> Unit,
    onDeleteRoute: () -> Unit,
    onExportKml: () -> Unit,
    onStartTracking: (Double) -> Unit,
    onStopTracking: () -> Unit,
    onQuickCapture: (NodeType, String, Double) -> Unit,
    onSaveNode: (RouteNodeEntity) -> Unit,
    onDeleteNode: (RouteNodeEntity) -> Unit,
    onMoveNode: (Long, Boolean) -> Unit,
    onGetCurrentFix: () -> com.oilfield.fibertrace.data.location.GpsFix?
) {
    val context = LocalContext.current
    var showNodeDialog by remember { mutableStateOf(false) }
    var editingNode by remember { mutableStateOf<RouteNodeEntity?>(null) }
    var trackInterval by remember { mutableDoubleStateOf(25.0) }
    var nodeToDelete by remember { mutableStateOf<RouteNodeEntity?>(null) }

    val metrics = remember(nodes, route.helixFactor) {
        OtdrCalculator.computeRouteMetrics(
            nodes.map { OtdrNode(it.id, it.name, it.nodeTypeEnum.labelAr, it.latitude, it.longitude, it.slackMeters) },
            route.helixFactor
        )
    }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingNode = null
                    showNodeDialog = true
                },
                containerColor = SignalTeal,
                contentColor = Color.White,
                icon = { Icon(Icons.Default.AddLocationAlt, null) },
                text = { Text("إضافة نقطة") }
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
        ) {
            HeaderBanner(
                title = route.name,
                subtitle = "${route.coreCount} Core • Helix ${route.helixFactor} • IOR ${route.ior1550}"
            ) {
                IconButton(onClick = onExportKml) {
                    Icon(Icons.Default.Share, contentDescription = "تصدير KML", tint = Color.White)
                }
                IconButton(onClick = onEditRoute) {
                    Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = Color.White)
                }
                IconButton(onClick = onDeleteRoute) {
                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = Color(0xFFFCA5A5))
                }
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = Color.White)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp, 14.dp, 14.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Summary metrics + inline map
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricChip("النقاط", "${nodes.size}", NavyPrimary, Modifier.weight(1f))
                        MetricChip("الأرضي", GeoMath.formatDistanceAr(metrics.totalGroundMeters), SignalTeal, Modifier.weight(1f))
                        MetricChip("الاحتياطي", GeoMath.formatDistanceAr(metrics.totalSlackMeters), SafetyAmber, Modifier.weight(1f))
                        MetricChip("الضوئي", GeoMath.formatDistanceAr(metrics.totalOpticalMeters), NavyPrimary, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    OfflineMapCanvas(
                        routes = listOf(MapRouteLayer(route, nodes, SignalTeal)),
                        userLocation = gpsFixLatLng,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )
                }

                // Live GPS tracker control card
                item {
                    SectionCard(
                        containerColor = if (isTrackingThisRoute) FaultRed.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "تتبع المسار مباشرة بـ GPS",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (gpsFixLatLng != null) {
                                        "دقة الإشارة الحالية: ±${String.format(Locale.US, "%.1f", gpsAccuracy ?: 0f)} م"
                                    } else if (!hasLocationPermission) {
                                        "مطلوب صلاحية الموقع لتسجيل الإحداثيات"
                                    } else {
                                        "جاري انتظار إشارة الأقمار الصناعية..."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (gpsFixLatLng != null) HealthyGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isTrackingThisRoute) {
                                StatusBadge("جارٍ التسجيل", FaultRed)
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        if (!hasLocationPermission) {
                            Button(
                                onClick = onRequestLocationPermission,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                            ) {
                                Icon(Icons.Default.GpsFixed, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تفعيل صلاحية GPS")
                            }
                        } else {
                            if (!isTrackingThisRoute) {
                                Text("سجّل نقطة تلقائياً كل:", style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.height(4.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(listOf(15.0, 25.0, 50.0, 100.0)) { dist ->
                                        FilterChip(
                                            selected = trackInterval == dist,
                                            onClick = { trackInterval = dist },
                                            label = { Text("${dist.toInt()} م") }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Button(
                                    onClick = { onStartTracking(trackInterval) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = SignalTeal)
                                ) {
                                    Icon(Icons.Default.PlayArrow, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("بدء التتبع التلقائي بالموقع", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = onStopTracking,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = FaultRed)
                                ) {
                                    Icon(Icons.Default.Stop, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("إيقاف التتبع التلقائي", fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Text("التقاط فوري لموقعك الحالي كـ:", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(
                                    listOf(
                                        NodeType.STATION_ODF,
                                        NodeType.JOINT_CLOSURE,
                                        NodeType.MANHOLE,
                                        NodeType.SLACK_LOOP,
                                        NodeType.WAYPOINT
                                    )
                                ) { nt ->
                                    AssistChip(
                                        onClick = {
                                            val defaultSlack = if (nt == NodeType.SLACK_LOOP || nt == NodeType.JOINT_CLOSURE) 20.0 else 0.0
                                            onQuickCapture(nt, "", defaultSlack)
                                        },
                                        label = { Text(nt.shortCode) },
                                        leadingIcon = {
                                            Icon(Icons.Default.MyLocation, null, Modifier.size(16.dp), tint = nodeTypeColor(nt))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Ordered node list
                item {
                    Text(
                        text = "النقاط والمفاصل بالترتيب (${nodes.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (nodes.isEmpty()) {
                    item {
                        SectionCard {
                            Text(
                                text = "لا توجد نقاط في هذا المسار بعد. اضغط «إضافة نقطة» لإدخال الإحداثيات يدوياً أو استخدم أزرار GPS بالأعلى.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    itemsIndexed(nodes, key = { _, n -> n.id }) { idx, node ->
                        val prev = nodes.getOrNull(idx - 1)
                        val distFromPrev = prev?.let {
                            GeoMath.haversineMeters(
                                LatLng(it.latitude, it.longitude),
                                LatLng(node.latitude, node.longitude)
                            )
                        } ?: 0.0
                        val nColor = nodeTypeColor(node.nodeTypeEnum)

                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(nColor.copy(alpha = 0.14f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontWeight = FontWeight.Bold,
                                        color = nColor
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = node.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        StatusBadge(node.nodeTypeEnum.shortCode, nColor)
                                    }
                                    Text(
                                        text = GeoMath.formatLatLng(LatLng(node.latitude, node.longitude), 6),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val extra = buildString {
                                        if (idx > 0) append("بعد السابقة: ${GeoMath.formatDistanceAr(distFromPrev)}")
                                        if (node.slackMeters > 0) {
                                            if (isNotEmpty()) append(" • ")
                                            append("احتياطي: ${node.slackMeters} م")
                                        }
                                        if (node.spliceLossDb > 0) {
                                            if (isNotEmpty()) append(" • ")
                                            append("فقد: ${node.spliceLossDb} dB")
                                        }
                                    }
                                    if (extra.isNotBlank()) {
                                        Text(extra, style = MaterialTheme.typography.labelSmall, color = SignalTeal)
                                    }
                                    if (node.notes.isNotBlank()) {
                                        Text(
                                            text = node.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            node.photoPath?.takeIf { File(it).exists() }?.let { p ->
                                Spacer(Modifier.height(8.dp))
                                PhotoThumbnailRow(paths = listOf(p))
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    onClick = { ShareHelper.openInExternalMap(context, LatLng(node.latitude, node.longitude), node.name) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = "توجيه", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveNode(node.id, true) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "للأعلى", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveNode(node.id, false) },
                                    enabled = idx < nodes.lastIndex,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "للأسفل", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        editingNode = node
                                        showNodeDialog = true
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "تعديل", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { nodeToDelete = node },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = FaultRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNodeDialog) {
        NodeEditorDialog(
            routeId = route.id,
            existing = editingNode,
            suggestedIndex = nodes.size + 1,
            onGetCurrentFix = onGetCurrentFix,
            onDismiss = { showNodeDialog = false },
            onSave = { node ->
                onSaveNode(node)
                showNodeDialog = false
            }
        )
    }

    nodeToDelete?.let { node ->
        AlertDialog(
            onDismissRequest = { nodeToDelete = null },
            title = { Text("حذف النقطة") },
            text = { Text("حذف «${node.name}» من المسار؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteNode(node)
                        nodeToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FaultRed)
                ) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { nodeToDelete = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun RouteEditorDialog(
    existing: CableRouteEntity?,
    onDismiss: () -> Unit,
    onSave: (CableRouteEntity) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var code by remember { mutableStateOf(existing?.code ?: "") }
    var fieldArea by remember { mutableStateOf(existing?.fieldArea ?: "") }
    var coreCount by remember { mutableStateOf((existing?.coreCount ?: 48).toString()) }
    var cableType by remember { mutableStateOf(existing?.cableTypeEnum ?: CableType.ARMORED_BURIED) }
    var helix by remember { mutableStateOf((existing?.helixFactor ?: 1.015).toString()) }
    var ior1310 by remember { mutableStateOf((existing?.ior1310 ?: 1.4677).toString()) }
    var ior1550 by remember { mutableStateOf((existing?.ior1550 ?: 1.4682).toString()) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "إضافة مسار كابل جديد" else "تعديل بيانات المسار", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("اسم المسار *") },
                    placeholder = { Text("مثال: المحطة الرئيسية - بئر 14") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("رمز الكابل") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fieldArea,
                        onValueChange = { fieldArea = it },
                        label = { Text("الحقل / الموقع") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = coreCount,
                        onValueChange = { coreCount = it.filter(Char::isDigit) },
                        label = { Text("عدد الشعيرات") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = helix,
                        onValueChange = { helix = it },
                        label = { Text("معامل Helix") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                SimpleDropdownField(
                    label = "نوع الكابل",
                    items = CableType.entries,
                    selectedItem = cableType,
                    itemLabel = { it.labelAr },
                    onItemSelected = { cableType = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ior1310,
                        onValueChange = { ior1310 = it },
                        label = { Text("IOR @ 1310nm") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ior1550,
                        onValueChange = { ior1550 = it },
                        label = { Text("IOR @ 1550nm") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = FaultRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "اسم المسار مطلوب"
                        return@Button
                    }
                    onSave(
                        CableRouteEntity(
                            id = existing?.id ?: 0L,
                            name = name.trim(),
                            code = code.trim(),
                            fieldArea = fieldArea.trim(),
                            coreCount = coreCount.toIntOrNull()?.coerceAtLeast(1) ?: 48,
                            cableType = cableType.name,
                            helixFactor = (GeoMath.parseDoubleFlexible(helix) ?: 1.015).coerceAtLeast(1.0),
                            ior1310 = GeoMath.parseDoubleFlexible(ior1310) ?: 1.4677,
                            ior1550 = GeoMath.parseDoubleFlexible(ior1550) ?: 1.4682,
                            notes = notes.trim(),
                            createdAt = existing?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SafetyAmber)
            ) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun NodeEditorDialog(
    routeId: Long,
    existing: RouteNodeEntity?,
    suggestedIndex: Int,
    onGetCurrentFix: () -> com.oilfield.fibertrace.data.location.GpsFix?,
    onDismiss: () -> Unit,
    onSave: (RouteNodeEntity) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var nodeType by remember { mutableStateOf(existing?.nodeTypeEnum ?: NodeType.JOINT_CLOSURE) }
    var latText by remember { mutableStateOf(existing?.latitude?.let { String.format(Locale.US, "%.6f", it) } ?: "") }
    var lngText by remember { mutableStateOf(existing?.longitude?.let { String.format(Locale.US, "%.6f", it) } ?: "") }
    var slackText by remember { mutableStateOf((existing?.slackMeters ?: 0.0).toString()) }
    var lossText by remember { mutableStateOf((existing?.spliceLossDb ?: 0.0).toString()) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var photoPath by remember { mutableStateOf(existing?.photoPath) }
    var error by remember { mutableStateOf<String?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            ShareHelper.savePhotoFromUri(context, uri, "node_photos")?.let { photoPath = it }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "إضافة نقطة / مفصل" else "تعديل النقطة", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SimpleDropdownField(
                    label = "نوع النقطة",
                    items = NodeType.entries,
                    selectedItem = nodeType,
                    itemLabel = { "${it.shortCode} - ${it.labelAr}" },
                    onItemSelected = { nodeType = it }
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("اسم النقطة") },
                    placeholder = { Text("مثال: ${nodeType.shortCode}-$suggestedIndex") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val fix = onGetCurrentFix()
                        if (fix != null) {
                            latText = String.format(Locale.US, "%.6f", fix.latitude)
                            lngText = String.format(Locale.US, "%.6f", fix.longitude)
                            error = null
                        } else {
                            error = "لا توجد إشارة GPS حالياً — أدخل الإحداثيات يدوياً أو فعّل الموقع"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.MyLocation, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("التقاط الإحداثيات من GPS الحالي")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it; error = null },
                        label = { Text("خط العرض Lat *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it; error = null },
                        label = { Text("خط الطول Lng *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = slackText,
                        onValueChange = { slackText = it },
                        label = { Text("الاحتياطي Slack (م)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lossText,
                        onValueChange = { lossText = it },
                        label = { Text("فقد اللحام (dB)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (عمق، وصف علامة قريبة...)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Icon(Icons.Default.Photo, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (photoPath == null) "إرفاق صورة" else "تغيير الصورة")
                    }
                    if (photoPath != null) {
                        TextButton(onClick = { photoPath = null }) { Text("إزالة", color = FaultRed) }
                    }
                }
                if (error != null) {
                    Text(error!!, color = FaultRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = GeoMath.parseDoubleFlexible(latText)
                    val lng = GeoMath.parseDoubleFlexible(lngText)
                    if (lat == null || lng == null || !LatLng(lat, lng).isValid()) {
                        error = "يرجى إدخال إحداثيات GPS صحيحة (مثال: 30.508500 , 47.780400)"
                        return@Button
                    }
                    val finalName = name.trim().ifBlank { "${nodeType.shortCode}-$suggestedIndex" }
                    onSave(
                        RouteNodeEntity(
                            id = existing?.id ?: 0L,
                            routeId = routeId,
                            orderIndex = existing?.orderIndex ?: 0,
                            name = finalName,
                            nodeType = nodeType.name,
                            latitude = lat,
                            longitude = lng,
                            slackMeters = (GeoMath.parseDoubleFlexible(slackText) ?: 0.0).coerceAtLeast(0.0),
                            spliceLossDb = (GeoMath.parseDoubleFlexible(lossText) ?: 0.0).coerceAtLeast(0.0),
                            notes = notes.trim(),
                            photoPath = photoPath,
                            recordedAt = existing?.recordedAt ?: System.currentTimeMillis()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SignalTeal)
            ) { Text("حفظ النقطة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
