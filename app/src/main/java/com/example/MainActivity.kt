package com.example

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.*
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.DirectSellerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                DirectSellerApp()
            }
        }
    }
}

@Composable
fun DirectSellerApp(
    viewModel: DirectSellerViewModel = viewModel()
) {
    val context = LocalContext.current
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val allProspectsByVm by viewModel.allProspects.collectAsStateWithLifecycle()
    val allAppointments by viewModel.allAppointments.collectAsStateWithLifecycle()
    val allSupportRequests by viewModel.allSupportRequests.collectAsStateWithLifecycle()
    val todayActivity by viewModel.todayActivity.collectAsStateWithLifecycle()
    val yesterdayBacklog by viewModel.yesterdayBacklogValue.collectAsStateWithLifecycle()
    val aiCoachAdvice by viewModel.aiCoachAdvice.collectAsStateWithLifecycle()
    val isCoachLoading by viewModel.isCoachLoading.collectAsStateWithLifecycle()
    val xpPoints by viewModel.xpPoints.collectAsStateWithLifecycle()

    var activeTab by remember { mutableIntStateOf(0) } // 0: Dashboard, 1: CRM, 2: AI Coach, 3: Network

    // Bottom Sheet dialog states
    var showAddProspectDialog by remember { mutableStateOf(false) }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showScheduleAppointmentDialog by remember { mutableStateOf(false) }
    var selectedProspectForAppointment by remember { mutableStateOf<ProspectEntity?>(null) }
    var showStatusChangeDialog by remember { mutableStateOf<ProspectEntity?>(null) }
    var showRoleSimulatorDialog by remember { mutableStateOf(false) }

    // System Downline Level helper (hides uplines from view)
    val visibleUsers = remember(allUsers, currentUser) {
        if (currentUser.role == "Master Owner") {
            allUsers
        } else {
            // Only show users created under this user (parentId matches, or downstream)
            val downline = mutableSetOf<String>()
            fun collectDownline(uid: String) {
                allUsers.filter { it.parentId == uid }.forEach { child ->
                    if (!downline.contains(child.id)) {
                        downline.add(child.id)
                        collectDownline(child.id)
                    }
                }
            }
            collectDownline(currentUser.id)
            allUsers.filter { it.id == currentUser.id || downline.contains(it.id) }
        }
    }

    val visibleProspects = remember(allProspectsByVm, currentUser) {
        if (currentUser.role == "Master Owner") {
            allProspectsByVm
        } else {
            // Find visible user IDs first
            val userIds = visibleUsers.map { it.id }.toSet()
            allProspectsByVm.filter { userIds.contains(it.assignedLeaderId) }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            CustomBottomNavigationBar(
                activeTab = activeTab,
                onTabSelected = { 
                    activeTab = it 
                    if (it == 2 && aiCoachAdvice.startsWith("Loading")) {
                        viewModel.triggerCoachUpdate()
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0F172A), // Dark slate blue
                            Color(0xFF1E1B4B)  // Dark deep violet
                        )
                    )
                )
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Panel
                AppHeader(
                    currentUser = currentUser,
                    xpPoints = xpPoints,
                    onRoleChangeClick = { showRoleSimulatorDialog = true }
                )

                // Main Section Transitions
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (activeTab) {
                        0 -> DashboardScreen(
                            viewModel = viewModel,
                            currentUser = currentUser,
                            allUsers = visibleUsers,
                            prospects = visibleProspects,
                            supportRequests = allSupportRequests,
                            todayActivity = todayActivity,
                            yesterdayBacklog = yesterdayBacklog,
                            onLogMetric = { type -> viewModel.incrementTodayMetric(type, 1) },
                            onLogMetricMinus = { type -> viewModel.incrementTodayMetric(type, -1) },
                            onAcceptSupport = { id -> viewModel.acceptSupportRequest(id) },
                            onDeclineSupport = { id -> viewModel.declineSupportRequest(id) }
                        )
                        1 -> CRMScreen(
                            prospects = visibleProspects,
                            leaders = visibleUsers.filter { it.role != "Team Member" },
                            onAddProspectClick = { showAddProspectDialog = true },
                            onDeleteProspect = { id -> viewModel.deleteProspect(id) },
                            onScheduleAppointment = { p ->
                                selectedProspectForAppointment = p
                                showScheduleAppointmentDialog = true
                            },
                            onStatusChangeClick = { p -> showStatusChangeDialog = p },
                            onRequestSupport = { p, type, leaderId ->
                                viewModel.requestDirectSupport(p, type, leaderId)
                                Toast.makeText(context, "Support request sent to leader!", Toast.LENGTH_SHORT).show()
                            }
                        )
                        2 -> AICoachScreen(
                            advice = aiCoachAdvice,
                            isLoading = isCoachLoading,
                            onRefreshAdvice = { viewModel.triggerCoachUpdate() }
                        )
                        3 -> TeamNetworkScreen(
                            currentUser = currentUser,
                            team = visibleUsers,
                            onAddMemberClick = { showAddMemberDialog = true },
                            onDeleteMember = { id -> viewModel.deleteUser(id) },
                            onToggleStatus = { user, status -> viewModel.updateUserStatus(user, status) }
                        )
                    }
                }
            }

            // --- FULL FLOATING ACTION SHEET MODALS ---

            if (showRoleSimulatorDialog) {
                RoleSimulatorDialog(
                    allUsers = allUsers,
                    currentRole = currentUser,
                    onSelectUser = {
                        viewModel.switchCurrentUser(it)
                        showRoleSimulatorDialog = false
                    },
                    onDismiss = { showRoleSimulatorDialog = false }
                )
            }

            if (showAddProspectDialog) {
                AddProspectDialog(
                    onAdd = { name, mobile, location, status ->
                        viewModel.addNewProspect(name, mobile, location, status)
                        showAddProspectDialog = false
                    },
                    onDismiss = { showAddProspectDialog = false }
                )
            }

            if (showAddMemberDialog) {
                AddMemberDialog(
                    currentUserRole = currentUser.role,
                    onAdd = { name, role ->
                        viewModel.createDownlineUser(name, role)
                        showAddMemberDialog = false
                    },
                    onDismiss = { showAddMemberDialog = false }
                )
            }

            if (showScheduleAppointmentDialog) {
                val p = selectedProspectForAppointment
                if (p != null) {
                    ScheduleAppointmentDialog(
                        prospect = p,
                        leaders = visibleUsers.filter { it.role != "Team Member" },
                        onSchedule = { date, time, loc, type, purpose, support, leaderId, notes ->
                            viewModel.scheduleAppointment(
                                prospectId = p.id,
                                prospectName = p.name,
                                date = date,
                                time = time,
                                location = loc,
                                meetingType = type,
                                purpose = purpose,
                                supportRequired = support,
                                assignedLeaderId = leaderId,
                                notes = notes
                            )
                            showScheduleAppointmentDialog = false
                            selectedProspectForAppointment = null
                        },
                        onDismiss = { 
                            showScheduleAppointmentDialog = false
                            selectedProspectForAppointment = null
                        }
                    )
                }
            }

            if (showStatusChangeDialog != null) {
                val p = showStatusChangeDialog!!
                StatusChangeDialog(
                    prospect = p,
                    onSave = { newStatus, notes ->
                        viewModel.changeProspectStatus(p.id, newStatus, notes)
                        showStatusChangeDialog = null
                    },
                    onDismiss = { showStatusChangeDialog = null }
                )
            }
        }
    }
}

