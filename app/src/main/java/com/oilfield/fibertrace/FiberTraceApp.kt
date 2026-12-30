package com.oilfield.fibertrace

import android.app.Application
import com.oilfield.fibertrace.data.db.FiberTraceDatabase
import com.oilfield.fibertrace.data.location.LocationTracker
import com.oilfield.fibertrace.data.repository.FiberRepository

class FiberTraceApp : Application() {
    val database: FiberTraceDatabase by lazy { FiberTraceDatabase.getInstance(this) }
    val repository: FiberRepository by lazy { FiberRepository(database) }
    val locationTracker: LocationTracker by lazy { LocationTracker(this) }
}
