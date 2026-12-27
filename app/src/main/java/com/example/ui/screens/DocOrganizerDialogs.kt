package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DocFolderEntity
import com.example.data.local.OrganizedDocEntity
import com.example.data.repository.PendingImportDoc
import com.example.ui.DuplicateConflictState
import com.example.ui.components.StatusPill
import com.example.util.DocOrganizerHelper
import com.example.util.FolderSuggestion
import com.example.util.Formatters

@Composable
fun ImportDocumentDialog(
    pending: PendingImportDoc,
    queueRemaining: Int,
    folders: List<DocFolderEntity>,
    folderPaths: Map<Long, String>,
    suggestions: List<FolderSuggestion>,
    defaultFolderId: Long?,
    isBusy: Boolean,
    onCreateFolderQuick: (String, Long?) -> Unit,
    onConfirm: (newName: String, folderId: Long?, suggestedPath: List<String>?) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = remember(pending.originalName) { DocOrganizerHelper.extractExtension(pending.originalName) }
    var baseName by remember(pending.uri, pending.originalName) {
        mutableStateOf(DocOrganizerHelper.extractBaseName(pending.originalName))
    }
    var selectedFolderId by remember(pending.uri) { mutableStateOf(defaultFolderId) }
    var selectedSuggestedPath by remember(pending.uri) { mutableStateOf<List<String>?>(null) }
    var showQuickFolder by remember { mutableStateOf(false) }
    var quickFolderName by remember { mutableStateOf("") }
    val validationError = remember(baseName, pending.originalName) {
        DocOrganizerHelper.validateDocumentName(baseName, pending.originalName)
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Save Document",
                    modifier = Modifier.weight(1f)
                )
                if (queueRemaining > 1) {
                    StatusPill(
                        text = "1 of $queueRemaining",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${pending.sourceLabel} · ${if (pending.sizeBytes > 0) Formatters.formatBytes(pending.sizeBytes) else "Unknown size"} · Copied privately to Vanishly",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Smart Rename input with preserved extension badge
                OutlinedTextField(
                    value = baseName,
                    onValueChange = { baseName = it },
                    label = { Text("Document name") },
                    singleLine = true,
                    isError = validationError != null,
                    supportingText = {
                        Text(
                            validationError ?: if (ext.isNotEmpty()) "Extension .$ext is preserved automatically" else "Original document is never modified"
                        )
                    },
                    trailingIcon = if (ext.isNotEmpty()) {
                        {
                            StatusPill(
                                text = ".$ext",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_rename_input")
                )

                // On-device Smart Folder Suggestions
                if (suggestions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_auto_awesome),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Suggested folders (on-device)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            suggestions.forEach { sug ->
                                val isChosen = if (sug.folderId != null) {
                                    selectedFolderId == sug.folderId && selectedSuggestedPath == null
                                } else {
                                    selectedSuggestedPath == sug.pathSegments
                                }
                                FilterChip(
                                    selected = isChosen,
                                    onClick = {
                                        if (sug.folderId != null) {
                                            selectedFolderId = sug.folderId
                                            selectedSuggestedPath = null
                                        } else {
                                            selectedFolderId = null
                                            selectedSuggestedPath = sug.pathSegments
                                        }
                                    },
                                    label = { Text(sug.displayPath, maxLines = 1) }
                                )
                            }
                        }
                    }
                }

                // Target folder selection
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Destination folder",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { showQuickFolder = !showQuickFolder }) {
                            Text(if (showQuickFolder) "Cancel" else "+ New Folder")
                        }
                    }
                    if (showQuickFolder) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = quickFolderName,
                                onValueChange = { quickFolderName = it },
                                label = { Text("Folder name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (quickFolderName.isNotBlank()) {
                                        onCreateFolderQuick(quickFolderName.trim(), selectedFolderId)
                                        quickFolderName = ""
                                        showQuickFolder = false
                                    }
                                }
                            ) { Text("Add") }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedFolderId == null && selectedSuggestedPath == null,
                            onClick = {
                                selectedFolderId = null
                                selectedSuggestedPath = null
                            },
                            label = { Text("Main (Unfiled)") }
                        )
                        folders.forEach { folder ->
                            FilterChip(
                                selected = selectedFolderId == folder.id && selectedSuggestedPath == null,
                                onClick = {
                                    selectedFolderId = folder.id
                                    selectedSuggestedPath = null
                                },
                                label = { Text(folderPaths[folder.id] ?: folder.name, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(baseName, selectedFolderId, selectedSuggestedPath) },
                enabled = validationError == null && !isBusy,
                modifier = Modifier.testTag("import_confirm_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Skip") }
        }
    )
}

