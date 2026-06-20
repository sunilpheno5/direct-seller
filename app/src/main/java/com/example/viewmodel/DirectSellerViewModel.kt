package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DirectSellerViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "DirectSellerViewModel"
    private val db = AppDatabase.getDatabase(application)
    private val repository = DirectSellerRepository(db)

    // Current acting logged-in user in UI (for quick role changing simulation)
    private val _currentUser = MutableStateFlow<UserEntity>(
        UserEntity("u1", "Amit Sharma", "Master Leader", null, "Active")
    )
    val currentUser: StateFlow<UserEntity> = _currentUser.asStateFlow()

    // Database Reactive Flows (Room automatic callbacks on main thread)
    val allUsers: StateFlow<List<UserEntity>> = repository.allUsers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allProspects: StateFlow<List<ProspectEntity>> = repository.allProspects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAppointments: StateFlow<List<AppointmentEntity>> = repository.allAppointments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSupportRequests: StateFlow<List<SupportRequestEntity>> = repository.allSupportRequests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Today's Activity Tracking
    private val _todayActivity = MutableStateFlow<DailyActivityEntity?>(null)
    val todayActivity: StateFlow<DailyActivityEntity?> = _todayActivity.asStateFlow()

    // Activity stats backlogs
    private val _yesterdayBacklogValue = MutableStateFlow(1) // simulated contacts/plans carryover
    val yesterdayBacklogValue: StateFlow<Int> = _yesterdayBacklogValue.asStateFlow()

    // AI Coach recommendation text state
    private val _aiCoachAdvice = MutableStateFlow<String>("Loading strategic coaching recommendation insights...")
    val aiCoachAdvice: StateFlow<String> = _aiCoachAdvice.asStateFlow()

    private val _isCoachLoading = MutableStateFlow(false)
    val isCoachLoading: StateFlow<Boolean> = _isCoachLoading.asStateFlow()

    // XP persistence
    private val _xpPoints = MutableStateFlow(1420)
    val xpPoints: StateFlow<Int> = _xpPoints.asStateFlow()

    init {
        viewModelScope.launch {
            // Seed database if empty
            repository.checkAndPreseed()
            
            // Sync today's activity tracking
            val todayDate = getTodayDateString()
            repository.getActivityForDateFlow(todayDate).collect { act ->
                if (act == null) {
                    val newToday = DailyActivityEntity(todayDate, 0, 0, 0, 0, 0)
                    repository.saveDailyActivity(newToday)
                    _todayActivity.value = newToday
                } else {
                    _todayActivity.value = act
                }
            }
        }
    }

    // UTILITY: Get current date format
    fun getTodayDateString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    // Role-switching logic (Simulator action)
    fun switchCurrentUser(user: UserEntity) {
        _currentUser.value = user
        triggerCoachUpdate("User switched role to: ${user.name} (${user.role})")
    }

    // --- ACTIVITY ACCOUNTABILITY INCREMENTS ---
    fun incrementTodayMetric(metricType: String, delta: Int = 1) {
        viewModelScope.launch {
            val todayDate = getTodayDateString()
            val current = repository.getActivityForDate(todayDate) ?: DailyActivityEntity(todayDate, 0, 0, 0, 0, 0)
            
            val updated = when (metricType) {
                "contacts" -> {
                    addXp(20 * delta)
                    current.copy(contactsDone = (current.contactsDone + delta).coerceAtLeast(0))
                }
                "plans" -> {
                    addXp(50 * delta)
                    current.copy(plansDone = (current.plansDone + delta).coerceAtLeast(0))
                }
                "followups" -> {
                    addXp(30 * delta)
                    current.copy(followUpsDone = (current.followUpsDone + delta).coerceAtLeast(0))
                }
                "support" -> {
                    addXp(40 * delta)
                    current.copy(supportDone = (current.supportDone + delta).coerceAtLeast(0))
                }
                "training" -> {
                    addXp(30 * delta)
                    current.copy(trainingDone = (current.trainingDone + delta).coerceAtLeast(0))
                }
                else -> current
            }
            repository.saveDailyActivity(updated)
            _todayActivity.value = updated
        }
    }

    // Change backlogs value
    fun modifyBacklog(delta: Int) {
        _yesterdayBacklogValue.value = (_yesterdayBacklogValue.value + delta).coerceAtLeast(0)
    }

    fun addXp(points: Int) {
        _xpPoints.value += points
    }

    // --- USER CRUD (FOR OWNER HIERARCHY DEPLOYMENT) ---
    fun createDownlineUser(name: String, role: String) {
        viewModelScope.launch {
            val parentId = currentUser.value.id
            val newId = "u" + (allUsers.value.size + 1)
            val newUser = UserEntity(newId, name, role, parentId, "Active")
            repository.insertUser(newUser)
        }
    }

    fun deleteUser(id: String) {
        viewModelScope.launch {
            repository.deleteUser(id)
        }
    }

    fun updateUserStatus(user: UserEntity, newStatus: String) {
        viewModelScope.launch {
            repository.insertUser(user.copy(status = newStatus))
        }
    }

    // --- PROSPECT CRM OPERATIONS ---
    fun addNewProspect(name: String, mobile: String, location: String, initialStatus: String) {
        viewModelScope.launch {
            val newId = "p" + (allProspects.value.size + 10)
            val p = ProspectEntity(
                id = newId,
                name = name,
                mobile = mobile,
                location = location.ifBlank { "Unspecified" },
                status = initialStatus,
                followUpDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(System.currentTimeMillis() + 24 * 60 * 60 * 1000L)),
                planDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()),
                response = "Follow up and presentation scheduled",
                assignedLeaderId = currentUser.value.id,
                supportRequired = false,
                lastActivity = "Imported to local CRM pipeline"
            )
            repository.insertProspect(p)
            incrementTodayMetric("contacts", 1) // log a contact too!
        }
    }

    fun changeProspectStatus(prospectId: String, newStatus: String, notes: String = "") {
        viewModelScope.launch {
            val list = allProspects.value
            val match = list.find { it.id == prospectId }
            if (match != null) {
                var hist = match.historyString
                if (hist.isNotBlank()) hist += ","
                hist += "Status: $newStatus"
                
                val updated = match.copy(
                    status = newStatus,
                    response = notes.ifBlank { match.response },
                    historyString = hist,
                    lastActivity = "Status changed to $newStatus"
                )
                repository.updateProspect(updated)
                
                // If they successfully "Joined", award maximum system XP
                if (newStatus == "Joined") {
                    addXp(500)
                }
            }
        }
    }

    fun deleteProspect(id: String) {
        viewModelScope.launch {
            repository.deleteProspect(id)
        }
    }

    // --- APPOINTMENTS (CALENDAR CALC) ---
    fun scheduleAppointment(
        prospectId: String,
        prospectName: String,
        date: String,
        time: String,
        location: String,
        meetingType: String,
        purpose: String,
        supportRequired: Boolean,
        assignedLeaderId: String,
        notes: String
    ) {
        viewModelScope.launch {
            val app = AppointmentEntity(
                id = "ap" + (allAppointments.value.size + 10),
                prospectId = prospectId,
                prospectName = prospectName,
                date = date,
                time = time,
                location = location,
                meetingType = meetingType,
                meetingPurpose = purpose,
                supportRequired = supportRequired,
                assignedLeaderId = assignedLeaderId,
                notes = notes
            )
            repository.insertAppointment(app)

            // Trigger corresponding mock alert if leader support requested
            if (supportRequired) {
                val leaderMatch = allUsers.value.find { it.id == assignedLeaderId }
                val request = SupportRequestEntity(
                    id = "s" + (allSupportRequests.value.size + 10),
                    prospectId = prospectId,
                    prospectName = prospectName,
                    requesterId = currentUser.value.id,
                    requesterName = currentUser.value.name,
                    requesterRole = currentUser.value.role,
                    type = "$purpose Support",
                    time = time,
                    status = "Pending"
                )
                repository.insertSupportRequest(request)
            }
        }
    }

    fun toggleAppointmentCompleted(app: AppointmentEntity) {
        viewModelScope.launch {
            repository.updateAppointment(app.copy(isCompleted = !app.isCompleted))
            if (!app.isCompleted) {
                addXp(100)
            }
        }
    }

    fun deleteAppointment(id: String) {
        viewModelScope.launch {
            repository.deleteAppointment(id)
        }
    }

    // -- LEADER ACTION CENTER SUPPORT ACTIONS --
    fun acceptSupportRequest(requestId: String) {
        viewModelScope.launch {
            val req = allSupportRequests.value.find { it.id == requestId }
            if (req != null) {
                repository.updateSupportRequest(req.copy(status = "Accepted"))
                incrementTodayMetric("support", 1)
            }
        }
    }

    fun declineSupportRequest(requestId: String) {
        viewModelScope.launch {
            repository.deleteSupportRequest(requestId)
        }
    }

    // Request direct support from upline
    fun requestDirectSupport(prospect: ProspectEntity, type: String, leaderId: String) {
        viewModelScope.launch {
            val updatedP = prospect.copy(
                supportRequired = true,
                supportType = type,
                status = "Leader Support Required"
            )
            repository.updateProspect(updatedP)

            val request = SupportRequestEntity(
                id = "s" + (allSupportRequests.value.size + 10),
                prospectId = prospect.id,
                prospectName = prospect.name,
                requesterId = currentUser.value.id,
                requesterName = currentUser.value.name,
                requesterRole = currentUser.value.role,
                type = type,
                time = "Urgent Request",
                status = "Pending"
            )
            repository.insertSupportRequest(request)
        }
    }

    // --- REAL GEMINI COACH ENGINE COUPLING ---
    fun triggerCoachUpdate(customPrompt: String? = null) {
        viewModelScope.launch {
            _isCoachLoading.value = true
            _aiCoachAdvice.value = "Consulting the Gemini Team Growth algorithms... please wait..."
            
            val activeCount = allUsers.value.count { it.status == "Active" }
            val inactiveCount = allUsers.value.count { it.status != "Active" }
            val prospectsCount = allProspects.value.size
            val done = todayActivity.value?.contactsDone ?: 0
            val total = 5 // standard targets

            val advice = GeminiService.generateCoachAdvice(
                currentUserRole = currentUser.value.role,
                activeMemberCount = activeCount,
                inactiveMemberCount = inactiveCount,
                prospectsCount = prospectsCount,
                todayCompletedTasks = done,
                todayTotalTasks = total,
                supportRequiredCount = allSupportRequests.value.count { it.status == "Pending" },
                customPrompt = customPrompt
            )
            _aiCoachAdvice.value = advice
            _isCoachLoading.value = false
        }
    }
}
