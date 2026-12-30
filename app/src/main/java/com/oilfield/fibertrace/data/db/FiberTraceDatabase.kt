package com.oilfield.fibertrace.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CableRouteEntity::class,
        RouteNodeEntity::class,
        FaultReportEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class FiberTraceDatabase : RoomDatabase() {
    abstract fun cableRouteDao(): CableRouteDao
    abstract fun routeNodeDao(): RouteNodeDao
    abstract fun faultReportDao(): FaultReportDao

    companion object {
        @Volatile
        private var INSTANCE: FiberTraceDatabase? = null

        fun getInstance(context: Context): FiberTraceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FiberTraceDatabase::class.java,
                    "fibertrace.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