// --- COMPOSE WIDGETS ---

@Composable
fun AppHeader(
    currentUser: UserEntity,
    xpPoints: Int,
    onRoleChangeClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "DIRECT SELLER SUPPORT",
                fontSize = 11.sp,
                color = Color(0xFFF59E0B),
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = currentUser.name,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF3B82F6))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = currentUser.role,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            // XP Indicator
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0x3310B981)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = "XP",
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$xpPoints XP",
                        color = Color(0xFF34D399),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            // Quick-Toggle Role Emulator
            IconButton(
                onClick = onRoleChangeClick,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFFFF59E0B).copy(alpha = 0.15f))
            ) {
                Icon(
                    imageVector = Icons.Default.ManageAccounts,
                    contentDescription = "Simulate role",
                    tint = Color(0xFFF59E0B)
                )
            }
        }
    }
}

@Composable
fun DashboardScreen(
    viewModel: DirectSellerViewModel,
    currentUser: UserEntity,
    allUsers: List<UserEntity>,
    prospects: List<ProspectEntity>,
    supportRequests: List<SupportRequestEntity>,
    todayActivity: DailyActivityEntity?,
    yesterdayBacklog: Int,
    onLogMetric: (String) -> Unit,
    onLogMetricMinus: (String) -> Unit,
    onAcceptSupport: (String) -> Unit,
    onDeclineSupport: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Carry forward & Core Vitals
        item {
            CarryForwardAlertCard(
                yesterdayBacklog = yesterdayBacklog,
                onAddBacklog = { viewModel.modifyBacklog(1) },
                onMinusBacklog = { viewModel.modifyBacklog(-1) }
            )
        }

        // daily discipline metrics
        item {
            DailyDisciplineCard(
                today = todayActivity,
                backlog = yesterdayBacklog,
                onIncrement = onLogMetric,
                onDecrement = onLogMetricMinus
            )
        }

        // Leader Action Center (Role levels of Direct Seller onwards can request, Leader levels resolve)
        item {
            LeaderActionCenter(
                currentUser = currentUser,
                allUsers = allUsers,
                prospects = prospects,
                supportRequests = supportRequests,
                onAccept = onAcceptSupport,
                onDecline = onDeclineSupport
            )
        }

        // Quick Training Schedule Panel
        item {
            TrainingCalendarWidget()
        }

        // Hindi Motivational Quote Carousel
        item {
            HindiMotivationWidget()
        }
    }
}

