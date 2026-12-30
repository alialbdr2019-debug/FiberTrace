package com.oilfield.fibertrace.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import com.oilfield.fibertrace.data.db.*
import com.oilfield.fibertrace.data.export.ExportFormatters
import com.oilfield.fibertrace.data.export.ShareHelper
import com.oilfield.fibertrace.domain.GeoMath
import com.oilfield.fibertrace.domain.LatLng
import com.oilfield.fibertrace.ui.MainViewModel
import com.oilfield.fibertrace.ui.PendingFaultDraft
import com.oilfield.fibertrace.ui.components.*
import com.oilfield.fibertrace.ui.theme.*
import java.io.File
import java.util.Locale

@Composable
fun FaultsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val faults by viewModel.faults.collectAsState()
    val routes by viewModel.routes.collectAsState()
    val pendingDraft by viewModel.pendingFaultDraft.collectAsState()

    var statusFilter by remember { mutableStateOf<FaultStatus?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var openFaultId by remember { mutableStateOf<Long?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var editingFault by remember { mutableStateOf<FaultReportEntity?>(null) }
    var draftForEditor by remember { mutableStateOf<PendingFaultDraft?>(null) }
    var faultToDelete by remember { mutableStateOf<FaultReportEntity?>(null) }

    // Open editor automatically when navigated from OTDR screen
    LaunchedEffect(pendingDraft) {
        if (pendingDraft != null) {
            draftForEditor = pendingDraft
            editingFault = null
            showEditor = true
            viewModel.consumePendingFaultDraft()
        }
    }

    val filtered = remember(faults, statusFilter, searchQuery) {
        faults.filter { f ->
            val statusOk = statusFilter == null || f.statusEnum == statusFilter
            val q = searchQuery.trim()
            val queryOk = q.isEmpty() ||
                f.title.contains(q, ignoreCase = true) ||
                f.ticketNumber.contains(q, ignoreCase = true) ||
                f.routeNameSnapshot.contains(q, ignoreCase = true) ||
                f.technicianName.contains(q, ignoreCase = true)
            statusOk && queryOk
        }
    }

    val activeFault = faults.firstOrNull { it.id == openFaultId }

    if (activeFault != null) {
        FaultDetailView(
            fault = activeFault,
            onBack = { openFaultId = null },
            onEdit = {
                editingFault = activeFault
                draftForEditor = null
                showEditor = true
            },
            onDelete = { faultToDelete = activeFault },
            onMarkResolved = {
                viewModel.saveFault(
                    activeFault.copy(
                        status = FaultStatus.RESOLVED.name,
                        resolvedAt = System.currentTimeMillis()
                    )
                )
            },
            onExportPdf = { viewModel.exportFaultPdf(context, activeFault) }
        )
    } else {
        Scaffold(
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        editingFault = null
                        draftForEditor = null
                        showEditor = true
                    },
                    containerColor = FaultRed,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "تسجيل عطل")
                }
            }
        ) { pad ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
            ) {
                HeaderBanner(
                    title = "سجل الأعطال والصيانة",
                    subtitle = "مفتوح: ${faults.count { it.statusEnum == FaultStatus.OPEN }}  •  قيد الإصلاح: ${faults.count { it.statusEnum == FaultStatus.IN_PROGRESS }}  •  مُغلق: ${faults.count { it.statusEnum == FaultStatus.RESOLVED }}"
                ) {
                    IconButton(onClick = { viewModel.exportFaultsCsv(context) }) {
                        Icon(Icons.Default.TableChart, contentDescription = "تصدير CSV", tint = Color.White)
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("بحث برقم البلاغ أو المسار أو الفني...") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = statusFilter == null,
                                onClick = { statusFilter = null },
                                label = { Text("الكل (${faults.size})") }
                            )
                        }
                        items(FaultStatus.entries) { st ->
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) null else st },
                                label = { Text("${st.labelAr} (${faults.count { it.statusEnum == st }})") }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    EmptyStateBox(
                        icon = Icons.Default.AssignmentTurnedIn,
                        title = "لا توجد بلاغات أعطال",
                        subtitle = "سجّل بلاغات القطع مع الإحداثيات وقراءة OTDR والصور، وصدّر تقارير PDF أو Excel/CSV بسهولة.",
                        actionLabel = "تسجيل بلاغ عطل",
                        onAction = {
                            editingFault = null
                            draftForEditor = null
                            showEditor = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp, 0.dp, 14.dp, 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { fault ->
                            val sColor = faultStatusColor(fault.statusEnum)
                            SectionCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fault.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${fault.ticketNumber.ifBlank { "#${fault.id}" }} • ${fault.routeNameSnapshot.ifBlank { "بدون مسار" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadge(fault.statusEnum.labelAr, sColor)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "${fault.causeEnum.labelAr} • ${ExportFormatters.formatTimestamp(fault.reportedAt)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                fault.otdrDistanceMeters?.let {
                                    Text(
                                        text = "OTDR: ${GeoMath.formatDistanceAr(it)} • التوقف: ${ExportFormatters.formatDowntimeAr(fault.reportedAt, fault.resolvedAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SignalTeal
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { openFaultId = fault.id },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                                    ) {
                                        Text("التفاصيل والتقرير")
                                    }
                                    OutlinedIconButton(onClick = { viewModel.exportFaultPdf(context, fault) }) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = "PDF", tint = FaultRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        FaultEditorDialog(
            routes = routes,
            existing = editingFault,
            draft = draftForEditor,
            onGetCurrentFix = { viewModel.getBestCurrentFix() },
            onDismiss = {
                showEditor = false
                draftForEditor = null
            },
            onSave = { saved ->
                viewModel.saveFault(saved)
                showEditor = false
                draftForEditor = null
            }
        )
    }

    faultToDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { faultToDelete = null },
            title = { Text("حذف البلاغ") },
            text = { Text("هل أنت متأكد من حذف بلاغ العطل «${f.title}»؟") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteFault(f)
                        openFaultId = null
                        faultToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FaultRed)
                ) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { faultToDelete = null }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun FaultDetailView(
    fault: FaultReportEntity,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMarkResolved: () -> Unit,
    onExportPdf: () -> Unit
) {
    val context = LocalContext.current
    val photos = remember(fault.photoPaths) { fault.photoPathList.filter { File(it).exists() } }

    Column(modifier = Modifier.fillMaxSize()) {
        HeaderBanner(
            title = fault.ticketNumber.ifBlank { "بلاغ #${fault.id}" },
            subtitle = fault.routeNameSnapshot.ifBlank { "تقرير صيانة كابل ضوئي" }
        ) {
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = Color.White)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = Color(0xFFFCA5A5))
            }
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = Color.White)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard {
                Text(fault.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBadge(fault.statusEnum.labelAr, faultStatusColor(fault.statusEnum))
                    StatusBadge(fault.severityEnum.labelAr, faultSeverityColor(fault.severityEnum))
                    StatusBadge(fault.causeEnum.labelAr, NavyPrimary)
                }
                Spacer(Modifier.height(12.dp))
                DetailRow("وقت البلاغ", ExportFormatters.formatTimestamp(fault.reportedAt))
                DetailRow("وقت الإغلاق", fault.resolvedAt?.let { ExportFormatters.formatTimestamp(it) } ?: "لم يُغلق بعد")
                DetailRow("مدة التوقف", ExportFormatters.formatDowntimeAr(fault.reportedAt, fault.resolvedAt))
                fault.otdrDistanceMeters?.let {
                    DetailRow(
                        "قراءة OTDR",
                        "${GeoMath.formatDistanceAr(it)} ${if (fault.measuredFromEnd) "(من النهاية)" else "(من البداية)"}"
                    )
                }
                if (fault.latitude != null && fault.longitude != null) {
                    DetailRow("إحداثيات GPS", GeoMath.formatLatLng(LatLng(fault.latitude, fault.longitude)))
                }
                if (fault.landmarkHint.isNotBlank()) DetailRow("أقرب معلم", fault.landmarkHint)
                if (fault.affectedCores.isNotBlank()) DetailRow("الشعيرات المتأثرة", fault.affectedCores)
                if (fault.lossBeforeDb != null || fault.lossAfterDb != null) {
                    val b = fault.lossBeforeDb?.let { String.format(Locale.US, "%.2f dB", it) } ?: "—"
                    val a = fault.lossAfterDb?.let { String.format(Locale.US, "%.2f dB", it) } ?: "—"
                    DetailRow("الفقد قبل / بعد", "$b ← $a")
                }
                if (fault.technicianName.isNotBlank()) DetailRow("الفني المسؤول", fault.technicianName)
            }

            if (fault.description.isNotBlank()) {
                SectionCard {
                    Text("الوصف الميداني", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(fault.description, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (fault.repairAction.isNotBlank()) {
                SectionCard {
                    Text("إجراءات الإصلاح واللحام", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(fault.repairAction, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (photos.isNotEmpty()) {
                SectionCard {
                    Text("الصور المرفقة (${photos.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    PhotoThumbnailRow(paths = photos)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onExportPdf,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = FaultRed)
                ) {
                    Icon(Icons.Default.PictureAsPdf, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تصدير تقرير PDF", fontWeight = FontWeight.Bold)
                }
                if (fault.latitude != null && fault.longitude != null) {
                    OutlinedButton(
                        onClick = { ShareHelper.openInExternalMap(context, LatLng(fault.latitude, fault.longitude), fault.title) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Navigation, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("توجيه للموقع")
                    }
                }
            }

            if (fault.statusEnum != FaultStatus.RESOLVED) {
                Button(
                    onClick = onMarkResolved,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = HealthyGreen)
                ) {
                    Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إغلاق البلاغ وتسجيل وقت الإصلاح الآن", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FaultEditorDialog(
    routes: List<CableRouteEntity>,
    existing: FaultReportEntity?,
    draft: PendingFaultDraft?,
    onGetCurrentFix: () -> com.oilfield.fibertrace.data.location.GpsFix?,
    onDismiss: () -> Unit,
    onSave: (FaultReportEntity) -> Unit
) {
    val context = LocalContext.current
    val initialRoute = remember(routes, existing, draft) {
        val targetId = existing?.routeId ?: draft?.routeId
        routes.firstOrNull { it.id == targetId }
    }

    var ticketNumber by remember { mutableStateOf(existing?.ticketNumber ?: "FT-${System.currentTimeMillis() % 100000}") }
    var title by remember { mutableStateOf(existing?.title ?: draft?.let { "قطع على مسار ${it.routeName}" } ?: "") }
    var selectedRoute by remember { mutableStateOf(initialRoute) }
    var status by remember { mutableStateOf(existing?.statusEnum ?: FaultStatus.OPEN) }
    var severity by remember { mutableStateOf(existing?.severityEnum ?: FaultSeverity.CRITICAL) }
    var cause by remember { mutableStateOf(existing?.causeEnum ?: FaultCause.FULL_CUT) }
    var otdrText by remember { mutableStateOf((existing?.otdrDistanceMeters ?: draft?.otdrDistanceMeters)?.toString() ?: "") }
    var fromEnd by remember { mutableStateOf(existing?.measuredFromEnd ?: draft?.measuredFromEnd ?: false) }
    var latText by remember {
        mutableStateOf((existing?.latitude ?: draft?.latitude)?.let { String.format(Locale.US, "%.6f", it) } ?: "")
    }
    var lngText by remember {
        mutableStateOf((existing?.longitude ?: draft?.longitude)?.let { String.format(Locale.US, "%.6f", it) } ?: "")
    }
    var landmark by remember { mutableStateOf(existing?.landmarkHint ?: draft?.landmarkHint ?: "") }
    var affectedCores by remember { mutableStateOf(existing?.affectedCores ?: "") }
    var lossBefore by remember { mutableStateOf(existing?.lossBeforeDb?.toString() ?: "") }
    var lossAfter by remember { mutableStateOf(existing?.lossAfterDb?.toString() ?: "") }
    var technician by remember { mutableStateOf(existing?.technicianName ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var repairAction by remember { mutableStateOf(existing?.repairAction ?: "") }
    var photos by remember { mutableStateOf(existing?.photoPathList ?: emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingCameraFile
        if (success && file != null) {
            ShareHelper.saveCameraFile(context, file, "fault_photos")?.let { saved ->
                photos = photos + saved
            }
        }
        pendingCameraFile = null
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri> ->
        val saved = uris.mapNotNull { ShareHelper.savePhotoFromUri(context, it, "fault_photos") }
        if (saved.isNotEmpty()) photos = photos + saved
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "تسجيل بلاغ عطل" else "تعديل بلاغ العطل", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; error = null },
                    label = { Text("عنوان العطل *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ticketNumber,
                        onValueChange = { ticketNumber = it },
                        label = { Text("رقم البلاغ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = technician,
                        onValueChange = { technician = it },
                        label = { Text("الفني المسؤول") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (routes.isNotEmpty()) {
                    SimpleDropdownField(
                        label = "المسار المرتبط",
                        items = routes,
                        selectedItem = selectedRoute,
                        itemLabel = { it.name },
                        onItemSelected = { selectedRoute = it }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SimpleDropdownField(
                        label = "الحالة",
                        items = FaultStatus.entries,
                        selectedItem = status,
                        itemLabel = { it.labelAr },
                        onItemSelected = { status = it },
                        modifier = Modifier.weight(1f)
                    )
                    SimpleDropdownField(
                        label = "الأهمية",
                        items = FaultSeverity.entries,
                        selectedItem = severity,
                        itemLabel = { it.labelAr },
                        onItemSelected = { severity = it },
                        modifier = Modifier.weight(1f)
                    )
                }
                SimpleDropdownField(
                    label = "سبب العطل",
                    items = FaultCause.entries,
                    selectedItem = cause,
                    itemLabel = { it.labelAr },
                    onItemSelected = { cause = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = otdrText,
                        onValueChange = { otdrText = it },
                        label = { Text("مسافة OTDR (م)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = fromEnd,
                        onClick = { fromEnd = !fromEnd },
                        label = { Text(if (fromEnd) "من النهاية" else "من البداية") }
                    )
                }
                OutlinedButton(
                    onClick = {
                        onGetCurrentFix()?.let { fix ->
                            latText = String.format(Locale.US, "%.6f", fix.latitude)
                            lngText = String.format(Locale.US, "%.6f", fix.longitude)
                        } ?: run { error = "لا توجد إشارة GPS حالياً" }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.MyLocation, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("التقاط موقعي الحالي (GPS)")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Lat") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Lng") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = landmark,
                    onValueChange = { landmark = it },
                    label = { Text("أقرب معلم / مفصل") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = affectedCores,
                    onValueChange = { affectedCores = it },
                    label = { Text("الشعيرات المتأثرة (مثال: 1-12 أزرق)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lossBefore,
                        onValueChange = { lossBefore = it },
                        label = { Text("الفقد قبل (dB)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lossAfter,
                        onValueChange = { lossAfter = it },
                        label = { Text("الفقد بعد (dB)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("وصف العطل") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = repairAction,
                    onValueChange = { repairAction = it },
                    label = { Text("إجراء الإصلاح واللحام") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                // Photos
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val (file, uri) = ShareHelper.createCameraTempUri(context)
                            pendingCameraFile = file
                            cameraLauncher.launch(uri)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CameraAlt, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تصوير")
                    }
                    OutlinedButton(
                        onClick = { galleryLauncher.launch("image/*") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("المعرض")
                    }
                }
                if (photos.isNotEmpty()) {
                    PhotoThumbnailRow(
                        paths = photos,
                        onRemove = { p -> photos = photos.filterNot { it == p } }
                    )
                }
                if (error != null) {
                    Text(error!!, color = FaultRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank()) {
                        error = "عنوان العطل مطلوب"
                        return@Button
                    }
                    val resolvedTimestamp = when {
                        status == FaultStatus.RESOLVED && existing?.resolvedAt == null -> System.currentTimeMillis()
                        status == FaultStatus.RESOLVED -> existing?.resolvedAt
                        else -> null
                    }
                    onSave(
                        FaultReportEntity(
                            id = existing?.id ?: 0L,
                            ticketNumber = ticketNumber.trim(),
                            title = title.trim(),
                            routeId = selectedRoute?.id,
                            routeNameSnapshot = selectedRoute?.name ?: existing?.routeNameSnapshot ?: draft?.routeName ?: "",
                            status = status.name,
                            severity = severity.name,
                            cause = cause.name,
                            otdrDistanceMeters = GeoMath.parseDoubleFlexible(otdrText),
                            measuredFromEnd = fromEnd,
                            latitude = GeoMath.parseDoubleFlexible(latText),
                            longitude = GeoMath.parseDoubleFlexible(lngText),
                            landmarkHint = landmark.trim(),
                            affectedCores = affectedCores.trim(),
                            lossBeforeDb = GeoMath.parseDoubleFlexible(lossBefore),
                            lossAfterDb = GeoMath.parseDoubleFlexible(lossAfter),
                            technicianName = technician.trim(),
                            description = description.trim(),
                            repairAction = repairAction.trim(),
                            photoPaths = photos.joinToString("|"),
                            reportedAt = existing?.reportedAt ?: System.currentTimeMillis(),
                            resolvedAt = resolvedTimestamp
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SafetyAmber)
            ) { Text("حفظ البلاغ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
