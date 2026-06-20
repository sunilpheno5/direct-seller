package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DirectSellerRepository(private val db: AppDatabase) {

    val allUsers: Flow<List<UserEntity>> = db.userDao().getAllUsersFlow()
    val allProspects: Flow<List<ProspectEntity>> = db.prospectDao().getAllProspectsFlow()
    val allAppointments: Flow<List<AppointmentEntity>> = db.appointmentDao().getAllAppointmentsFlow()
    val allSupportRequests: Flow<List<SupportRequestEntity>> = db.supportRequestDao().getAllSupportRequestsFlow()

    fun getActivityForDateFlow(date: String): Flow<DailyActivityEntity?> {
        return db.dailyActivityDao().getActivityForDateFlow(date)
    }

    suspend fun getActivityForDate(date: String): DailyActivityEntity? {
        return db.dailyActivityDao().getActivityForDate(date)
    }

    suspend fun saveDailyActivity(activity: DailyActivityEntity) {
        db.dailyActivityDao().saveActivity(activity)
    }

    // Insert User
    suspend fun insertUser(user: UserEntity) = db.userDao().insertUser(user)
    suspend fun deleteUser(id: String) = db.userDao().deleteUserById(id)

    // Insert Prospect
    suspend fun insertProspect(prospect: ProspectEntity) = db.prospectDao().insertProspect(prospect)
    suspend fun deleteProspect(id: String) = db.prospectDao().deleteProspectById(id)
    suspend fun updateProspect(prospect: ProspectEntity) = db.prospectDao().updateProspect(prospect)

    // Insert Appointment
    suspend fun insertAppointment(app: AppointmentEntity) = db.appointmentDao().insertAppointment(app)
    suspend fun deleteAppointment(id: String) = db.appointmentDao().deleteAppointmentById(id)
    suspend fun updateAppointment(app: AppointmentEntity) = db.appointmentDao().updateAppointment(app)

    // Insert Support Request
    suspend fun insertSupportRequest(req: SupportRequestEntity) = db.supportRequestDao().insertSupportRequest(req)
    suspend fun deleteSupportRequest(id: String) = db.supportRequestDao().deleteSupportRequestById(id)
    suspend fun updateSupportRequest(req: SupportRequestEntity) = db.supportRequestDao().updateSupportRequest(req)

    // Pre-seeds data if empty
    suspend fun checkAndPreseed() {
        val existingUsers = db.userDao().getAllUsersFlow().firstOrNull() ?: emptyList()
        if (existingUsers.isEmpty()) {
            // Seed a beautifully authentic corporate downline tree
            val seedUsers = listOf(
                UserEntity("u1", "Amit Sharma", "Master Leader", null, "Active"),
                UserEntity("u2", "Rajesh Kapoor", "Leader", "u1", "Active"),
                UserEntity("u3", "Preeti Sen", "Senior Direct Seller", "u2", "Active"),
                UserEntity("u4", "Rahul Verma", "Direct Seller", "u3", "Active"),
                UserEntity("u5", "Karan Johar", "Direct Seller", "u3", "Active"),
                UserEntity("u6", "Sonia Verma", "Direct Seller", "u2", "Active"),
                UserEntity("u7", "Vikram Malhotra", "Team Member", "u4", "Active"),
                UserEntity("u8", "Neha Sharma", "Team Member", "u4", "Active"),
                UserEntity("u9", "Surender Pal", "Team Member", "u5", "Active")
            )
            for (u in seedUsers) {
                db.userDao().insertUser(u)
            }

            // Seed realistic prospects in different CRM lifecycles
            val seedProspects = listOf(
                ProspectEntity(
                    id = "p1",
                    name = "Vijay Deshmukh",
                    mobile = "+91 98765 43210",
                    location = "Delhi NCR",
                    status = "Leader Support Required",
                    followUpDate = getRelativeDate(0),
                    planDate = getRelativeDate(0),
                    response = "Extremely excited about commission tiers",
                    assignedLeaderId = "u1",
                    supportRequired = true,
                    supportType = "Closing Support",
                    lastActivity = "Logged 1 hour ago",
                    historyString = "Contacted,Plan Presented,Closing Scheduled"
                ),
                ProspectEntity(
                    id = "p2",
                    name = "Sneha Roy",
                    mobile = "+91 88877 66554",
                    location = "Mumbai",
                    status = "Follow-Up Required",
                    followUpDate = getRelativeDate(1),
                    planDate = getRelativeDate(-1),
                    response = "Aunt is doing organic business",
                    assignedLeaderId = "u3",
                    supportRequired = false,
                    lastActivity = "Logged 2 hours ago",
                    historyString = "Contacted,Plan Presented"
                ),
                ProspectEntity(
                    id = "p3",
                    name = "Ramesh Kumar",
                    mobile = "+91 70011 22334",
                    location = "Bangalore",
                    status = "Joined",
                    followUpDate = getRelativeDate(10),
                    planDate = getRelativeDate(-3),
                    response = "Joined with 40,000 INR Starter Business Kit",
                    assignedLeaderId = "u2",
                    supportRequired = false,
                    lastActivity = "Signed up yesterday",
                    historyString = "Contacted,FIM Orientation Done,Joined Setup Completed"
                ),
                ProspectEntity(
                    id = "p4",
                    name = "Deepak Gupta",
                    mobile = "+91 99988 77766",
                    location = "Jaipur",
                    status = "Thinking",
                    followUpDate = getRelativeDate(1),
                    planDate = getRelativeDate(-2),
                    response = "Needs to consult family on product investment",
                    assignedLeaderId = "u6",
                    supportRequired = false,
                    lastActivity = "Met 3 days ago",
                    historyString = "Cold approach,Plan Scheduled,Plan Completed"
                ),
                ProspectEntity(
                    id = "p5",
                    name = "Anjali Joshi",
                    mobile = "+91 91234 56789",
                    location = "Pune",
                    status = "Not Interested",
                    followUpDate = "",
                    planDate = getRelativeDate(-4),
                    response = "No ready cash and thinks schema is saturated",
                    assignedLeaderId = "u1",
                    supportRequired = false,
                    lastActivity = "Logged 4 days ago",
                    historyString = "Cold approach,Plan Done,Product objection"
                )
            )
            for (p in seedProspects) {
                db.prospectDao().insertProspect(p)
            }

            // Seed Appointments
            val seedAppointments = listOf(
                AppointmentEntity(
                    id = "ap1",
                    prospectId = "p1",
                    prospectName = "Vijay Deshmukh",
                    date = getRelativeDate(0),
                    time = "04:30 PM",
                    location = "Connaught Place, Delhi (or Zoom)",
                    meetingType = "Online",
                    meetingPurpose = "Closing & Objection Handling",
                    supportRequired = true,
                    assignedLeaderId = "u1",
                    notes = "Vijay wants to confirm return policies before transferring the amount."
                ),
                AppointmentEntity(
                    id = "ap2",
                    prospectId = "p2",
                    prospectName = "Sneha Roy",
                    date = getRelativeDate(1),
                    time = "06:00 PM",
                    location = "Bandra West Cafe, Mumbai",
                    meetingType = "Offline",
                    meetingPurpose = "Product Demo / Orientation",
                    supportRequired = true,
                    assignedLeaderId = "u3",
                    notes = "Prefers organic beauty supplements sample testing."
                )
            )
            for (a in seedAppointments) {
                db.appointmentDao().insertAppointment(a)
            }

            // Seed Daily support requests
            val seedRequests = listOf(
                SupportRequestEntity("s1", "p1", "Vijay Deshmukh", "u4", "Rahul Verma", "Direct Seller", "Closing Support", "04:30 PM", "Pending"),
                SupportRequestEntity("s2", "p2", "Sneha Roy", "u3", "Preeti Sen", "Senior Direct Seller", "Plan Presentation Support", "06:00 PM", "Pending")
            )
            for (sr in seedRequests) {
                db.supportRequestDao().insertSupportRequest(sr)
            }

            // Seed activities for the last 5 days
            val format = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            for (i in -4..0) {
                val d = getRelativeDate(i)
                val isToday = i == 0
                db.dailyActivityDao().saveActivity(
                    DailyActivityEntity(
                        date = d,
                        contactsDone = if (isToday) 2 else (1..3).random(),
                        plansDone = if (isToday) 1 else (0..2).random(),
                        followUpsDone = if (isToday) 1 else (0..3).random(),
                        supportDone = if (isToday) 0 else (0..1).random(),
                        trainingDone = if (isToday) 1 else 1
                    )
                )
            }
        }
    }

    private fun getRelativeDate(offsetDays: Int): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val date = Date(System.currentTimeMillis() + offsetDays * 24 * 60 * 60 * 1000L)
        return formatter.format(date)
    }
}
