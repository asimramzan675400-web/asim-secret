package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.AsimUiState

@Composable
fun DashboardScreen(
    state: AsimUiState,
    onOpenVault: () -> Unit,
    onOpenFaceVerify: () -> Unit,
    onLockVault: () -> Unit,
    onOpenSecurityCenter: () -> Unit,
    onSaveStudentRecord: (StudentRecordEntity) -> Unit,
    onSaveTeacherRecord: (TeacherRecordEntity) -> Unit,
    onSaveEmployeeRecord: (EmployeeRecordEntity) -> Unit,
    onAdminStatusChange: (String, AccountStatus) -> Unit,
    onAdminRoleChange: (String, AccountCategory) -> Unit,
    onAdminEmergencyAudit: (String, String) -> Unit,
) {
    val user = state.activeUser ?: return
    val role = state.activeCategory

    var showStudentEditor by remember { mutableStateOf(false) }
    var showTeacherEditor by remember { mutableStateOf(false) }
    var showEmployeeEditor by remember { mutableStateOf(false) }
    var emergencyTargetUser by remember { mutableStateOf<UserAccountEntity?>(null) }

    CyberGridBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Identity & Vault Lock Banner
            item {
                GlassCard(
                    borderColor = if (state.isVaultUnlocked) EmeraldVerified.copy(alpha = 0.55f) else GoldAccent.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            StatusPill(
                                text = role.label.uppercase(),
                                color = ElectricCyan,
                                icon = Icons.Rounded.Badge,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(user.fullName, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                            Text("${user.organizationName} • ${user.city}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            StatusPill(
                                text = if (state.isVaultUnlocked) "UNLOCKED (${state.vaultUnlockRemainingSeconds}s)" else "VAULT LOCKED",
                                color = if (state.isVaultUnlocked) EmeraldVerified else GoldAccent,
                                icon = if (state.isVaultUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = if (state.isVaultUnlocked) onOpenVault else onOpenFaceVerify,
                            modifier = Modifier.weight(1f).testTag("dashboard_primary_vault_cta"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                if (state.isVaultUnlocked) Icons.Rounded.FolderSpecial else Icons.Rounded.FaceRetouchingNatural,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isVaultUnlocked) "Open Vault" else "Verify Identity")
                        }
                        if (state.isVaultUnlocked) {
                            OutlinedButton(
                                onClick = onLockVault,
                                modifier = Modifier.testTag("dashboard_lock_now_button"),
                                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Lock Now", color = GoldAccent)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onOpenSecurityCenter,
                                border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Security", color = VioletGlow)
                            }
                        }
                    }
                }
            }

            // Metrics Summary Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassCard(modifier = Modifier.weight(1f), borderColor = ElectricBlue.copy(alpha = 0.4f)) {
                        Text("SECURITY SCORE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Spacer(Modifier.height(4.dp))
                        Text("${state.securityScore}%", style = MaterialTheme.typography.displayMedium, color = EmeraldVerified)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { state.securityScore / 100f },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = EmeraldVerified,
                        )
                    }
                    GlassCard(modifier = Modifier.weight(1f), borderColor = VioletGlow.copy(alpha = 0.4f)) {
                        Text("ENCRYPTED STORAGE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Spacer(Modifier.height(4.dp))
                        Text(formatStorageSize(state.userStorageBytes), style = MaterialTheme.typography.titleLarge, color = ElectricCyan)
                        Text("${state.records.size} records • ${state.documents.size} files", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }

            // Role-Specific Portal Section
            when (role) {
                AccountCategory.STUDENT -> {
                    item {
                        SectionHeader("Student Academic Portal", "Enrollment, certificates & academic records") {
                            TextButton(onClick = { showStudentEditor = true }) {
                                Text("Edit", color = ElectricCyan)
                            }
                        }
                    }
                    item {
                        val stu = state.studentRecord
                        GlassCard(borderColor = GoldAccent.copy(alpha = 0.45f)) {
                            Text(stu?.institutionName ?: user.organizationName, style = MaterialTheme.typography.titleMedium, color = GoldAccent)
                            Spacer(Modifier.height(6.dp))
                            PortalInfoRow("Student ID", stu?.studentCode ?: "Pending")
                            PortalInfoRow("Program", stu?.program ?: "Not set")
                            PortalInfoRow("Semester", stu?.semester ?: "Not set")
                            PortalInfoRow("GPA / Standing", stu?.gpa ?: "Not set")
                            PortalInfoRow("Enrollment", stu?.enrollmentStatus ?: "Active")
                        }
                    }
                }

                AccountCategory.TEACHER -> {
                    item {
                        SectionHeader("Teacher & Faculty Portal", "Credentials, department & employment info") {
                            TextButton(onClick = { showTeacherEditor = true }) {
                                Text("Edit", color = ElectricCyan)
                            }
                        }
                    }
                    item {
                        val tea = state.teacherRecord
                        GlassCard(borderColor = VioletGlow.copy(alpha = 0.45f)) {
                            Text(tea?.institutionName ?: user.organizationName, style = MaterialTheme.typography.titleMedium, color = VioletGlow)
                            Spacer(Modifier.height(6.dp))
                            PortalInfoRow("Faculty Code", tea?.facultyCode ?: "Pending")
                            PortalInfoRow("Title", tea?.academicTitle ?: "Educator")
                            PortalInfoRow("Department", tea?.department ?: "Not set")
                            PortalInfoRow("Specialization", tea?.specialization ?: "Not set")
                        }
                    }
                }

                AccountCategory.EMPLOYEE -> {
                    item {
                        SectionHeader("Employee Portal", "Organization credentials & clearance") {
                            TextButton(onClick = { showEmployeeEditor = true }) {
                                Text("Edit", color = ElectricCyan)
                            }
                        }
                    }
                    item {
                        val emp = state.employeeRecord
                        GlassCard(borderColor = ElectricBlue.copy(alpha = 0.45f)) {
                            Text(emp?.organizationName ?: user.organizationName, style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                            Spacer(Modifier.height(6.dp))
                            PortalInfoRow("Employee ID", emp?.employeeCode ?: "Pending")
                            PortalInfoRow("Job Title", emp?.jobTitle ?: "Not set")
                            PortalInfoRow("Department", emp?.department ?: "Not set")
                            PortalInfoRow("Clearance", emp?.clearanceLevel ?: "Standard Vault")
                        }
                    }
                }

                AccountCategory.SCHOOL_ADMIN,
                AccountCategory.COLLEGE_ADMIN,
                AccountCategory.UNIVERSITY_ADMIN,
                AccountCategory.ORGANIZATION -> {
                    item {
                        SectionHeader(
                            title = "${role.label} Portal",
                            subtitle = "Authorized directory for ${user.organizationName} (metadata only)",
                        )
                    }
                    if (state.organizationMembers.isEmpty()) {
                        item {
                            GlassCard {
                                Text("No other members registered under ${user.organizationName} yet.", color = TextSecondary)
                            }
                        }
                    } else {
                        items(state.organizationMembers, key = { it.id }) { member ->
                            GlassCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(member.fullName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text("${member.email} • ${member.category}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    }
                                    StatusPill(
                                        text = member.status,
                                        color = if (member.status == AccountStatus.ACTIVE.name) EmeraldVerified else AmberWarning,
                                    )
                                }
                            }
                        }
                    }
                }

                AccountCategory.SUPER_ADMIN -> {
                    val users = state.allUsersMetadata
                    val activeCount = users.count { it.status == AccountStatus.ACTIVE.name }
                    val pendingCount = users.count { it.status == AccountStatus.PENDING.name }
                    val suspendedCount = users.count { it.status == AccountStatus.SUSPENDED.name }
                    val studentCount = users.count { it.category == AccountCategory.STUDENT.name }
                    val teacherCount = users.count { it.category == AccountCategory.TEACHER.name }
                    val orgCount = users.count {
                        it.category in listOf(
                            AccountCategory.ORGANIZATION.name,
                            AccountCategory.SCHOOL_ADMIN.name,
                            AccountCategory.COLLEGE_ADMIN.name,
                            AccountCategory.UNIVERSITY_ADMIN.name,
                        )
                    }

                    item {
                        SectionHeader(
                            title = "Super Administrator Command",
                            subtitle = "Platform governance • Zero automatic access to private user data",
                        )
                    }

                    item {
                        GlassCard(borderColor = GoldAccent.copy(alpha = 0.55f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                AdminMetric("TOTAL", users.size.toString(), ElectricCyan)
                                AdminMetric("ACTIVE", activeCount.toString(), EmeraldVerified)
                                AdminMetric("PENDING", pendingCount.toString(), AmberWarning)
                                AdminMetric("SUSPENDED", suspendedCount.toString(), CrimsonAlert)
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                AdminMetric("STUDENTS", studentCount.toString(), TextPrimary)
                                AdminMetric("TEACHERS", teacherCount.toString(), TextPrimary)
                                AdminMetric("ORGS", orgCount.toString(), TextPrimary)
                                AdminMetric("STORAGE", formatStorageSize(state.totalPlatformStorageBytes), GoldAccent)
                            }
                            Spacer(Modifier.height(10.dp))
                            StatusPill(
                                text = "PRIVACY BARRIER ACTIVE: USER VAULTS ENCRYPTED BY OWNER KEYS",
                                color = EmeraldVerified,
                                icon = Icons.Rounded.VerifiedUser,
                            )
                        }
                    }

                    item {
                        Text("Account Governance Directory", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }

                    items(users, key = { it.id }) { target ->
                        var roleMenuOpen by remember { mutableStateOf(false) }
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(target.fullName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(target.email, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    Text("${target.category} • ${target.organizationName}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                }
                                StatusPill(
                                    text = target.status,
                                    color = when (target.status) {
                                        AccountStatus.ACTIVE.name -> EmeraldVerified
                                        AccountStatus.SUSPENDED.name -> CrimsonAlert
                                        else -> AmberWarning
                                    },
                                )
                            }
                            if (target.id != user.id) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (target.status != AccountStatus.ACTIVE.name) {
                                        OutlinedButton(onClick = { onAdminStatusChange(target.id, AccountStatus.ACTIVE) }) {
                                            Text("Activate", color = EmeraldVerified)
                                        }
                                    } else {
                                        OutlinedButton(onClick = { onAdminStatusChange(target.id, AccountStatus.SUSPENDED) }) {
                                            Text("Suspend", color = CrimsonAlert)
                                        }
                                    }
                                    Box {
                                        OutlinedButton(onClick = { roleMenuOpen = true }) {
                                            Text("Role", color = ElectricCyan)
                                        }
                                        DropdownMenu(expanded = roleMenuOpen, onDismissRequest = { roleMenuOpen = false }) {
                                            AccountCategory.entries.forEach { cat ->
                                                DropdownMenuItem(
                                                    text = { Text(cat.label) },
                                                    onClick = {
                                                        roleMenuOpen = false
                                                        onAdminRoleChange(target.id, cat)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    OutlinedButton(onClick = { emergencyTargetUser = target }) {
                                        Text("Audit Req", color = GoldAccent)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text("Recent Platform Security Events", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    items(state.platformSecurityEvents.take(8), key = { it.id }) { ev ->
                        GlassCard {
                            Text("${ev.eventType} • ${ev.severity}", style = MaterialTheme.typography.labelMedium, color = GoldAccent)
                            Text(ev.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }

                AccountCategory.PERSONAL_USER -> {
                    item {
                        SectionHeader("Personal Vault Summary", "Private categories & quick actions")
                    }
                    item {
                        GlassCard {
                            Text(
                                "Your personal vault isolates personal addresses, identity numbers, emergency contacts, and confidential documents behind AES-256-GCM encryption.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }

            // Recent Security Alerts Preview
            item {
                SectionHeader("Recent Notifications", "${state.unreadNotificationCount} unread") {
                    TextButton(onClick = onOpenSecurityCenter) {
                        Text("Security Center", color = ElectricCyan)
                    }
                }
            }
            if (state.notifications.isEmpty()) {
                item {
                    GlassCard {
                        Text("No notifications yet.", color = TextSecondary)
                    }
                }
            } else {
                items(state.notifications.take(3), key = { it.id }) { notif ->
                    GlassCard(borderColor = if (!notif.isRead) ElectricBlue.copy(alpha = 0.6f) else SubtleBorder) {
                        Text(notif.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showStudentEditor) {
        val current = state.studentRecord ?: StudentRecordEntity(
            userId = user.id,
            institutionName = user.organizationName,
            studentCode = "STU-${user.id.take(6).uppercase()}",
            program = "",
            semester = "",
            gpa = "",
            enrollmentStatus = "Active",
        )
        var inst by remember { mutableStateOf(current.institutionName) }
        var code by remember { mutableStateOf(current.studentCode) }
        var prog by remember { mutableStateOf(current.program) }
        var sem by remember { mutableStateOf(current.semester) }
        var gpa by remember { mutableStateOf(current.gpa) }

        AlertDialog(
            onDismissRequest = { showStudentEditor = false },
            containerColor = DeepNavySurface,
            title = { Text("Edit Student Record", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = inst, onValueChange = { inst = it }, label = { Text("Institution") })
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Student ID") })
                    OutlinedTextField(value = prog, onValueChange = { prog = it }, label = { Text("Program / Degree") })
                    OutlinedTextField(value = sem, onValueChange = { sem = it }, label = { Text("Semester / Year") })
                    OutlinedTextField(value = gpa, onValueChange = { gpa = it }, label = { Text("GPA / Standing") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveStudentRecord(current.copy(institutionName = inst, studentCode = code, program = prog, semester = sem, gpa = gpa))
                    showStudentEditor = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showStudentEditor = false }) { Text("Cancel") }
            },
        )
    }

    if (showTeacherEditor) {
        val current = state.teacherRecord ?: TeacherRecordEntity(
            userId = user.id,
            institutionName = user.organizationName,
            facultyCode = "FAC-${user.id.take(6).uppercase()}",
            department = "",
            academicTitle = "",
            specialization = "",
        )
        var inst by remember { mutableStateOf(current.institutionName) }
        var code by remember { mutableStateOf(current.facultyCode) }
        var dept by remember { mutableStateOf(current.department) }
        var title by remember { mutableStateOf(current.academicTitle) }
        var spec by remember { mutableStateOf(current.specialization) }

        AlertDialog(
            onDismissRequest = { showTeacherEditor = false },
            containerColor = DeepNavySurface,
            title = { Text("Edit Faculty Record", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = inst, onValueChange = { inst = it }, label = { Text("Institution") })
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Faculty Code") })
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Academic Title") })
                    OutlinedTextField(value = dept, onValueChange = { dept = it }, label = { Text("Department") })
                    OutlinedTextField(value = spec, onValueChange = { spec = it }, label = { Text("Specialization") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveTeacherRecord(current.copy(institutionName = inst, facultyCode = code, academicTitle = title, department = dept, specialization = spec))
                    showTeacherEditor = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTeacherEditor = false }) { Text("Cancel") }
            },
        )
    }

    if (showEmployeeEditor) {
        val current = state.employeeRecord ?: EmployeeRecordEntity(
            userId = user.id,
            organizationName = user.organizationName,
            employeeCode = "EMP-${user.id.take(6).uppercase()}",
            jobTitle = "",
            department = "",
            clearanceLevel = "Standard Vault",
        )
        var org by remember { mutableStateOf(current.organizationName) }
        var code by remember { mutableStateOf(current.employeeCode) }
        var job by remember { mutableStateOf(current.jobTitle) }
        var dept by remember { mutableStateOf(current.department) }
        var clear by remember { mutableStateOf(current.clearanceLevel) }

        AlertDialog(
            onDismissRequest = { showEmployeeEditor = false },
            containerColor = DeepNavySurface,
            title = { Text("Edit Employee Record", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = org, onValueChange = { org = it }, label = { Text("Organization") })
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Employee ID") })
                    OutlinedTextField(value = job, onValueChange = { job = it }, label = { Text("Job Title") })
                    OutlinedTextField(value = dept, onValueChange = { dept = it }, label = { Text("Department") })
                    OutlinedTextField(value = clear, onValueChange = { clear = it }, label = { Text("Clearance Level") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveEmployeeRecord(current.copy(organizationName = org, employeeCode = code, jobTitle = job, department = dept, clearanceLevel = clear))
                    showEmployeeEditor = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEmployeeEditor = false }) { Text("Cancel") }
            },
        )
    }

    if (emergencyTargetUser != null) {
        val target = emergencyTargetUser!!
        var justification by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { emergencyTargetUser = null },
            containerColor = DeepNavySurface,
            title = { Text("Emergency Access Governance", color = GoldAccent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Logging an emergency governance notice for ${target.email}. All actions are permanently recorded in audit logs and the user is notified. Private encrypted keys remain owner-bound.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    OutlinedTextField(
                        value = justification,
                        onValueChange = { justification = it },
                        label = { Text("Legal / Operational Justification") },
                        minLines = 2,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAdminEmergencyAudit(target.id, justification)
                    emergencyTargetUser = null
                }) { Text("Log Audit Notice") }
            },
            dismissButton = {
                TextButton(onClick = { emergencyTargetUser = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PortalInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AdminMetric(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
