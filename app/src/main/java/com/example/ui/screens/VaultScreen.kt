package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import com.example.data.DecryptedVaultRecord
import com.example.data.VaultCategory
import com.example.data.VaultDocumentEntity
import com.example.data.VaultFolderEntity
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.AsimUiState

@Composable
fun VaultScreen(
    state: AsimUiState,
    onRequestFaceUnlock: () -> Unit,
    onCreateFolder: (String, VaultCategory, Boolean) -> Unit,
    onToggleFolderLock: (VaultFolderEntity) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onSaveRecord: (String?, String?, VaultCategory, String, String, Boolean) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onImportDocument: (Uri, String?, VaultCategory, Boolean) -> Unit,
    onExportDocument: (VaultDocumentEntity, Uri) -> Unit,
    onRenameDocument: (VaultDocumentEntity, String) -> Unit,
    onToggleDocumentSensitive: (VaultDocumentEntity) -> Unit,
    onDeleteDocument: (VaultDocumentEntity) -> Unit,
) {
    val user = state.activeUser ?: return
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<VaultCategory?>(null) }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }

    var showAddRecordDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<DecryptedVaultRecord?>(null) }
    var showAddFolderDialog by remember { mutableStateOf(false) }
    var renamingDoc by remember { mutableStateOf<VaultDocumentEntity?>(null) }
    var pendingExportDoc by remember { mutableStateOf<VaultDocumentEntity?>(null) }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                onImportDocument(uri, selectedFolderId, selectedCategory ?: VaultCategory.PERSONAL, true)
            }
        },
    )

    val photoImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onImportDocument(uri, selectedFolderId, selectedCategory ?: VaultCategory.PERSONAL, true)
            }
        },
    )

    val createExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
        onResult = { uri ->
            val doc = pendingExportDoc
            if (uri != null && doc != null) {
                onExportDocument(doc, uri)
            }
            pendingExportDoc = null
        },
    )

    val filteredRecords = remember(state.records, searchQuery, selectedCategory, selectedFolderId) {
        state.records.filter { rec ->
            val matchesCat = selectedCategory == null || rec.entity.category == selectedCategory?.name
            val matchesFolder = selectedFolderId == null || rec.entity.folderId == selectedFolderId
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                rec.entity.title.lowercase().contains(q) ||
                (state.isVaultUnlocked && rec.decryptedContent.lowercase().contains(q))
            matchesCat && matchesFolder && matchesQuery
        }
    }

    val filteredDocs = remember(state.documents, searchQuery, selectedCategory, selectedFolderId) {
        state.documents.filter { doc ->
            val matchesCat = selectedCategory == null || doc.category == selectedCategory?.name
            val matchesFolder = selectedFolderId == null || doc.folderId == selectedFolderId
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() || doc.displayName.lowercase().contains(q)
            matchesCat && matchesFolder && matchesQuery
        }
    }

    CyberGridBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Vault Lock & Storage Header
            item {
                GlassCard(borderColor = if (state.isVaultUnlocked) EmeraldVerified.copy(alpha = 0.5f) else GoldAccent.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("PERSONAL DIGITAL VAULT", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                            Text(
                                if (state.isVaultUnlocked) "Decrypted Session (${state.vaultUnlockRemainingSeconds}s)"
                                else "Vault Locked — Sensitive Content Masked",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                        }
                        if (!state.isVaultUnlocked) {
                            Button(
                                onClick = onRequestFaceUnlock,
                                modifier = Modifier.testTag("vault_unlock_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            ) {
                                Text("Unlock")
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val pct = (state.userStorageBytes.toFloat() / user.storageQuotaBytes.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { pct },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                        color = ElectricCyan,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Encrypted Storage: ${formatStorageSize(state.userStorageBytes)} / ${formatStorageSize(user.storageQuotaBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }

            // Search + Category Filters
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search encrypted records & files...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vault_search_input"),
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("All") },
                        )
                    }
                    items(VaultCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat.label) },
                        )
                    }
                }
            }

            // Private Folders Shelf
            item {
                SectionHeader("Private Folders", "Organize and lock confidential folders") {
                    TextButton(
                        onClick = { showAddFolderDialog = true },
                        modifier = Modifier.testTag("vault_add_folder_button"),
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Folder", color = ElectricCyan)
                    }
                }
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.folders, key = { it.id }) { folder ->
                        val isSelected = selectedFolderId == folder.id
                        GlassCard(
                            modifier = Modifier
                                .width(205.dp)
                                .clickable {
                                    if (folder.isLocked && !state.isVaultUnlocked) {
                                        onRequestFaceUnlock()
                                    } else {
                                        selectedFolderId = if (isSelected) null else folder.id
                                    }
                                },
                            borderColor = if (isSelected) ElectricCyan else if (folder.isLocked) GoldAccent.copy(alpha = 0.55f) else SubtleBorder,
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (folder.isLocked) Icons.Rounded.FolderOff else Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = if (folder.isLocked) GoldAccent else ElectricCyan,
                                )
                                Row {
                                    IconButton(
                                        onClick = {
                                            if (!state.isVaultUnlocked) onRequestFaceUnlock() else onToggleFolderLock(folder)
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            if (folder.isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                            contentDescription = "Toggle folder lock",
                                            tint = GoldAccent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteFolder(folder.id) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete folder",
                                            tint = CrimsonAlert,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(folder.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
                            Text(
                                if (folder.isLocked) "Locked Folder" else folder.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }

            // Encrypted Records Section
            item {
                SectionHeader("Encrypted Records", "${filteredRecords.size} stored entries") {
                    Button(
                        onClick = {
                            editingRecord = null
                            showAddRecordDialog = true
                        },
                        modifier = Modifier.testTag("vault_add_record_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Record")
                    }
                }
            }

            if (filteredRecords.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            "No encrypted records in this view yet. Add personal IDs, emergency contacts, academic credentials, or employment notes.",
                            color = TextSecondary,
                        )
                    }
                }
            } else {
                items(filteredRecords, key = { it.entity.id }) { item ->
                    val rec = item.entity
                    GlassCard(borderColor = if (rec.isSensitive) VioletGlow.copy(alpha = 0.45f) else SubtleBorder) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(rec.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                    if (rec.isSensitive) {
                                        StatusPill("SENSITIVE", GoldAccent)
                                    }
                                }
                                Text(rec.category, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                            }
                            if (state.isVaultUnlocked) {
                                Row {
                                    IconButton(onClick = {
                                        editingRecord = item
                                        showAddRecordDialog = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit record", tint = ElectricCyan)
                                    }
                                    IconButton(onClick = { onDeleteRecord(rec.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete record", tint = CrimsonAlert)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(item.decryptedContent, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }

            // Encrypted Document Manager Section
            item {
                SectionHeader("Document Manager", "AES-256-GCM encrypted private files")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { openDocLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f).testTag("vault_upload_doc_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = VioletGlow),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload File")
                    }
                    OutlinedButton(
                        onClick = {
                            photoImportLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f).testTag("vault_upload_photo_button"),
                        border = BorderStroke(1.dp, ElectricCyan),
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Photo", color = ElectricCyan)
                    }
                }
            }

            if (filteredDocs.isEmpty()) {
                item {
                    GlassCard {
                        Text(
                            "No private documents uploaded yet. Files are encrypted immediately with Android Keystore before saving.",
                            color = TextSecondary,
                        )
                    }
                }
            } else {
                items(filteredDocs, key = { it.id }) { doc ->
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "${formatStorageSize(doc.sizeBytes)} • ${doc.mimeType}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                                Text(
                                    "SHA-256: ${doc.sha256Checksum.take(16)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                )
                            }
                            if (doc.isSensitive) StatusPill("LOCKED", GoldAccent)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (!state.isVaultUnlocked) {
                                        onRequestFaceUnlock()
                                    } else {
                                        pendingExportDoc = doc
                                        createExportLauncher.launch(doc.displayName)
                                    }
                                },
                                modifier = Modifier.testTag("doc_export_button"),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Export")
                            }
                            OutlinedButton(onClick = { renamingDoc = doc }) {
                                Text("Rename")
                            }
                            IconButton(onClick = { onToggleDocumentSensitive(doc) }) {
                                Icon(
                                    if (doc.isSensitive) Icons.Rounded.VerifiedUser else Icons.Rounded.Shield,
                                    contentDescription = "Toggle sensitivity",
                                    tint = GoldAccent,
                                )
                            }
                            IconButton(onClick = { onDeleteDocument(doc) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete document", tint = CrimsonAlert)
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddRecordDialog) {
        val init = editingRecord
        var title by remember { mutableStateOf(init?.entity?.title ?: "") }
        var content by remember { mutableStateOf(if (init != null && state.isVaultUnlocked) init.decryptedContent else "") }
        var category by remember {
            mutableStateOf(
                enumValues<VaultCategory>().firstOrNull { it.name == init?.entity?.category }
                    ?: selectedCategory
                    ?: VaultCategory.PERSONAL
            )
        }
        var isSensitive by remember { mutableStateOf(init?.entity?.isSensitive ?: true) }

        AlertDialog(
            onDismissRequest = { showAddRecordDialog = false },
            containerColor = DeepNavySurface,
            title = { Text(if (init == null) "Encrypt New Record" else "Edit Vault Record", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Record Title (e.g. Passport, Emergency Contact)") },
                        modifier = Modifier.fillMaxWidth().testTag("record_title_input"),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(VaultCategory.entries) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Private Details (AES-256-GCM encrypted)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("record_content_input"),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isSensitive, onCheckedChange = { isSensitive = it })
                        Text("Require verification lock for this record", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveRecord(init?.entity?.id, selectedFolderId, category, title, content, isSensitive)
                        showAddRecordDialog = false
                    },
                    modifier = Modifier.testTag("record_save_button"),
                ) { Text("Encrypt & Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRecordDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showAddFolderDialog) {
        var name by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf(VaultCategory.PERSONAL) }
        var locked by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showAddFolderDialog = false },
            containerColor = DeepNavySurface,
            title = { Text("Create Private Folder", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder Name") })
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(VaultCategory.entries) { item ->
                            FilterChip(selected = cat == item, onClick = { cat = item }, label = { Text(item.label) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = locked, onCheckedChange = { locked = it })
                        Text("Lock folder behind identity verification", color = TextPrimary)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateFolder(name, cat, locked)
                    showAddFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showAddFolderDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (renamingDoc != null) {
        val target = renamingDoc!!
        var newName by remember { mutableStateOf(target.displayName) }
        AlertDialog(
            onDismissRequest = { renamingDoc = null },
            containerColor = DeepNavySurface,
            title = { Text("Rename Document", color = TextPrimary) },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("File Name") }) },
            confirmButton = {
                Button(onClick = {
                    onRenameDocument(target, newName)
                    renamingDoc = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingDoc = null }) { Text("Cancel") }
            },
        )
    }
}
