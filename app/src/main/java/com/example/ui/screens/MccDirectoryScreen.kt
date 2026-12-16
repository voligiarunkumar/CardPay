package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.merchant.MccMapping
import com.example.domain.merchant.MerchantSpendCategory
import com.example.ui.theme.JetBrainsMono

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MccDirectoryScreen(
    mccMappings: List<MccMapping>,
    onBack: () -> Unit,
    onSaveMcc: (code: String, categoryName: String, spendCategory: MerchantSpendCategory, onComplete: (Boolean) -> Unit) -> Unit,
    onDeleteMcc: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var editingMapping by remember { mutableStateOf<MccMapping?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(mccMappings, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            mccMappings
        } else {
            mccMappings.filter {
                it.code.contains(q, ignoreCase = true) ||
                    it.categoryName.contains(q, ignoreCase = true) ||
                    it.spendCategory.label.contains(q, ignoreCase = true)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mcc_directory_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("mcc_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingMapping = null
                    showAddDialog = true
                },
                modifier = Modifier.testTag("mcc_add_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add MCC mapping")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp)
                    .align(Alignment.TopCenter)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    label = { Text("Search MCC code or category") },
                    placeholder = { Text("e.g. 5411, Grocery, Pharmacy") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("mcc_search_input")
                )

                Text(
                    text = "${filtered.size} stored MCC codes (configurable & stored offline)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = filtered,
                        key = { it.code }
                    ) { mapping ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mcc_row_${mapping.code}"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = mapping.code,
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = mapping.categoryName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = mapping.spendCategory.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (mapping.isCustom) {
                                            Text(
                                                text = "• Custom",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        editingMapping = mapping
                                        showAddDialog = true
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit MCC ${mapping.code}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (mapping.isCustom) {
                                    IconButton(
                                        onClick = { onDeleteMcc(mapping.code) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete custom MCC ${mapping.code}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditMccDialog(
            existing = editingMapping,
            onDismiss = {
                showAddDialog = false
                editingMapping = null
            },
            onSave = { code, name, spendCat ->
                onSaveMcc(code, name, spendCat) { ok ->
                    if (ok) {
                        showAddDialog = false
                        editingMapping = null
                    }
                }
            }
        )
    }
}

@Composable
private fun AddEditMccDialog(
    existing: MccMapping?,
    onDismiss: () -> Unit,
    onSave: (code: String, categoryName: String, spendCategory: MerchantSpendCategory) -> Unit
) {
    var codeText by remember(existing) { mutableStateOf(existing?.code ?: "") }
    var nameText by remember(existing) { mutableStateOf(existing?.categoryName ?: "") }
    var selectedSpend by remember(existing) {
        mutableStateOf(existing?.spendCategory ?: MerchantSpendCategory.GENERAL)
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add MCC Mapping" else "Edit MCC ${existing.code}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { input ->
                        codeText = input.filter { it.isDigit() }.take(4)
                        errorMsg = null
                    },
                    enabled = existing == null,
                    label = { Text("4-Digit MCC Code *") },
                    placeholder = { Text("e.g. 5411") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mcc_input_code")
                )
                OutlinedTextField(
                    value = nameText,
                    onValueChange = {
                        nameText = it
                        errorMsg = null
                    },
                    label = { Text("Business Category Name *") },
                    placeholder = { Text("e.g. Grocery Stores and Supermarkets") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mcc_input_name")
                )
                Text(
                    text = "Reward Spend Group",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MerchantSpendCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedSpend == cat,
                            onClick = { selectedSpend = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                errorMsg?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (codeText.length != 4 || codeText == "0000") {
                        errorMsg = "Enter a valid 4-digit MCC (0000 is reserved for personal QRs)."
                        return@Button
                    }
                    if (nameText.trim().length < 2) {
                        errorMsg = "Enter a descriptive business category name."
                        return@Button
                    }
                    onSave(codeText, nameText.trim(), selectedSpend)
                },
                modifier = Modifier.testTag("mcc_save_btn")
            ) {
                Text("Save MCC")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