@Composable
fun DuplicateConflictDialog(
    conflict: DuplicateConflictState,
    onReplace: () -> Unit,
    onKeepBoth: () -> Unit,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        shape = RoundedCornerShape(22.dp),
        title = { Text("File already exists") },
        text = {
            Text(
                "\"${conflict.targetDisplayName}\" already exists in this folder " +
                    "(${Formatters.formatBytes(conflict.existing.sizeBytes)}). " +
                    "Choose whether to keep both copies or replace the existing file."
            )
        },
        confirmButton = {
            Button(onClick = onKeepBoth) { Text("Keep Both") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCancel) { Text("Cancel") }
                TextButton(onClick = onReplace) {
                    Text("Replace", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}

@Composable
fun FolderNameDialog(
    title: String,
    initialName: String = "",
    confirmLabel: String = "Create",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val error = remember(name) { DocOrganizerHelper.validateFolderName(name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Folder name") },
                placeholder = { Text("e.g. DBMS, 6th Semester, Notes") },
                singleLine = true,
                isError = name.isNotEmpty() && error != null,
                supportingText = {
                    if (name.isNotEmpty() && error != null) Text(error)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("folder_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim()) },
                enabled = error == null
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RenameDocDialog(
    doc: OrganizedDocEntity,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = remember(doc.displayName) { DocOrganizerHelper.extractExtension(doc.displayName) }
    var baseName by remember(doc.id, doc.displayName) {
        mutableStateOf(DocOrganizerHelper.extractBaseName(doc.displayName))
    }
    val error = remember(baseName, doc.displayName) {
        DocOrganizerHelper.validateDocumentName(baseName, doc.displayName)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Rename Document") },
        text = {
            OutlinedTextField(
                value = baseName,
                onValueChange = { baseName = it },
                label = { Text("New name") },
                singleLine = true,
                isError = error != null,
                supportingText = {
                    Text(error ?: if (ext.isNotEmpty()) "Extension .$ext is kept automatically" else "")
                },
                trailingIcon = if (ext.isNotEmpty()) {
                    {
                        StatusPill(
                            text = ".$ext",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                } else null,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(baseName) },
                enabled = error == null
            ) { Text("Rename") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun FolderPickerDialog(
    title: String,
    folders: List<DocFolderEntity>,
    folderPaths: Map<Long, String>,
    actionLabel: String,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text(title) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FolderPickRow(
                        label = "Main (Unfiled)",
                        subtitle = "Root document list",
                        onClick = { onPick(null) }
                    )
                }
                items(folders, key = { it.id }) { folder ->
                    FolderPickRow(
                        label = folder.name,
                        subtitle = folderPaths[folder.id] ?: folder.name,
                        onClick = { onPick(folder.id) }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            TextButton(onClick = { onPick(null) }) { Text(actionLabel) }
        }
    )
}

@Composable
private fun FolderPickRow(
    label: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_folder_open),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun DocInfoDialog(
    doc: OrganizedDocEntity,
    folderPath: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Document Info") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("Name", doc.displayName)
                InfoRow("Type", doc.docType)
                InfoRow("MIME", doc.mimeType)
                InfoRow("Size", Formatters.formatBytes(doc.sizeBytes))
                InfoRow("Folder", folderPath)
                InfoRow("Imported", Formatters.formatDateTime(doc.importedAtMillis))
                val displaySource = remember(doc.sourceLabel) {
                    when {
                        doc.sourceLabel.contains("Cleaner", ignoreCase = true) -> "Cleaner"
                        doc.sourceLabel.contains("Share", ignoreCase = true) -> "Shared"
                        else -> doc.sourceLabel
                    }
                }
                InfoRow("Source", displaySource)
                InfoRow("Storage", "On Device (Vanishly)")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(76.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun DeleteDocsConfirmDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Delete $count imported document(s)?") },
        text = {
            Text(
                "This removes the organized copy stored inside Vanishly. " +
                    "Your original document is never touched."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) { Text("Delete") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
