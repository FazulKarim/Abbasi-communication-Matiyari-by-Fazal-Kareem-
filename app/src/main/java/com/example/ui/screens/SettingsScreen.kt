package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.ShopSnapshot
import com.example.viewmodel.ShopViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    snapshot: ShopSnapshot,
    viewModel: ShopViewModel,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val profile = snapshot.profile

    var shopName by remember(profile.shopName) { mutableStateOf(profile.shopName) }
    var tagline by remember(profile.tagline) { mutableStateOf(profile.tagline) }
    var address by remember(profile.address) { mutableStateOf(profile.address) }
    var phone by remember(profile.phone) { mutableStateOf(profile.phone) }
    var logoFileName by remember(profile.logoFileName) { mutableStateOf(profile.logoFileName) }
    var pinEnabled by remember(profile.pinEnabled) { mutableStateOf(profile.pinEnabled) }
    var pinCode by remember(profile.pinCode) { mutableStateOf(profile.pinCode) }

    val recycleItems = remember(snapshot) { viewModel.computeRecycleBin(snapshot) }
    var deleteForeverEntry by remember { mutableStateOf<RecycleBinEntry?>(null) }

    // SAF JSON Backup Export
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = ImageAndExportUtils.buildJsonBackup(
                    context = context,
                    profile = snapshot.profile,
                    phones = snapshot.phones,
                    purchases = snapshot.purchases,
                    sales = snapshot.sales,
                    payments = snapshot.payments
                )
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                viewModel.emitToast("Full JSON Backup exported (with photos)")
            }.onFailure {
                viewModel.emitToast("Backup export failed: ${it.localizedMessage}", isError = true)
            }
        }
    }

    // SAF JSON Backup Restore
    val restoreJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Empty backup file")
                val parsed = ImageAndExportUtils.parseJsonBackup(context, json)
                viewModel.restoreFullBackup(parsed)
            }.onFailure {
                viewModel.emitToast("Restore failed: ${it.localizedMessage}", isError = true)
            }
        }
    }

    // SAF CSV Export for Excel
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csv = ImageAndExportUtils.buildCsvExport(snapshot.phones, snapshot.sales, snapshot.payments)
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                viewModel.emitToast("Excel CSV exported successfully")
            }.onFailure {
                viewModel.emitToast("CSV export failed: ${it.localizedMessage}", isError = true)
            }
        }
    }

    if (deleteForeverEntry != null) {
        val entry = deleteForeverEntry!!
        AlertDialog(
            onDismissRequest = { deleteForeverEntry = null },
            title = { Text("Delete Forever?") },
            text = { Text("Permanently delete ${entry.title}? This cannot be undone.") },
            confirmButton = {
                DoubleTapSubmitButton(
                    text = "Delete Forever",
                    isSaving = isSaving,
                    containerColor = CrimsonUdhar,
                    onClick = {
                        viewModel.deleteForever(entry)
                        deleteForeverEntry = null
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { deleteForeverEntry = null }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        containerColor = CanvasLightGray,
        topBar = {
            TopAppBar(
                title = { Text("Settings, Backup & Recycle Bin", style = MaterialTheme.typography.titleLarge, color = SlateNavy) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CardWhite)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Shop Profile Editor
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    border = BorderStroke(1.dp, SubtleBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Shop Profile & Invoice Header", style = MaterialTheme.typography.titleMedium, color = SlateNavy)
                        OutlinedTextField(shopName, { shopName = it }, label = { Text("Shop Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(tagline, { tagline = it }, label = { Text("Tagline / Credit") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(address, { address = it }, label = { Text("Shop Address") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Shop Phone Number") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        SinglePhotoPickerTile(
                            label = "Shop Logo (Compressed)",
                            fileName = logoFileName,
                            onPhotoSaved = { logoFileName = it },
                            onRemove = { logoFileName = "" },
                            modifier = Modifier.fillMaxWidth()
                        )

                        HorizontalDivider(color = SubtleBorder)

                        // 4-Digit App PIN Lock
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("4-Digit App PIN Lock", style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                                Text("Protects app launch plus Edit & Delete actions", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            }
                            Switch(checked = pinEnabled, onCheckedChange = { pinEnabled = it })
                        }
                        if (pinEnabled) {
                            OutlinedTextField(
                                value = pinCode,
                                onValueChange = { pinCode = it.filter { c -> c.isDigit() }.take(4) },
                                label = { Text("Set 4-Digit PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        DoubleTapSubmitButton(
                            text = "Save Profile & Security",
                            isSaving = isSaving,
                            onClick = {
                                if (pinEnabled && pinCode.length != 4) {
                                    viewModel.emitToast("Enter a 4-digit PIN before enabling PIN lock", isError = true)
                                    return@DoubleTapSubmitButton
                                }
                                viewModel.saveShopProfile(
                                    profile.copy(
                                        shopName = shopName.trim().ifBlank { ShopDefaults.SHOP_NAME },
                                        tagline = tagline.trim(),
                                        address = address.trim(),
                                        phone = phone.trim(),
                                        logoFileName = logoFileName,
                                        pinCode = if (pinEnabled) pinCode else "",
                                        pinEnabled = pinEnabled
                                    )
                                )
                            },
                            icon = Icons.Default.Save,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "save_settings_button"
                        )
                    }
                }
            }

            // 2. Full Offline JSON Backup & CSV Export
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    border = BorderStroke(1.dp, SubtleBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Offline Backup & Excel Export", style = MaterialTheme.typography.titleMedium, color = SlateNavy)
                        Text(
                            "Export all records + compressed photos into a single .json backup file, restore anytime, or export CSV for Excel.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { exportJsonLauncher.launch("abbasi_backup_${System.currentTimeMillis()}.json") },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export JSON")
                            }
                            OutlinedButton(
                                onClick = { restoreJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, EmeraldPrimary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Upload, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore JSON", color = EmeraldPrimary)
                            }
                        }
                        OutlinedButton(
                            onClick = { exportCsvLauncher.launch("abbasi_report_${System.currentTimeMillis()}.csv") },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SlateNavy),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, tint = SlateNavy, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export CSV for Excel", color = SlateNavy)
                        }
                    }
                }
            }

            // 3. 30-Day Recycle Bin
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("30-Day Recycle Bin (${recycleItems.size})", style = MaterialTheme.typography.titleMedium, color = SlateNavy)
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = SlateMuted)
                }
            }

            if (recycleItems.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        border = BorderStroke(1.dp, SubtleBorder)
                    ) {
                        Text(
                            text = "Recycle Bin is empty. Soft-deleted stock units, bills, and receipts appear here for 30 days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(recycleItems, key = { "${it.type.name}_${it.id}" }) { entry ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        border = BorderStroke(1.dp, SubtleBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPillBadge(entry.type.label, SurfaceMuted, SlateSecondary)
                                Text("${entry.daysRemaining}d left", style = MaterialTheme.typography.labelMedium, color = AmberWarning)
                            }
                            Text(entry.title, style = MaterialTheme.typography.titleSmall, color = SlateNavy, fontWeight = FontWeight.Bold)
                            Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.restoreRecycleEntry(entry) },
                                    enabled = !isSaving,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restore")
                                }
                                OutlinedButton(
                                    onClick = { deleteForeverEntry = entry },
                                    enabled = !isSaving,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonUdhar),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete Forever")
                                }
                            }
                        }
                    }
                }
            }

            // 4. Google Account & Sign Out
            item {
                val userEmail = Firebase.auth.currentUser?.email ?: "Signed in"
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    border = BorderStroke(1.dp, SubtleBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cloud Sync Account", style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                            Text(userEmail, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonUdhar),
                            border = BorderStroke(1.dp, CrimsonUdhar.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }
    }
}
