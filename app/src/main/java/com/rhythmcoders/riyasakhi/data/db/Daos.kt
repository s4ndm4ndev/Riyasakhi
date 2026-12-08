package com.rhythmcoders.riyasakhi.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.UserRuleOverride
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import kotlinx.coroutines.flow.Flow

@Dao
interface BikeDao {
    @Insert
    suspend fun insert(bike: Bike): Long

    @Update
    suspend fun update(bike: Bike)

    @Query("SELECT * FROM bike WHERE archived = 0 ORDER BY createdAt")
    fun observeActive(): Flow<List<Bike>>

    @Query("SELECT * FROM bike WHERE id = :id")
    fun observe(id: Long): Flow<Bike?>

    @Query("SELECT * FROM bike WHERE id = :id")
    suspend fun get(id: Long): Bike?

    /** Everything, archived bikes included (for the backup file). */
    @Query("SELECT * FROM bike ORDER BY id")
    suspend fun getAll(): List<Bike>

    /** Children are removed by the foreign-key cascade. Used when restoring a backup. */
    @Query("DELETE FROM bike")
    suspend fun deleteAll()

    /** Readings, service log, overrides and the bike's documents go with it (foreign-key cascade). */
    @Query("DELETE FROM bike WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM bike WHERE archived = 0")
    suspend fun countActive(): Int
}

@Dao
interface OdometerDao {
    @Insert
    suspend fun insert(entry: OdometerEntry): Long

    @Update
    suspend fun update(entry: OdometerEntry)

    @Delete
    suspend fun delete(entry: OdometerEntry)

    // "Latest" = newest date, then newest insert. Never the biggest km (odometers can be replaced).
    @Query("SELECT * FROM odometer_entry WHERE bikeId = :bikeId ORDER BY date DESC, id DESC LIMIT 1")
    fun observeLatest(bikeId: Long): Flow<OdometerEntry?>

    @Query("SELECT * FROM odometer_entry WHERE bikeId = :bikeId ORDER BY date DESC, id DESC LIMIT 1")
    suspend fun getLatest(bikeId: Long): OdometerEntry?

    /** The reading made when the bike was added. */
    @Query("SELECT * FROM odometer_entry WHERE bikeId = :bikeId AND source = 'BASELINE' ORDER BY id LIMIT 1")
    suspend fun getBaseline(bikeId: Long): OdometerEntry?

    @Query("SELECT COUNT(*) FROM odometer_entry WHERE bikeId = :bikeId")
    suspend fun countForBike(bikeId: Long): Int

    @Query("SELECT * FROM odometer_entry ORDER BY id")
    suspend fun getAllEntries(): List<OdometerEntry>

    /** The reading before [excludeId] (used when the latest reading is being corrected). */
    @Query("SELECT * FROM odometer_entry WHERE bikeId = :bikeId AND id != :excludeId ORDER BY date DESC, id DESC LIMIT 1")
    suspend fun getPrevious(bikeId: Long, excludeId: Long): OdometerEntry?

    @Query("SELECT * FROM odometer_entry WHERE bikeId = :bikeId ORDER BY date DESC, id DESC")
    fun observeAll(bikeId: Long): Flow<List<OdometerEntry>>
}

@Dao
interface ServiceLogDao {
    @Insert
    suspend fun insert(log: ServiceLog): Long

    @Update
    suspend fun update(log: ServiceLog)

    @Delete
    suspend fun delete(log: ServiceLog)

    @Query("SELECT * FROM service_log WHERE bikeId = :bikeId ORDER BY date DESC, id DESC")
    fun observeForBike(bikeId: Long): Flow<List<ServiceLog>>

    @Query("SELECT * FROM service_log ORDER BY id")
    suspend fun getAll(): List<ServiceLog>

    @Query("SELECT * FROM service_log WHERE bikeId = :bikeId ORDER BY date DESC, id DESC")
    suspend fun getForBike(bikeId: Long): List<ServiceLog>
}

@Dao
interface UserRuleOverrideDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(override: UserRuleOverride)

    @Query("DELETE FROM user_rule_override WHERE bikeId = :bikeId AND itemKey = :itemKey")
    suspend fun delete(bikeId: Long, itemKey: String)

    @Query("SELECT * FROM user_rule_override")
    suspend fun getAll(): List<UserRuleOverride>

    @Query("SELECT * FROM user_rule_override WHERE bikeId = :bikeId")
    fun observeForBike(bikeId: Long): Flow<List<UserRuleOverride>>
}

@Dao
interface VehicleDocumentDao {
    @Insert
    suspend fun insert(document: VehicleDocument): Long

    @Update
    suspend fun update(document: VehicleDocument)

    @Delete
    suspend fun delete(document: VehicleDocument)

    @Query("SELECT * FROM vehicle_document WHERE bikeId = :bikeId ORDER BY expiryDate")
    fun observeForBike(bikeId: Long): Flow<List<VehicleDocument>>

    @Query("SELECT * FROM vehicle_document ORDER BY expiryDate")
    fun observeAll(): Flow<List<VehicleDocument>>

    @Query("SELECT * FROM vehicle_document WHERE id = :id")
    suspend fun get(id: Long): VehicleDocument?

    @Query("SELECT * FROM vehicle_document")
    suspend fun getAll(): List<VehicleDocument>

    /** Rider-level documents (driving licence). */
    @Query("SELECT * FROM vehicle_document WHERE bikeId IS NULL ORDER BY expiryDate")
    fun observeRiderLevel(): Flow<List<VehicleDocument>>
}
