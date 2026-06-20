package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

// 1. --- USER ENTITY ---
@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String, // "Master Owner", "Master Leader", "Leader", "Senior Direct Seller", "Direct Seller", "Team Member"
    val parentId: String?, // Upline ID
    val status: String, // "Active", "Blocked"
    val lastActiveTimestamp: Long = System.currentTimeMillis()
)

// 2. --- PROSPECT ENTITY ---
@Entity(tableName = "prospects")
data class ProspectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mobile: String,
    val location: String,
    val status: String, // Lifecycle Status e.g., "New Contact", "Follow-Up Required", "Joined"
    val followUpDate: String, // Format: YYYY-MM-DD
    val planDate: String,
    val response: String,
    val assignedLeaderId: String,
    val supportRequired: Boolean,
    val supportType: String = "None",
    val lastActivity: String,
    val historyString: String = "Created Prospect" // Comma-separated or serialized list
)

// 3. --- DAILY DISCIPLINE ACTIVITY LOGS ---
@Entity(tableName = "daily_activities")
data class DailyActivityEntity(
    @PrimaryKey val date: String, // Format: YYYY-MM-DD
    val contactsDone: Int,
    val plansDone: Int,
    val followUpsDone: Int,
    val supportDone: Int,
    val trainingDone: Int
)

// 4. --- APPOINTMENT ENTITY ---
@Entity(tableName = "appointments")
data class AppointmentEntity(
    @PrimaryKey val id: String,
    val prospectId: String,
    val prospectName: String,
    val date: String, // Format: YYYY-MM-DD
    val time: String, // e.g. "04:30 PM"
    val location: String,
    val meetingType: String, // "Online", "Offline"
    val meetingPurpose: String, // "First Plan", "Closing", "FIM"
    val supportRequired: Boolean,
    val assignedLeaderId: String,
    val notes: String,
    val isCompleted: Boolean = false
)

// 5. --- SUPPORT REQUEST ENTITY ---
@Entity(tableName = "support_requests")
data class SupportRequestEntity(
    @PrimaryKey val id: String,
    val prospectId: String,
    val prospectName: String,
    val requesterId: String,
    val requesterName: String,
    val requesterRole: String,
    val type: String, // "Closing Support", "Plan Presentation Support", etc.
    val time: String,
    val status: String // "Pending", "Accepted", "Declined"
)

// --- DATA ACCESS OBJECTS (DAOs) ---

@Dao
interface UserDao {
    @Query("SELECT * FROM users ORDER BY name ASC")
    fun getAllUsersFlow(): Flow<List<UserEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserEntity)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("DELETE FROM users WHERE id = :id")
    suspend fun deleteUserById(id: String)
}

@Dao
interface ProspectDao {
    @Query("SELECT * FROM prospects ORDER BY lastActivity DESC")
    fun getAllProspectsFlow(): Flow<List<ProspectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProspect(prospect: ProspectEntity)

    @Update
    suspend fun updateProspect(prospect: ProspectEntity)

    @Query("DELETE FROM prospects WHERE id = :id")
    suspend fun deleteProspectById(id: String)
}

@Dao
interface DailyActivityDao {
    @Query("SELECT * FROM daily_activities WHERE date = :date LIMIT 1")
    suspend fun getActivityForDate(date: String): DailyActivityEntity?

    @Query("SELECT * FROM daily_activities WHERE date = :date LIMIT 1")
    fun getActivityForDateFlow(date: String): Flow<DailyActivityEntity?>

    @Query("SELECT * FROM daily_activities ORDER BY date DESC LIMIT 30")
    fun getRecentHistoryFlow(): Flow<List<DailyActivityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveActivity(activity: DailyActivityEntity)
}

@Dao
interface AppointmentDao {
    @Query("SELECT * FROM appointments ORDER BY date ASC, time ASC")
    fun getAllAppointmentsFlow(): Flow<List<AppointmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppointment(appointment: AppointmentEntity)

    @Update
    suspend fun updateAppointment(appointment: AppointmentEntity)

    @Query("DELETE FROM appointments WHERE id = :id")
    suspend fun deleteAppointmentById(id: String)
}

@Dao
interface SupportRequestDao {
    @Query("SELECT * FROM support_requests ORDER BY time ASC")
    fun getAllSupportRequestsFlow(): Flow<List<SupportRequestEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupportRequest(request: SupportRequestEntity)

    @Update
    suspend fun updateSupportRequest(request: SupportRequestEntity)

    @Query("DELETE FROM support_requests WHERE id = :id")
    suspend fun deleteSupportRequestById(id: String)
}

// --- DATABASE ARCHITECTURE ---

@Database(
    entities = [
        UserEntity::class,
        ProspectEntity::class,
        DailyActivityEntity::class,
        AppointmentEntity::class,
        SupportRequestEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun prospectDao(): ProspectDao
    abstract fun dailyActivityDao(): DailyActivityDao
    abstract fun appointmentDao(): AppointmentDao
    abstract fun supportRequestDao(): SupportRequestDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "direct_seller_crm_db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