@Composable
fun CarryForwardAlertCard(
    yesterdayBacklog: Int,
    onAddBacklog: () -> Unit,
    onMinusBacklog: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7).copy(alpha = 0.95f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF59E0B)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Carry forward alert",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DISCIPLINE BACKLOG (Carry Forward)",
                    color = Color(0xFF78350F),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (yesterdayBacklog > 0) 
                        "Kal ke target ke $yesterdayBacklog activities pending hain! Target complete karein." 
                        else "No backlog! All clear.",
                    color = Color(0xFF92400E),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
                )
            }
            
            // Increment/Decrement carry forward for simulation
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMinusBacklog) {
                    Icon(imageVector = Icons.Default.Remove, contentDescription = "Sub backlog", tint = Color(0xFF78350F))
                }
                Text(text = "$yesterdayBacklog", color = Color(0xFF78350F), fontWeight = FontWeight.Bold)
                IconButton(onClick = onAddBacklog) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "Add backlog", tint = Color(0xFF78350F))
                }
            }
        }
    }
}

@Composable
fun DailyDisciplineCard(
    today: DailyActivityEntity?,
    backlog: Int,
    onIncrement: (String) -> Unit,
    onDecrement: (String) -> Unit
) {
    if (today == null) return

    val totalAchievements = today.contactsDone + today.plansDone + today.followUpsDone + today.supportDone + today.trainingDone
    // Standard goal is 2 contacts, 2 plans, 2 followups, 1 support, 1 training = 8 total daily target actions
    val baseTotalTarget = 8
    val grossTotalTarget = baseTotalTarget + backlog
    val progressPercent = if (grossTotalTarget > 0) (totalAchievements.toFloat() / grossTotalTarget).coerceIn(0f, 1f) else 1f

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0x1F22D3EE)),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color(0x3322D3EE))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DAILY ACCOUNTABILITY DISCIPLINE",
                        fontSize = 10.sp,
                        color = Color(0xFF22D3EE),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Today's Discipline Checklist",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF22D3EE).copy(alpha = 0.2f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${(progressPercent * 100).toInt()}% Done",
                        color = Color(0xFF22D3EE),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            // Performance Progress Line
            LinearProgressIndicator(
                progress = { progressPercent },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = Color(0xFF22D3EE),
                trackColor = Color(0xFF1E293B)
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Logged: $totalAchievements / $grossTotalTarget active tasks (Backlog added: +$backlog)",
                color = Color.LightGray,
                fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Task Checkers Grid Row
            DisciplineTargetRow(title = "1st Touch Contacts (Goal: 2)", current = today.contactsDone, onInc = { onIncrement("contacts") }, onDec = { onDecrement("contacts") })
            DisciplineTargetRow(title = "Plan Previews (Goal: 2)", current = today.plansDone, onInc = { onIncrement("plans") }, onDec = { onDecrement("plans") })
            DisciplineTargetRow(title = "Lifecycle Follow-ups (Goal: 2)", current = today.followUpsDone, onInc = { onIncrement("followups") }, onDec = { onDecrement("followups") })
            DisciplineTargetRow(title = "Downline Support (Goal: 1)", current = today.supportDone, onInc = { onIncrement("support") }, onDec = { onDecrement("support") })
            DisciplineTargetRow(title = "Training & Education (Goal: 1)", current = today.trainingDone, onInc = { onIncrement("training") }, onDec = { onDecrement("training") })
        }
    }
}

