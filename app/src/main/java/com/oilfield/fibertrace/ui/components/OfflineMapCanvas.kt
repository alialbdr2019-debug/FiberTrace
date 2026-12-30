package com.oilfield.fibertrace.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oilfield.fibertrace.data.db.CableRouteEntity
import com.oilfield.fibertrace.data.db.FaultReportEntity
import com.oilfield.fibertrace.data.db.RouteNodeEntity
import com.oilfield.fibertrace.domain.GeoMath
import com.oilfield.fibertrace.domain.LatLng
import com.oilfield.fibertrace.ui.theme.FaultRed
import com.oilfield.fibertrace.ui.theme.NavyPrimary
import com.oilfield.fibertrace.ui.theme.SafetyAmber
import com.oilfield.fibertrace.ui.theme.SignalTeal
import kotlin.math.*

data class MapRouteLayer(
    val route: CableRouteEntity,
    val nodes: List<RouteNodeEntity>,
    val color: Color = SignalTeal
)

sealed class MapSelection {
    data class NodeSelected(val route: CableRouteEntity, val node: RouteNodeEntity) : MapSelection()
    data class FaultSelected(val fault: FaultReportEntity) : MapSelection()
    data class OtdrFaultSelected(val point: LatLng, val label: String) : MapSelection()
}

/**
 * 100% offline interactive vector map canvas for fiber routes, nodes, faults, OTDR marker, and live GPS.
 * Uses local equirectangular projection centered around the dataset bounding box.
 */
