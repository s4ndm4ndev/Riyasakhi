package com.rhythmcoders.riyasakhi.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.UserRuleOverride
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument

@Database(
    entities = [Bike::class, OdometerEntry::class, ServiceLog::class, UserRuleOverride::class, VehicleDocument::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bikeDao(): BikeDao
    abstract fun odometerDao(): OdometerDao
    abstract fun serviceLogDao(): ServiceLogDao
    abstract fun userRuleOverrideDao(): UserRuleOverrideDao
    abstract fun vehicleDocumentDao(): VehicleDocumentDao

    companion object {
        const val NAME = "riyasakhi.db"

        /**
         * Every schema change needs an explicit Migration added here (and a new schema JSON in
         * app/schemas). We never use destructive migration: this is the rider's data.
         */
        val MIGRATIONS: Array<Migration> = emptyArray()

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