@Composable
fun DisciplineTargetRow(
    title: String,
    current: Int,
    onInc: () -> Unit,
    onDec: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (current >= 1) Icons.Default.CheckCircle else Icons.Outlined.Circle,
                tint = if (current >= 1) Color(0xFF10B981) else Color.Gray,
                contentDescription = "Status",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onDec,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(imageVector = Icons.Default.RemoveCircleOutline, contentDescription = "Decrement", tint = Color.LightGray, modifier = Modifier.size(20.dp))
            }
            Text(
                text = "$current",
                color = if (current >= 1) Color.White else Color.Gray,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            IconButton(
                onClick = onInc,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(imageVector = Icons.Default.AddCircle, contentDescription = "Increment", tint = Color(0xFF22D3EE), modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
fun LeaderActionCenter(
    currentUser: UserEntity,
    allUsers: List<UserEntity>,
    prospects: List<ProspectEntity>,
    supportRequests: List<SupportRequestEntity>,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit
) {
    val pendingRequests = remember(supportRequests, currentUser) {
        if (currentUser.role == "Master Owner") {
            supportRequests
        } else {
            // Find downline member IDs
            val downlineIds = allUsers.map { it.id }.toSet()
            // Requests assigned to me or requested by my downlines
            supportRequests.filter { it.status == "Pending" && (downlineIds.contains(it.requesterId) || currentUser.role == "Master Leader" || currentUser.role == "Leader") }
        }
    }

    val leaderAlertProspects = remember(prospects) {
        prospects.filter { it.status == "Leader Support Required" }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0x0FFF59E0B)),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color(0x33FF59E0B))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.OfflineBolt,
                    contentDescription = "Leader Icon",
                    tint = Color(0xFFF59E0B)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "LEADER ACTION CENTER",
                        fontSize = 10.sp,
                        color = Color(0xFFF59E0B),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Support Alerts & Approvals",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (pendingRequests.isEmpty() && leaderAlertProspects.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "🎉 Awesome! Koi support requests ya pending objections nahi hai.",
                        color = Color.Gray,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // Pending support list
                if (pendingRequests.isNotEmpty()) {
                    Text(
                        text = "Pending Downline Alerts:",
                        color = Color(0xFFF59E0B),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    pendingRequests.forEach { req ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0x1AFFFFFF)),
                            border = BorderStroke(1.dp, Color(0x10FFFFFF))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = req.prospectName,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFFFEF3C7))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = req.type.uppercase(),
                                            color = Color(0xFF78350F),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }

                                Text(
                                    text = "Requested by: ${req.requesterName} (${req.requesterRole})",
                                    color = Color.LightGray,
                                    fontSize = 11.sp
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { onDecline(req.id) },
                                        colors = ButtonDefaults.textButtonColors(contentColor = Color.Red)
                                    ) {
                                        Text("Ignore", fontSize = 11.sp)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = { onAccept(req.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text("Assist Now", fontSize = 11.sp, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrainingCalendarWidget() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0x118B5CF6)),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color(0x228B5CF6))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = "School",
                    tint = Color(0xFFA78BFA)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "UPLINE TRAINING CALENDAR",
                        fontSize = 10.sp,
                        color = Color(0xFFA78BFA),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Succeed & Learn Sessions",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            TrainingRow(title = "Core Duplication Mastery Session", time = "Today, 08:30 PM", speaker = "Amit Sharma (Master Leader)", status = "Live Soon")
            TrainingRow(title = "Objection Handling & Closing", time = "Tomorrow, 07:00 PM", speaker = "Rajesh Kapoor (Gold Elite)", status = "Scheduled")
        }
    }
}

@Composable
fun TrainingRow(title: String, time: String, speaker: String, status: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("Host: $speaker • $time", color = Color.Gray, fontSize = 11.sp)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (status == "Live Soon") Color(0x22EF4444) else Color(0x22FFFFFF))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = status,
                color = if (status == "Live Soon") Color(0xFFEF4444) else Color.LightGray,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun HindiMotivationWidget() {
    val quotes = listOf(
        "\" कंसिस्टेंसी ही राजा है! हर रोज 2 प्लान दिखाना ही कामयाबी की चाबी है। \"" to "Discipline Rule",
        "\" कोई प्रोस्पेक्ट मना करे तो घबराएं मत, S.W. rule याद रखें: Some will, Some won't, So what? Someone is waiting! \"" to "Mindset Rule",
        "\" डुप्लिकेशन का मतलब है कि वही काम करें जो आपकी डाउनलाइन भी आसानी से बिना सिखाए कॉपी कर सके। \"" to "Sales Rule",
        "\" लीडर वो नहीं जो सिर्फ ऑर्डर दे, लीडर वो है जो खुद पहले काम कर के दिखाता है। \"" to "Leadership Rule"
    )

    var index by remember { mutableIntStateOf(0) }
    val (quote, tag) = quotes[index]

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clickable { index = (index + 1) % quotes.size },
        colors = CardDefaults.cardColors(containerColor = Color(0x1F10B981)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0x3310B981))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.FormatQuote,
                    contentDescription = "Quotes",
                    tint = Color(0xFF34D399)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tag.uppercase(),
                    color = Color(0xFF34D399),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = quote,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "💡 Tap content to switch quotes",
                color = Color.Gray,
                fontSize = 9.sp
            )
        }
    }
}

// --- TAB 1: CRM LEAD LIFE CYCLE AND APPOINTMENTS ---

