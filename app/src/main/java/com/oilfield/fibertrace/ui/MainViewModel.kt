package com.oilfield.fibertrace.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oilfield.fibertrace.FiberTraceApp
import com.oilfield.fibertrace.data.db.*
import com.oilfield.fibertrace.data.export.*
import com.oilfield.fibertrace.data.location.GpsFix
import com.oilfield.fibertrace.data.repository.FiberRepository
import com.oilfield.fibertrace.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TrackingState(
    val isTracking: Boolean = false,
    val routeId: Long? = null,
    val minDistanceMeters: Double = 25.0,
    val pointsRecorded: Int = 0,
    val lastRecordedFix: LatLng? = null
)

data class PendingFaultDraft(
    val routeId: Long?,
    val routeName: String,
    val otdrDistanceMeters: Double,
    val measuredFromEnd: Boolean,
    val latitude: Double?,
    val longitude: Double?,
    val landmarkHint: String
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FiberTraceApp
    val repository: FiberRepository = app.repository
    val locationTracker = app.locationTracker

    val routes: StateFlow<List<CableRouteEntity>> = repository.observeRoutes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allNodes: StateFlow<List<RouteNodeEntity>> = repository.observeAllNodes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val faults: StateFlow<List<FaultReportEntity>> = repository.observeFaults()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val nodesByRoute: StateFlow<Map<Long, List<RouteNodeEntity>>> = allNodes
        .map { list -> list.groupBy { it.routeId }.mapValues { (_, v) -> v.sortedBy { it.orderIndex } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // Active GPS state
    private val _currentGpsFix = MutableStateFlow<GpsFix?>(null)
    val currentGpsFix: StateFlow<GpsFix?> = _currentGpsFix.asStateFlow()

    private val _hasLocationPermission = MutableStateFlow(locationTracker.hasLocationPermission())
    val hasLocationPermission: StateFlow<Boolean> = _hasLocationPermission.asStateFlow()

    private var gpsJob: Job? = null

    // Live GPS Route Recorder state
    private val _trackingState = MutableStateFlow(TrackingState())
    val trackingState: StateFlow<TrackingState> = _trackingState.asStateFlow()

    // OTDR calculator state (kept alive across tab switches so Map tab displays the fault marker!)
    private val _selectedOtdrRouteId = MutableStateFlow<Long?>(null)
    val selectedOtdrRouteId: StateFlow<Long?> = _selectedOtdrRouteId.asStateFlow()

    private val _otdrResult = MutableStateFlow<OtdrCalculationResult?>(null)
    val otdrResult: StateFlow<OtdrCalculationResult?> = _otdrResult.asStateFlow()

    private val _pendingFaultDraft = MutableStateFlow<PendingFaultDraft?>(null)
    val pendingFaultDraft: StateFlow<PendingFaultDraft?> = _pendingFaultDraft.asStateFlow()

    private val _statusMessage = MutableSharedFlow<String>()
    val statusMessage: SharedFlow<String> = _statusMessage.asSharedFlow()

    init {
        if (locationTracker.hasLocationPermission()) {
            startLocationUpdates()
        }
    }

    fun refreshLocationPermission() {
        val granted = locationTracker.hasLocationPermission()
        _hasLocationPermission.value = granted
        if (granted) startLocationUpdates()
    }

    fun startLocationUpdates() {
        if (gpsJob?.isActive == true) return
        if (!locationTracker.hasLocationPermission()) return
        gpsJob = viewModelScope.launch {
            locationTracker.observeLocationUpdates(minTimeMs = 1500L, minDistanceMeters = 1f)
                .collect { fix ->
                    _currentGpsFix.value = fix
                    handleAutoTrackFix(fix)
                }
        }
    }

    fun getBestCurrentFix(): GpsFix? = _currentGpsFix.value ?: locationTracker.getLastKnownFix()

    private suspend fun handleAutoTrackFix(fix: GpsFix) {
        val ts = _trackingState.value
        if (!ts.isTracking || ts.routeId == null) return
        val last = ts.lastRecordedFix
        val shouldRecord = last == null || GeoMath.haversineMeters(last, fix.latLng) >= ts.minDistanceMeters
        if (!shouldRecord) return

        val nextNum = ts.pointsRecorded + 1
        repository.saveNode(
            RouteNodeEntity(
                routeId = ts.routeId,
                orderIndex = 0, // assigned inside transaction
                name = "GPS-$nextNum",
                nodeType = NodeType.WAYPOINT.name,
                latitude = fix.latitude,
                longitude = fix.longitude,
                notes = "دقة GPS: ±${String.format(java.util.Locale.US, "%.1f", fix.accuracyMeters)} م"
            )
        )
        _trackingState.value = ts.copy(
            pointsRecorded = nextNum,
            lastRecordedFix = fix.latLng
        )
    }

    fun startRouteTracking(routeId: Long, minDistanceMeters: Double) {
        if (!locationTracker.hasLocationPermission()) {
            viewModelScope.launch { _statusMessage.emit("يرجى منح صلاحية الموقع (GPS) أولاً") }
            return
        }
        startLocationUpdates()
        val existingCount = nodesByRoute.value[routeId]?.size ?: 0
        val lastNode = nodesByRoute.value[routeId]?.lastOrNull()?.let { LatLng(it.latitude, it.longitude) }
        _trackingState.value = TrackingState(
            isTracking = true,
            routeId = routeId,
            minDistanceMeters = minDistanceMeters.coerceAtLeast(5.0),
            pointsRecorded = existingCount,
            lastRecordedFix = lastNode
        )
        viewModelScope.launch { _statusMessage.emit("بدأ تتبع المسار تلقائياً بـ GPS") }
    }

    fun stopRouteTracking() {
        val count = _trackingState.value.pointsRecorded
        _trackingState.value = TrackingState()
        viewModelScope.launch { _statusMessage.emit("تم إيقاف التتبع (إجمالي النقاط المسجلة: $count)") }
    }

    fun recordCurrentPointManually(
        routeId: Long,
        nodeType: NodeType,
        customName: String,
        slackMeters: Double = 0.0,
        notes: String = ""
    ) {
        val fix = getBestCurrentFix()
        if (fix == null) {
            viewModelScope.launch { _statusMessage.emit("لم يتم التقاط إشارة GPS بعد — تأكد من تفعيل الموقع") }
            return
        }
        viewModelScope.launch {
            val count = (nodesByRoute.value[routeId]?.size ?: 0) + 1
            val finalName = customName.ifBlank { "${nodeType.shortCode}-$count" }
            repository.saveNode(
                RouteNodeEntity(
                    routeId = routeId,
                    orderIndex = 0,
                    name = finalName,
                    nodeType = nodeType.name,
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    slackMeters = slackMeters,
                    notes = notes.ifBlank { "دقة GPS: ±${String.format(java.util.Locale.US, "%.1f", fix.accuracyMeters)} م" }
                )
            )
            val ts = _trackingState.value
            if (ts.isTracking && ts.routeId == routeId) {
                _trackingState.value = ts.copy(pointsRecorded = count, lastRecordedFix = fix.latLng)
            }
            _statusMessage.emit("تم حفظ النقطة «$finalName» بنجاح")
        }
    }

    fun selectOtdrRoute(routeId: Long) {
        _selectedOtdrRouteId.value = routeId
    }

    fun updateOtdrResult(result: OtdrCalculationResult?) {
        _otdrResult.value = result
    }

    fun prepareFaultFromOtdr(
        route: CableRouteEntity,
        result: OtdrCalculationResult,
        reverseDirection: Boolean
    ) {
        _pendingFaultDraft.value = PendingFaultDraft(
            routeId = route.id,
            routeName = route.name,
            otdrDistanceMeters = result.measuredOpticalMeters,
            measuredFromEnd = reverseDirection,
            latitude = result.location?.latitude,
            longitude = result.location?.longitude,
            landmarkHint = result.messageAr
        )
    }

    fun consumePendingFaultDraft() {
        _pendingFaultDraft.value = null
    }

    // Route CRUD
    fun saveRoute(route: CableRouteEntity, onSaved: ((Long) -> Unit)? = null) {
        viewModelScope.launch {
            val id = repository.saveRoute(route)
            if (_selectedOtdrRouteId.value == null) _selectedOtdrRouteId.value = id
            _statusMessage.emit("تم حفظ المسار «${route.name}»")
            onSaved?.invoke(id)
        }
    }

    fun deleteRoute(route: CableRouteEntity) {
        viewModelScope.launch {
            if (_trackingState.value.routeId == route.id) stopRouteTracking()
            if (_selectedOtdrRouteId.value == route.id) {
                _selectedOtdrRouteId.value = null
                _otdrResult.value = null
            }
            repository.deleteRoute(route.id)
            _statusMessage.emit("تم حذف المسار «${route.name}»")
        }
    }

    // Node CRUD
    fun saveNode(node: RouteNodeEntity) {
        viewModelScope.launch {
            repository.saveNode(node)
            _statusMessage.emit("تم حفظ النقطة «${node.name}»")
        }
    }

    fun deleteNode(node: RouteNodeEntity) {
        viewModelScope.launch {
            repository.deleteNode(node)
            _statusMessage.emit("تم حذف النقطة «${node.name}»")
        }
    }

    fun moveNode(routeId: Long, nodeId: Long, moveUp: Boolean) {
        viewModelScope.launch {
            repository.moveNode(routeId, nodeId, moveUp)
        }
    }

    // Fault CRUD
    fun saveFault(fault: FaultReportEntity) {
        viewModelScope.launch {
            repository.saveFault(fault)
            _statusMessage.emit("تم حفظ بلاغ العطل «${fault.title}»")
        }
    }

    fun deleteFault(fault: FaultReportEntity) {
        viewModelScope.launch {
            repository.deleteFault(fault)
            _statusMessage.emit("تم حذف بلاغ العطل")
        }
    }

    // Exports
    fun exportSingleRouteKml(context: Context, route: CableRouteEntity) {
        viewModelScope.launch {
            val nodes = withContext(Dispatchers.IO) { repository.getNodesForRoute(route.id) }
            val kml = ExportFormatters.buildKml(route.name, listOf(route to nodes))
            val safe = route.name.replace(Regex("[^a-zA-Z0-9\\u0600-\\u06FF_-]"), "_")
            val file = withContext(Dispatchers.IO) {
                ShareHelper.writeExportFile(context, "FiberRoute_$safe.kml", kml)
            }
            ShareHelper.shareFile(context, file, "application/vnd.google-earth.kml+xml", "مشاركة ملف KML للمسار")
        }
    }

    fun exportAllKml(context: Context) {
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) { repository.exportAllData() }
            if (data.routes.isEmpty() && data.faults.isEmpty()) {
                _statusMessage.emit("لا توجد بيانات للتصدير بعد")
                return@launch
            }
            val grouped = data.nodes.groupBy { it.routeId }.mapValues { (_, v) -> v.sortedBy { it.orderIndex } }
            val pairs = data.routes.map { it to (grouped[it.id] ?: emptyList()) }
            val kml = ExportFormatters.buildKml("مسارات الألياف الضوئية", pairs, data.faults)
            val file = withContext(Dispatchers.IO) {
                ShareHelper.writeExportFile(context, "FiberTrace_AllRoutes.kml", kml)
            }
            ShareHelper.shareFile(context, file, "application/vnd.google-earth.kml+xml", "تصدير جميع المسارات (KML)")
        }
    }

    fun exportFaultsCsv(context: Context) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { repository.getAllFaults() }
            if (list.isEmpty()) {
                _statusMessage.emit("لا توجد أعطال مسجلة للتصدير")
                return@launch
            }
            val csv = ExportFormatters.buildFaultsCsv(list)
            val file = withContext(Dispatchers.IO) {
                ShareHelper.writeExportFile(context, "FiberTrace_Faults.csv", csv)
            }
            ShareHelper.shareFile(context, file, "text/csv", "تصدير سجل الأعطال (Excel / CSV)")
        }
    }

    fun exportFaultPdf(context: Context, fault: FaultReportEntity) {
        viewModelScope.launch {
            val pdfFile = withContext(Dispatchers.IO) {
                runCatching { PdfReportGenerator.generateFaultReportPdf(context, fault) }.getOrNull()
            }
            if (pdfFile == null) {
                _statusMessage.emit("تعذر إنشاء ملف PDF")
                return@launch
            }
            ShareHelper.shareFile(context, pdfFile, "application/pdf", "مشاركة تقرير الصيانة (PDF)")
        }
    }

    fun exportJsonBackup(context: Context) {
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) { repository.exportAllData() }
            val json = withContext(Dispatchers.Default) { BackupManager.toJson(data) }
            val file = withContext(Dispatchers.IO) {
                ShareHelper.writeExportFile(context, "FiberTrace_Backup.json", json)
            }
            ShareHelper.shareFile(context, file, "application/json", "مشاركة النسخة الاحتياطية (JSON)")
        }
    }

    fun importJsonBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val content = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("تعذر قراءة الملف")
                    val backup = BackupManager.fromJson(content)
                    repository.importBackup(backup)
                }
            }
            result.onSuccess { (routesCount, faultsCount) ->
                _statusMessage.emit("تم استيراد $routesCount مسار و $faultsCount بلاغ عطل بنجاح")
            }.onFailure { err ->
                Toast.makeText(context, "فشل الاستيراد: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCleared() {
        gpsJob?.cancel()
        super.onCleared()
    }
}