@Composable
fun OfflineMapCanvas(
    routes: List<MapRouteLayer>,
    faults: List<FaultReportEntity> = emptyList(),
    otdrPoint: LatLng? = null,
    otdrLabel: String = "موقع القطع (OTDR)",
    userLocation: LatLng? = null,
    showNodes: Boolean = true,
    showLabels: Boolean = true,
    showFaults: Boolean = true,
    showControls: Boolean = true,
    modifier: Modifier = Modifier,
    onSelect: ((MapSelection) -> Unit)? = null
) {
    val allPoints = remember(routes, faults, otdrPoint, userLocation, showFaults) {
        buildList {
            routes.forEach { layer -> layer.nodes.forEach { add(LatLng(it.latitude, it.longitude)) } }
            if (showFaults) {
                faults.forEach { f ->
                    if (f.latitude != null && f.longitude != null) add(LatLng(f.latitude, f.longitude))
                }
            }
            otdrPoint?.let { add(it) }
            userLocation?.let { add(it) }
        }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Reset zoom/pan when dataset identity meaningfully changes size
    val boundsKey = "${routes.size}-${routes.sumOf { it.nodes.size }}-${otdrPoint != null}"
    LaunchedEffect(boundsKey) {
        scale = 1f
        panOffset = Offset.Zero
    }

    val pulseTransition = rememberInfiniteTransition(label = "otdr_pulse")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 10f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_r"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_a"
    )

    val refCenter = remember(allPoints) {
        if (allPoints.isEmpty()) LatLng(30.5085, 47.7804) // Basra oil-field region default when empty
        else LatLng(
            (allPoints.minOf { it.latitude } + allPoints.maxOf { it.latitude }) / 2.0,
            (allPoints.minOf { it.longitude } + allPoints.maxOf { it.longitude }) / 2.0
        )
    }

    val metersPerDegLat = 111_132.92
    val metersPerDegLng = (111_412.84 * cos(Math.toRadians(refCenter.latitude))).coerceAtLeast(10_000.0)

    fun toLocalMeters(p: LatLng): Pair<Double, Double> {
        val x = (p.longitude - refCenter.longitude) * metersPerDegLng
        val y = (p.latitude - refCenter.latitude) * metersPerDegLat
        return x to y
    }

    val localExtent = remember(allPoints, refCenter) {
        if (allPoints.size <= 1) 400.0 to 400.0
        else {
            val xs = allPoints.map { toLocalMeters(it).first }
            val ys = allPoints.map { toLocalMeters(it).second }
            val spanX = (xs.maxOrNull()!! - xs.minOrNull()!!).coerceAtLeast(80.0)
            val spanY = (ys.maxOrNull()!! - ys.minOrNull()!!).coerceAtLeast(80.0)
            spanX to spanY
        }
    }

    var latestCanvasSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }

    fun pixelsPerMeter(w: Float, h: Float): Float {
        val usableW = (w * 0.78f).coerceAtLeast(10f)
        val usableH = (h * 0.78f).coerceAtLeast(10f)
        val fitScale = min(
            usableW / localExtent.first.toFloat(),
            usableH / localExtent.second.toFloat()
        )
        return (fitScale * scale).coerceAtLeast(0.0001f)
    }

    fun project(p: LatLng, w: Float, h: Float): Offset {
        val ppm = pixelsPerMeter(w, h)
        val (xm, ym) = toLocalMeters(p)
        val sx = w / 2f + panOffset.x + (xm * ppm).toFloat()
        val sy = h / 2f + panOffset.y - (ym * ppm).toFloat()
        return Offset(sx, sy)
    }

    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 27f
            color = android.graphics.Color.parseColor("#0F2537")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val labelBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(215, 255, 255, 255)
            style = Paint.Style.FILL
        }
    }
    val coordGridColor = Color(0xFFDCE4EC)
    val bgMapColor = Color(0xFFEFF3F6)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bgMapColor)
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(14.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(0.35f, 25f)
                        panOffset += pan
                    }
                }
                .pointerInput(routes, faults, otdrPoint, showNodes, showFaults) {
                    if (onSelect == null) return@pointerInput
                    detectTapGestures { tap ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val hitRadius = 44f

                        // 1. Check OTDR point
                        otdrPoint?.let { p ->
                            if ((project(p, w, h) - tap).getDistance() <= hitRadius) {
                                onSelect(MapSelection.OtdrFaultSelected(p, otdrLabel))
                                return@detectTapGestures
                            }
                        }
                        // 2. Check faults
                        if (showFaults) {
                            for (f in faults) {
                                if (f.latitude != null && f.longitude != null) {
                                    val pos = project(LatLng(f.latitude, f.longitude), w, h)
                                    if ((pos - tap).getDistance() <= hitRadius) {
                                        onSelect(MapSelection.FaultSelected(f))
                                        return@detectTapGestures
                                    }
                                }
                            }
                        }
                        // 3. Check nodes
                        if (showNodes) {
                            for (layer in routes) {
                                for (node in layer.nodes) {
                                    val pos = project(LatLng(node.latitude, node.longitude), w, h)
                                    if ((pos - tap).getDistance() <= hitRadius) {
                                        onSelect(MapSelection.NodeSelected(layer.route, node))
                                        return@detectTapGestures
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            latestCanvasSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt())

            // Background subtle topographic grid
            val step = 72f
            var gx = (panOffset.x % step)
            while (gx < w) {
                drawLine(coordGridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                gx += step
            }
            var gy = (panOffset.y % step)
            while (gy < h) {
                drawLine(coordGridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                gy += step
            }

            // Bearing dashed line from technician GPS to OTDR fault point
            if (userLocation != null && otdrPoint != null) {
                val pUser = project(userLocation, w, h)
                val pFault = project(otdrPoint, w, h)
                drawLine(
                    color = SafetyAmber,
                    start = pUser,
                    end = pFault,
                    strokeWidth = 4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                )
            }

            // Draw route polylines
            routes.forEach { layer ->
                if (layer.nodes.size >= 2) {
                    val path = Path()
                    layer.nodes.forEachIndexed { idx, node ->
                        val pt = project(LatLng(node.latitude, node.longitude), w, h)
                        if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    // Outline casing for outdoor readability
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = path,
                        color = layer.color,
                        style = Stroke(width = 6.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // Draw route nodes
            if (showNodes) {
                routes.forEach { layer ->
                    layer.nodes.forEach { node ->
                        val pt = project(LatLng(node.latitude, node.longitude), w, h)
                        val nodeColor = nodeTypeColor(node.nodeTypeEnum)
                        val isEndpoint = node.nodeTypeEnum.shortCode == "ODF"
                        val r = if (isEndpoint) 12f else 9f
                        drawCircle(Color.White, radius = r + 3f, center = pt)
                        drawCircle(nodeColor, radius = r, center = pt)
                        if (showLabels && (layer.nodes.size <= 18 || isEndpoint || node.slackMeters > 0 || scale > 1.8f)) {
                            val txt = node.name.take(16)
                            val textW = labelPaint.measureText(txt)
                            drawContext.canvas.nativeCanvas.apply {
                                drawRoundRect(
                                    pt.x - textW / 2f - 8f,
                                    pt.y - r - 38f,
                                    pt.x + textW / 2f + 8f,
                                    pt.y - r - 6f,
                                    8f,
                                    8f,
                                    labelBgPaint
                                )
                                drawText(txt, pt.x, pt.y - r - 14f, labelPaint)
                            }
                        }
                    }
                }
            }

            // Draw saved fault markers
            if (showFaults) {
                faults.forEach { fault ->
                    if (fault.latitude != null && fault.longitude != null) {
                        val pt = project(LatLng(fault.latitude, fault.longitude), w, h)
                        val col = faultStatusColor(fault.statusEnum)
                        drawCircle(Color.White, radius = 14f, center = pt)
                        drawCircle(col, radius = 10.5f, center = pt)
                        // X cut mark inside marker
                        drawLine(Color.White, pt + Offset(-4f, -4f), pt + Offset(4f, 4f), strokeWidth = 3f)
                        drawLine(Color.White, pt + Offset(4f, -4f), pt + Offset(-4f, 4f), strokeWidth = 3f)
                    }
                }
            }

            // Draw technician's live GPS marker
            userLocation?.let { loc ->
                val pt = project(loc, w, h)
                drawCircle(Color(0xFF1E88E5).copy(alpha = 0.22f), radius = 22f, center = pt)
                drawCircle(Color.White, radius = 10f, center = pt)
                drawCircle(Color(0xFF1E88E5), radius = 7f, center = pt)
            }

            // Draw calculated OTDR fault marker with pulsing ring
            otdrPoint?.let { p ->
                val pt = project(p, w, h)
                drawCircle(FaultRed.copy(alpha = pulseAlpha), radius = pulseRadius, center = pt)
                drawCircle(Color.White, radius = 15f, center = pt)
                drawCircle(FaultRed, radius = 11f, center = pt)
                drawCircle(Color.White, radius = 4f, center = pt)

                val txt = otdrLabel
                val textW = labelPaint.measureText(txt)
                val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.parseColor("#D32F2F")
                }
                val whiteText = Paint(labelPaint).apply { color = android.graphics.Color.WHITE }
                drawContext.canvas.nativeCanvas.apply {
                    drawRoundRect(
                        pt.x - textW / 2f - 10f,
                        pt.y + 18f,
                        pt.x + textW / 2f + 10f,
                        pt.y + 52f,
                        10f,
                        10f,
                        badgePaint
                    )
                    drawText(txt, pt.x, pt.y + 43f, whiteText)
                }
            }

            // Compass North arrow (top-left)
            val cx = 42f
            val cy = 44f
            drawCircle(Color.White.copy(alpha = 0.88f), radius = 24f, center = Offset(cx, cy))
            val nPath = Path().apply {
                moveTo(cx, cy - 16f)
                lineTo(cx - 7f, cy + 4f)
                lineTo(cx + 7f, cy + 4f)
                close()
            }
            drawPath(nPath, FaultRed)
            drawContext.canvas.nativeCanvas.drawText(
                "N",
                cx,
                cy + 18f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 20f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                    color = android.graphics.Color.parseColor("#0F2537")
                }
            )
        }

        // Dynamic scale bar (bottom-left)
        val ppm = pixelsPerMeter(latestCanvasSize.width.toFloat(), latestCanvasSize.height.toFloat())
        val rawMeters = (120f / ppm).toDouble()
        val niceMeters = niceScaleMeters(rawMeters)
        val barPx = (niceMeters * ppm).toFloat().coerceIn(36f, 160f)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .background(Color.White.copy(alpha = 0.88f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = GeoMath.formatDistanceAr(niceMeters),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = NavyPrimary
            )
            Box(
                modifier = Modifier
                    .width((barPx / 2.2f).dp.coerceIn(36.dp, 96.dp))
                    .height(3.dp)
                    .background(NavyPrimary)
            )
        }

        // Empty hint overlay
        if (allPoints.isEmpty()) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White.copy(alpha = 0.92f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "لا توجد إحداثيات بعد — أضف نقاط المسار أو فعّل تتبع GPS",
                    style = MaterialTheme.typography.bodySmall,
                    color = NavyPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        // Offline badge (top-right)
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            color = NavyPrimary.copy(alpha = 0.86f),
            shape = RoundedCornerShape(50)
        ) {
            Text(
                text = "خريطة أوفلاين",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        // Zoom & center controls (bottom-end)
        if (showControls) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallMapControlButton(Icons.Default.Add, "تكبير") {
                    scale = (scale * 1.4f).coerceAtMost(25f)
                }
                SmallMapControlButton(Icons.Default.Remove, "تصغير") {
                    scale = (scale / 1.4f).coerceAtLeast(0.35f)
                }
                SmallMapControlButton(Icons.Default.CenterFocusStrong, "احتواء المسار") {
                    scale = 1f
                    panOffset = Offset.Zero
                }
                if (userLocation != null) {
                    SmallMapControlButton(Icons.Default.MyLocation, "موقعي") {
                        val ppmNow = pixelsPerMeter(
                            latestCanvasSize.width.toFloat(),
                            latestCanvasSize.height.toFloat()
                        )
                        val (xm, ym) = toLocalMeters(userLocation)
                        panOffset = Offset(-(xm * ppmNow).toFloat(), (ym * ppmNow).toFloat())
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallMapControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.94f),
        shadowElevation = 2.dp,
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = NavyPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun niceScaleMeters(raw: Double): Double {
    val candidates = listOf(10.0, 20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0, 20000.0, 50000.0)
    return candidates.minByOrNull { abs(it - raw) } ?: 100.0
}