@Composable
fun CRMScreen(
    prospects: List<ProspectEntity>,
    leaders: List<UserEntity>,
    onAddProspectClick: () -> Unit,
    onDeleteProspect: (String) -> Unit,
    onScheduleAppointment: (ProspectEntity) -> Unit,
    onStatusChangeClick: (ProspectEntity) -> Unit,
    onRequestSupport: (ProspectEntity, String, String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }

    val filteredList = remember(prospects, searchQuery, selectedFilter) {
        prospects.filter {
            val matchesSearch = it.name.contains(searchQuery, ignoreCase = true) || it.location.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "All" -> true
                "Active Pipeline" -> it.status != "Joined" && it.status != "Not Interested"
                "Hot Prospects" -> it.status == "Leader Support Required" || it.status == "Follow-Up Required"
                "Joined 🎉" -> it.status == "Joined"
                "Need Help" -> it.status == "Leader Support Required"
                else -> true
            }
            matchesSearch && matchesFilter
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Toolbar with search & Rapid prospect add
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search Prospects...", color = Color.Gray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF22D3EE),
                    unfocusedBorderColor = Color.DarkGray
                ),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = Color.Gray) },
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Button(
                onClick = onAddProspectClick,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22D3EE)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(54.dp)
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Add", tint = Color.Black)
            }
        }

        // Horizontal filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Active Pipeline", "Hot Prospects", "Joined 🎉", "Need Help").forEach { filter ->
                val isSelected = selectedFilter == filter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isSelected) Color(0xFF22D3EE) else Color(0x22FFFFFF))
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = filter,
                        color = if (isSelected) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Group, contentDescription = "Empty", tint = Color.DarkGray, modifier = Modifier.size(62.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No prospects found in this pipeline segment.", color = Color.Gray, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredList, key = { it.id }) { prospect ->
                    ProspectItemCard(
                        prospect = prospect,
                        leaders = leaders,
                        onDeleteProspect = onDeleteProspect,
                        onScheduleAppointment = { onScheduleAppointment(prospect) },
                        onStatusChange = { onStatusChangeClick(prospect) },
                        onRequestSupport = { type, leaderId -> onRequestSupport(prospect, type, leaderId) }
                    )
                }
            }
        }
    }
}

@Composable
fun ProspectItemCard(
    prospect: ProspectEntity,
    leaders: List<UserEntity>,
    onDeleteProspect: (String) -> Unit,
    onScheduleAppointment: () -> Unit,
    onStatusChange: () -> Unit,
    onRequestSupport: (String, String) -> Unit
) {
    val context = LocalContext.current
    var expandedActions by remember { mutableStateOf(false) }
    var showRequestSupportDialog by remember { mutableStateOf(false) }

    // Colors match Status
    val statusColor = when (prospect.status) {
        "Joined" -> Color(0xFF10B981)
        "Leader Support Required" -> Color(0xFFEF4444)
        "Follow-Up Required" -> Color(0xFFF59E0B)
        "Not Interested" -> Color.DarkGray
        else -> Color(0xFF3B82F6)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expandedActions = !expandedActions },
        colors = CardDefaults.cardColors(containerColor = Color(0x11FFFFFF)),
        border = BorderStroke(1.dp, Color(0x15FFFFFF)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = prospect.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "📍 ${prospect.location} • 📞 ${prospect.mobile}",
                        color = Color.LightGray,
                        fontSize = 11.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusColor.copy(alpha = 0.2f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = prospect.status.uppercase(),
                        color = statusColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Last Response: ${prospect.response}",
                color = Color.Gray,
                fontSize = 12.sp
            )

            // Dynamic Action drawer when card clicked
            AnimatedVisibility(visible = expandedActions) {
                Column {
                    Divider(color = Color(0x10FFFFFF), modifier = Modifier.padding(vertical = 10.dp))
                    
                    Text(
                        text = "History Timeline: ${prospect.historyString.replace(",", " ➔ ")}",
                        color = Color(0xFF67E8F9),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Launch real calling intents
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = {
                                    try {
                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${prospect.mobile}"))
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Cannot open dialer: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF3B82F6).copy(alpha = 0.2f))
                                    .size(38.dp)
                            ) {
                                Icon(Icons.Default.Call, contentDescription = "Call", tint = Color(0xFF3B82F6), modifier = Modifier.size(18.dp))
                            }

                            // WhatsApp intent with customized multi-level-marketing greeting in Hindi/English
                            IconButton(
                                onClick = {
                                    try {
                                        val cleanNumber = prospect.mobile.replace(" ", "").replace("+", "")
                                        val greet = "Namaskar Ji ${prospect.name}, Direct Selling Business Plan discussion ke baare mein humari baat hui thi. Hum milkar start kar sakte hain! Aap kab free hain details clear karne ke liye? Plan slides yahan hain: https://bit.ly/direct-selling-intro"
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            data = Uri.parse("https://api.whatsapp.com/send?phone=$cleanNumber&text=${Uri.encode(greet)}")
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "WhatsApp can't handle this intent.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981).copy(alpha = 0.2f))
                                    .size(38.dp)
                            ) {
                                Icon(Icons.Default.Message, contentDescription = "WhatsApp", tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                            }
                        }

                        // Status change, Appointment booking, and leader request buttons
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(
                                onClick = { showRequestSupportDialog = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFF59E0B))
                            ) {
                                Text("Request Leader", fontSize = 11.sp)
                            }

                            Button(
                                onClick = onScheduleAppointment,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text("Schedule Meeting", fontSize = 11.sp, color = Color.White)
                            }

                            Button(
                                onClick = onStatusChange,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF374151)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text("Update Status", fontSize = 11.sp, color = Color.White)
                            }
                        }
                    }

                    // Bottom extra deletes
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(onClick = { onDeleteProspect(prospect.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove Lead", tint = Color.Red.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }

    if (showRequestSupportDialog) {
        RequestSupportSelectionDialog(
            prospect = prospect,
            leaders = leaders,
            onRequest = { type, leaderId ->
                onRequestSupport(type, leaderId)
                showRequestSupportDialog = false
            },
            onDismiss = { showRequestSupportDialog = false }
        )
    }
}

// --- TAB 2: CO-MENTOR AI COACH WITH REAL GEMINI NETWORK ACTION ---

@Composable
fun AICoachScreen(
    advice: String,
    isLoading: Boolean,
    onRefreshAdvice: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Hero visual
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Color(0xFF22D3EE).copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Psychology,
                contentDescription = "AI Coach",
                tint = Color(0xFF22D3EE),
                modifier = Modifier.size(42.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "DIRECT SELLER AI COACH",
            fontSize = 18.sp,
            color = Color.White,
            fontWeight = FontWeight.Black
        )
        Text(
            text = "AI-powered downline tactical coach guidance",
            color = Color.Gray,
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0x11FFFFFF)),
            border = BorderStroke(1.dp, Color(0x15FFFFFF)),
            shape = RoundedCornerShape(20.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                if (isLoading) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = Color(0xFF22D3EE))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Analyzing pipeline metrics...",
                            color = Color.LightGray,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = advice,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 22.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = onRefreshAdvice,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22D3EE)),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Sync, contentDescription = "Sync", tint = Color.Black)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Get Strategic Coach Advice", color = Color.Black, fontWeight = FontWeight.Black)
            }
        }
    }
}

// --- TAB 3: TEAM MANAGEMENT & INACTIVE TRACKERS WITH MULTI-LEVEL ALERTS ---

@Composable
fun TeamNetworkScreen(
    currentUser: UserEntity,
    team: List<UserEntity>,
    onAddMemberClick: () -> Unit,
    onDeleteMember: (String) -> Unit,
    onToggleStatus: (UserEntity, String) -> Unit
) {
    var inactiveFilterTab by remember { mutableIntStateOf(0) } // 0: All, 1: 3 Days, 2: 7 Days, 3: 15+ Days

    // Simulation of inactive status based on roles/ids:
    // Rajesh has been inactive for 3 days, Vikram for 7, Preeti for 15+ etc.
    val filteredTeamList = remember(team, inactiveFilterTab) {
        team.filter {
            when (inactiveFilterTab) {
                0 -> true
                1 -> it.name.contains("Rajesh") || it.name.contains("Vikram") || it.name.contains("Neha") // Simulated 3 day lazy
                2 -> it.name.contains("Sonia") || it.name.contains("Karan") // Simulated 7 day lazy
                3 -> it.name.contains("Anjali") || it.name.contains("Surender") // Simulated 15+ day critical lazy
                else -> true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "MY DOWNLINE TEAM MATRIX",
                    fontSize = 10.sp,
                    color = Color(0xFFF59E0B),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Succeed Together Hierarchy",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black
                )
            }

            // Only specific leader levels may create other downlines
            if (currentUser.role != "Team Member" && currentUser.role != "Direct Seller") {
                Button(
                    onClick = onAddMemberClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add downline", tint = Color.Black)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Member", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Multi-level inactive Tracker buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("All Network", "3 Days Inactive", "7 Days Inactive", "15+ Days Alert").forEachIndexed { index, title ->
                val isSelected = inactiveFilterTab == index
                val tabBgColor = when (index) {
                    1 -> Color(0xFFF59E0B)
                    2 -> Color(0xFFEF4444)
                    3 -> Color(0xFFDC2626)
                    else -> Color(0xFF3B82F6)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) tabBgColor else Color(0x15FFFFFF))
                        .clickable { inactiveFilterTab = index }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (isSelected) Color.White else Color.Gray,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filteredTeamList.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text("Nobody matches this status alert level currently.", color = Color.Gray)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredTeamList, key = { it.id }) { member ->
                    TeamMemberItemCard(
                        member = member,
                        onDelete = { onDeleteMember(member.id) },
                        onToggleBlock = { 
                            val nextS = if (member.status == "Active") "Blocked" else "Active"
                            onToggleStatus(member, nextS)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun TeamMemberItemCard(
    member: UserEntity,
    onDelete: () -> Unit,
    onToggleBlock: () -> Unit
) {
    val context = LocalContext.current
    var isExpanded by remember { mutableStateOf(false) }

    val statusColor = if (member.status == "Active") Color(0xFF10B981) else Color.Red

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { isExpanded = !isExpanded },
        colors = CardDefaults.cardColors(containerColor = Color(0x11FFFFFF)),
        border = BorderStroke(1.dp, Color(0x15FFFFFF))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF3B82F6).copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = member.name.take(1),
                            color = Color(0xFF3B82F6),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(member.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(member.role, color = Color.Gray, fontSize = 11.sp)
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusColor.copy(alpha = 0.2f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(member.status, color = statusColor, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Divider(color = Color(0x10FFFFFF))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Consistent duplicator target progress log tracking is saved locally. Send direct motivation triggers to assist performance.",
                        color = Color.LightGray,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Quick messaging motivation button
                        Button(
                            onClick = {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        data = Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode("Hello ${member.name}! Daily discipline log sheet check. Team growth details hum core session mein discuss karenge. Let's do 2 sales presentation today!")}")
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Cannot open WhatsApp link.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Text("Send Motivation", fontSize = 11.sp, color = Color.White)
                        }

                        // Block and delete simulation
                        Row {
                            TextButton(onClick = onToggleBlock) {
                                Text(if (member.status == "Active") "Block User" else "Unalter Block", color = Color(0xFFF59E0B), fontSize = 11.sp)
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(onClick = onDelete) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete User", tint = Color.Red.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- TAB-NAVIGATION GLASS PANEL BAR ---

@Composable
fun CustomBottomNavigationBar(
    activeTab: Int,
    onTabSelected: (Int) -> Unit
) {
    NavigationBar(
        containerColor = Color(0xFF0F172A).copy(alpha = 0.95f),
        modifier = Modifier
            .navigationBarsPadding()
            .height(58.dp)
            .shadow(12.dp),
        tonalElevation = 8.dp
    ) {
        val tabs = listOf(
            Triple(0, "Dashboard", Icons.Default.Dashboard),
            Triple(1, "Prospects", Icons.Default.ContactPage),
            Triple(2, "AI Coach", Icons.Default.Psychology),
            Triple(3, "Hierarchy", Icons.Default.Group)
        )

        tabs.forEach { (index, title, icon) ->
            val isSelected = activeTab == index
            NavigationBarItem(
                selected = isSelected,
                onClick = { onTabSelected(index) },
                icon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (isSelected) Color(0xFF22D3EE) else Color.Gray,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = { 
                    Text(
                        title, 
                        fontSize = 9.sp, 
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) Color(0xFF22D3EE) else Color.Gray
                    ) 
                },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = Color(0xFF22D3EE).copy(alpha = 0.15f)
                )
            )
        }
    }
}

// --- FULL FORM DIALOG SPECIFICATIONS ---

@Composable
fun RoleSimulatorDialog(
    allUsers: List<UserEntity>,
    currentRole: UserEntity,
    onSelectUser: (UserEntity) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Switch Active User Profile (Simulator)", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column {
                Text(
                    text = "Aap network marketing hierarchy roles filter verify karne ke liye alag identity select karein:",
                    color = Color.LightGray,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(allUsers) { user ->
                        val isCurrent = user.id == currentRole.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectUser(user) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(user.name, color = if (isCurrent) Color(0xFFF59E0B) else Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(user.role, color = Color.Gray, fontSize = 11.sp)
                            }
                            if (isCurrent) {
                                Icon(Icons.Default.Check, contentDescription = "Active", tint = Color(0xFFF59E0B))
                            }
                        }
                        Divider(color = Color(0x0FFFFFFF))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.White)
            }
        },
        containerColor = Color(0xFF1E293B),
        titleContentColor = Color.White,
        textContentColor = Color.White
    )
}

@Composable
fun AddProspectDialog(
    onAdd: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("New Contact") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New CRM Prospect", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Prospect Name") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Mobile/Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Location (Delhi, Pune etc.)") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && mobile.isNotBlank()) {
                        onAdd(name, mobile, location, status)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22D3EE))
            ) {
                Text("Create Prospect", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.White)
            }
        },
        containerColor = Color(0xFF1E293B),
        titleContentColor = Color.White,
        textContentColor = Color.White
    )
}

@Composable
fun AddMemberDialog(
    currentUserRole: String,
    onAdd: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf("Team Member") }

    // Hierarchy limitation: Users can only create roles below them
    val allowedRoles = remember(currentUserRole) {
        when (currentUserRole) {
            "Master Owner" -> listOf("Master Leader", "Leader", "Senior Direct Seller", "Direct Seller", "Team Member")
            "Master Leader" -> listOf("Leader", "Senior Direct Seller", "Direct Seller", "Team Member")
            "Leader" -> listOf("Senior Direct Seller", "Direct Seller", "Team Member")
            "Senior Direct Seller" -> listOf("Direct Seller", "Team Member")
            else -> listOf("Team Member")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Downline Team Member", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Member Name") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )

                Text("Select Role Level:", color = Color.Gray, fontSize = 12.sp)

                Column {
                    allowedRoles.forEach { role ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedRole = role }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selectedRole == role, onClick = { selectedRole = role })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(role, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onAdd(name, selectedRole) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
            ) {
                Text("Add Team Member", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.White)
            }
        },
        containerColor = Color(0xFF1E293B),
        titleContentColor = Color.White,
        textContentColor = Color.White
    )
}

@Composable
fun ScheduleAppointmentDialog(
    prospect: ProspectEntity,
    leaders: List<UserEntity>,
    onSchedule: (String, String, String, String, String, Boolean, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var date by remember { mutableStateOf("2026-06-20") }
    var time by remember { mutableStateOf("04:30 PM") }
    var location by remember { mutableStateOf("") }
    var meetingType by remember { mutableStateOf("Online") }
    var purpose by remember { mutableStateOf("Objection & Closing") }
    var supportRequired by remember { mutableStateOf(false) }
    var selectedLeaderId by remember { mutableStateOf(leaders.firstOrNull()?.id ?: "") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Appointment: ${prospect.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )

                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it },
                    label = { Text("Time (e.g. 05:00 PM)") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Meeting Location (Online Zoom/Cafe)") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )

                Text("Meeting Type:", color = Color.Gray, fontSize = 12.sp)
                Row {
                    listOf("Online", "Offline").forEach { t ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { meetingType = t }.padding(end = 16.dp)
                        ) {
                            RadioButton(selected = meetingType == t, onClick = { meetingType = t })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(t, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }

                // Support toggle
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = supportRequired, onCheckedChange = { supportRequired = it })
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Upline Leader Support Required?", color = Color.White)
                }

                if (supportRequired) {
                    Text("Choose Leader:", color = Color.Gray, fontSize = 12.sp)
                    leaders.forEach { l ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { selectedLeaderId = l.id }.padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = selectedLeaderId == l.id, onClick = { selectedLeaderId = l.id })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("${l.name} (${l.role})", color = Color.White, fontSize = 13.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Objection Notes") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSchedule(date, time, location, meetingType, purpose, supportRequired, selectedLeaderId, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6))
            ) {
                Text("Confirm Meeting", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.White)
            }
        },
        containerColor = Color(0xFF1E293B),
        titleContentColor = Color.White,
        textContentColor = Color.White
    )
}

@Composable
fun StatusChangeDialog(
    prospect: ProspectEntity,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedStatus by remember { mutableStateOf(prospect.status) }
    var notes by remember { mutableStateOf("") }

    val lifecycles = listOf(
        "New Contact", "Appointment Fixed", "Plan Scheduled", "Plan Presented", 
        "Interested", "Thinking", "Need More Information", "Follow-Up Required", 
        "Leader Support Required", "Joined", "Not Interested"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Prospect Status", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Aap simple status select karein automatic timeline and history maintain hogi.",
                    color = Color.LightGray,
                    fontSize = 12.sp
                )

                Column {
                    lifecycles.forEach { s ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedStatus = s }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = selectedStatus == s, onClick = { selectedStatus = s })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Updates/Response Notes") },
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedStatus, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22D3EE))
            ) {
                Text("Save Status Change", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.White)
            }
        },
        containerColor = Color(0xFF1E293B),
        titleContentColor = Color.White,
        textContentColor = Color.White
    )
}

@Composable
fun RequestSupportSelectionDialog(
    prospect: ProspectEntity,
    leaders: List<UserEntity>,
    onRequest: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedType by remember { mutableStateOf("Closing Support") }
    var selectedLeaderId by remember { mutableStateOf(leaders.firstOrNull()?.id ?: "") }

    val options = listOf("Closing Support", "Plan Presentation Support", "Objection Handling", "Training Alignment")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Request Upline Leader Support", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select Support Category:", color = Color.Gray, fontSize = 12.sp)

                Column {
                    options.forEach { opt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedType = opt }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = selectedType == opt, onClick = { selectedType = opt })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(opt, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }

                Text("Choose Target Leader:", color = Color.Gray, fontSize = 12.sp)

                Column {
                    leaders.forEach { l ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedLeaderId = l.id }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = selectedLeaderId == l.id, onClick = { selectedLeaderId = l.id })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("${l.name} (${l.role})", color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onRequest(selectedType, selectedLeaderId) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
            ) {
                Text("Request Assistance", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.White)
            }
        },
        containerColor = Color(0xFF1E293B),
        titleContentColor = Color.White,
        textContentColor = Color.White
    )
}
