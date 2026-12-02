package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.ShopSnapshot
import com.example.viewmodel.ShopViewModel

private enum class StockFilterTab(val label: String) {
    ALL("All"),
    NEW("New Phones"),
    USED("Used Phones")
}

private enum class StockViewMode(val label: String) {
    MODEL_SUMMARY("Model Summary"),
    ALL_PHONES("All Phones")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(
    snapshot: ShopSnapshot,
    viewModel: ShopViewModel,
    privacyMode: Boolean,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSellPhone: (String) -> Unit,
    onRequestProtectedAction: (String, () -> Unit) -> Unit
) {
    BackHandler { onBack() }

    var filterTab by remember { mutableStateOf(StockFilterTab.ALL) }
    var viewMode by remember { mutableStateOf(StockViewMode.MODEL_SUMMARY) }
    var searchQuery by remember { mutableStateOf("") }
    var detailPhone by remember { mutableStateOf<PhoneUnit?>(null) }
    var editingPhone by remember { mutableStateOf<PhoneUnit?>(null) }
    var deletingPhone by remember { mutableStateOf<PhoneUnit?>(null) }

    val expandedModels = remember { mutableStateMapOf<String, Boolean>() }

    val filteredPhones = remember(snapshot.phones, filterTab, searchQuery) {
        snapshot.phones.filter { p ->
            p.status == PhoneStatus.IN_STOCK.value &&
                when (filterTab) {
                    StockFilterTab.ALL -> true
                    StockFilterTab.NEW -> p.category == PhoneCategory.NEW.value
                    StockFilterTab.USED -> p.category == PhoneCategory.USED.value
                } &&
                (searchQuery.isBlank() ||
                    p.brand.contains(searchQuery, true) ||
                    p.model.contains(searchQuery, true) ||
                    p.ram.contains(searchQuery, true) ||
                    p.rom.contains(searchQuery, true) ||
                    p.color.contains(searchQuery, true) ||
                    p.imei1.contains(searchQuery, true) ||
                    p.imei2.contains(searchQuery, true) ||
                    p.serialNumber.contains(searchQuery, true))
        }
    }

    val companyGroups = remember(filteredPhones) { viewModel.computeModelSummary(filteredPhones) }
    val totalValue = remember(filteredPhones) { filteredPhones.sumOf { it.purchasePrice } }

    // Detail View Modal
    if (detailPhone != null) {
        val phone = detailPhone!!
        PhoneDetailDialog(
            phone = phone,
            privacyMode = privacyMode,
            onDismiss = { detailPhone = null },
            onSellNow = {
                detailPhone = null
                onSellPhone(phone.id)
            },
            onEdit = {
                detailPhone = null
                onRequestProtectedAction("edit ${phone.displayTitle}") { editingPhone = phone }
            },
            onDelete = {
                detailPhone = null
                onRequestProtectedAction("delete ${phone.displayTitle}") { deletingPhone = phone }
            }
        )
    }

    // Pre-filled Edit Modal
    if (editingPhone != null) {
        val target = editingPhone!!
        EditPhoneDialog(
            phone = target,
            isSaving = isSaving,
            onDismiss = { editingPhone = null },
            onSave = { updated ->
                viewModel.updatePhone(updated) { editingPhone = null }
            }
        )
    }

    // Delete Confirmation Modal
    if (deletingPhone != null) {
        val target = deletingPhone!!
        AlertDialog(
            onDismissRequest = { deletingPhone = null },
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = CrimsonUdhar) },
            title = { Text("Move to Recycle Bin?") },
            text = {
                Text("${target.displayTitle} (IMEI: ${target.imei1.ifBlank { "N/A" }}) will be moved to the 30-Day Recycle Bin. You can restore it anytime within 30 days.")
            },
            confirmButton = {
                DoubleTapSubmitButton(
                    text = "Move to Bin",
                    isSaving = isSaving,
                    containerColor = CrimsonUdhar,
                    onClick = {
                        viewModel.softDeletePhone(target) { deletingPhone = null }
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { deletingPhone = null }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        containerColor = CanvasLightGray,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Available Stock (${filteredPhones.size} pcs)", style = MaterialTheme.typography.titleLarge, color = SlateNavy)
                        Text(
                            text = "Stock Value: ${FormatUtils.formatPkr(totalValue, privacyMode = privacyMode, sensitive = true)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldPrimary
                        )
                    }
                },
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
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Search Bar
            item {
                SearchBarField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search brand, model, IMEI, serial, color...",
                    modifier = Modifier.testTag("stock_search_input")
                )
            }

            // Filter Tabs + View Mode Toggle
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StockFilterTab.entries.forEach { tab ->
                            FilterChip(
                                selected = filterTab == tab,
                                onClick = { filterTab = tab },
                                label = { Text(tab.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StockViewMode.entries.forEach { mode ->
                            val selected = viewMode == mode
                            Button(
                                onClick = { viewMode = mode },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) SlateNavy else CardWhite,
                                    contentColor = if (selected) Color.White else SlateSecondary
                                ),
                                border = if (selected) null else BorderStroke(1.dp, SubtleBorder),
                                contentPadding = PaddingValues(vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stock_mode_${mode.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = if (mode == StockViewMode.MODEL_SUMMARY) Icons.Default.AccountTree else Icons.Default.ViewAgenda,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(mode.label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            if (filteredPhones.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Inventory2,
                        title = "No Available Stock Found",
                        subtitle = "Add phones using New Phone Purchase or Used Phone Purchase from the Home Dashboard."
                    )
                }
            } else if (viewMode == StockViewMode.MODEL_SUMMARY) {
                items(companyGroups, key = { it.normalizedBrand }) { company ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        border = BorderStroke(1.dp, SubtleBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            // Company Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${company.displayBrand} • ${company.totalUnits} pcs",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SlateNavy,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                MoneyText(
                                    amount = company.totalInvestment,
                                    privacyMode = privacyMode,
                                    sensitive = true,
                                    color = EmeraldPrimary,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            Spacer(Modifier.height(10.dp))

                            company.modelGroups.forEach { mGroup ->
                                val expandKey = "${company.normalizedBrand}_${mGroup.normalizedKey}"
                                val isExpanded = expandedModels[expandKey] == true
                                val colorSplitText = mGroup.colorCounts.entries.joinToString(", ") { "${it.key}: ${it.value}" }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CanvasLightGray,
                                    border = BorderStroke(1.dp, SubtleBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    Column {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { expandedModels[expandKey] = !isExpanded }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${mGroup.displayModelSpec} • ${mGroup.phones.size} pcs",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = SlateNavy,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = colorSplitText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SlateMuted
                                                )
                                                MoneyText(
                                                    amount = mGroup.totalInvestment,
                                                    privacyMode = privacyMode,
                                                    sensitive = true,
                                                    color = SlateSecondary,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                            Icon(
                                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = "Expand model",
                                                tint = SlateSecondary
                                            )
                                        }

                                        AnimatedVisibility(visible = isExpanded) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                mGroup.phones.forEach { unit ->
                                                    PhoneStockCard(
                                                        phone = unit,
                                                        privacyMode = privacyMode,
                                                        onClick = { detailPhone = unit },
                                                        onSellNow = { onSellPhone(unit.id) },
                                                        onEdit = {
                                                            onRequestProtectedAction("edit ${unit.displayTitle}") { editingPhone = unit }
                                                        },
                                                        onDelete = {
                                                            onRequestProtectedAction("delete ${unit.displayTitle}") { deletingPhone = unit }
                                                        }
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
            } else {
                items(filteredPhones, key = { it.id }) { phone ->
                    PhoneStockCard(
                        phone = phone,
                        privacyMode = privacyMode,
                        onClick = { detailPhone = phone },
                        onSellNow = { onSellPhone(phone.id) },
                        onEdit = {
                            onRequestProtectedAction("edit ${phone.displayTitle}") { editingPhone = phone }
                        },
                        onDelete = {
                            onRequestProtectedAction("delete ${phone.displayTitle}") { deletingPhone = phone }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneStockCard(
    phone: PhoneUnit,
    privacyMode: Boolean,
    onClick: () -> Unit,
    onSellNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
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
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${phone.displayTitle} ${phone.ramRomLabel}".trim(),
                        style = MaterialTheme.typography.titleSmall,
                        color = SlateNavy,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = listOf(phone.color, phone.ptaStatus, phone.conditionRating.takeIf { it.isNotBlank() }?.let { "Cond: $it" })
                            .filterNotNull()
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPillBadge(
                        text = phone.category,
                        backgroundColor = if (phone.category == "NEW") EmeraldContainer else AmberContainer,
                        contentColor = if (phone.category == "NEW") OnEmeraldContainer else OnAmberContainer
                    )
                    DaysInStockBadge(phone.purchaseDateMillis)
                }
            }

            if (phone.imei1.isNotBlank()) CopyableCodeRow("IMEI 1", phone.imei1)
            if (phone.imei2.isNotBlank()) CopyableCodeRow("IMEI 2", phone.imei2)
            if (phone.serialNumber.isNotBlank()) CopyableCodeRow("Serial", phone.serialNumber)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Buy Cost", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                    MoneyText(
                        amount = phone.purchasePrice,
                        privacyMode = privacyMode,
                        sensitive = true,
                        color = SlateNavy,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                if (phone.expectedSalePrice > 0L) {
                    Column {
                        Text("Target Sale", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                        MoneyText(
                            amount = phone.expectedSalePrice,
                            privacyMode = false,
                            color = EmeraldPrimary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit phone", tint = SlateSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete phone", tint = CrimsonUdhar, modifier = Modifier.size(18.dp))
                    }
                    Button(
                        onClick = onSellNow,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Sell Now", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneDetailDialog(
    phone: PhoneUnit,
    privacyMode: Boolean,
    onDismiss: () -> Unit,
    onSellNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${phone.displayTitle} ${phone.ramRomLabel}".trim(), modifier = Modifier.weight(1f))
                DaysInStockBadge(phone.purchaseDateMillis)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Category: ${phone.category} • ${phone.ptaStatus} • Box: ${if (phone.hasBox) "Yes" else "No"}", style = MaterialTheme.typography.bodySmall)
                if (phone.color.isNotBlank()) Text("Color: ${phone.color}", style = MaterialTheme.typography.bodySmall)
                if (phone.conditionRating.isNotBlank()) Text("Condition: ${phone.conditionRating} | Battery: ${phone.batteryHealth.ifBlank { "N/A" }}", style = MaterialTheme.typography.bodySmall)
                if (phone.warranty.isNotBlank()) Text("Warranty: ${phone.warranty}", style = MaterialTheme.typography.bodySmall)
                if (phone.tags.isNotEmpty()) Text("Tags: ${phone.tags.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                if (phone.imei1.isNotBlank()) CopyableCodeRow("IMEI 1", phone.imei1)
                if (phone.imei2.isNotBlank()) CopyableCodeRow("IMEI 2", phone.imei2)
                if (phone.serialNumber.isNotBlank()) CopyableCodeRow("Serial", phone.serialNumber)
                Text("Purchase Invoice: ${phone.purchaseInvoiceNo} (${FormatUtils.formatDateOnly(phone.purchaseDateMillis)})", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                Text("Supplier/Seller: ${phone.supplierName} ${phone.supplierPhone}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Purchase Price:", color = SlateSecondary)
                    MoneyText(phone.purchasePrice, privacyMode = privacyMode, sensitive = true)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Expected Sale:", color = SlateSecondary)
                    MoneyText(phone.expectedSalePrice, privacyMode = false, color = EmeraldPrimary)
                }
                if (phone.photoFiles.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(phone.photoFiles) { f ->
                            LocalPhotoThumbnail(
                                fileName = f,
                                contentDescription = "Phone photo",
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit")
                    }
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonUdhar),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSellNow,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Sell Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun EditPhoneDialog(
    phone: PhoneUnit,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (PhoneUnit) -> Unit
) {
    var brand by remember { mutableStateOf(phone.brand) }
    var model by remember { mutableStateOf(phone.model) }
    var ram by remember { mutableStateOf(phone.ram) }
    var rom by remember { mutableStateOf(phone.rom) }
    var color by remember { mutableStateOf(phone.color) }
    var ptaStatus by remember { mutableStateOf(phone.ptaStatus) }
    var warranty by remember { mutableStateOf(phone.warranty) }
    var conditionRating by remember { mutableStateOf(phone.conditionRating) }
    var batteryHealth by remember { mutableStateOf(phone.batteryHealth) }
    var imei1 by remember { mutableStateOf(phone.imei1) }
    var imei2 by remember { mutableStateOf(phone.imei2) }
    var serial by remember { mutableStateOf(phone.serialNumber) }
    var purchasePrice by remember { mutableStateOf(phone.purchasePrice.toString()) }
    var expectedSale by remember { mutableStateOf(phone.expectedSalePrice.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Phone Details") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(brand, { brand = it }, label = { Text("Brand") }, singleLine = true)
                OutlinedTextField(model, { model = it }, label = { Text("Model") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(ram, { ram = it }, label = { Text("RAM") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(rom, { rom = it }, label = { Text("ROM") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(color, { color = it }, label = { Text("Color") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("PTA Approved", "Non-PTA").forEach { opt ->
                        FilterChip(selected = ptaStatus == opt, onClick = { ptaStatus = opt }, label = { Text(opt) })
                    }
                }
                OutlinedTextField(warranty, { warranty = it }, label = { Text("Warranty") }, singleLine = true)
                if (phone.category == PhoneCategory.USED.value) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(conditionRating, { conditionRating = it }, label = { Text("Condition") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(batteryHealth, { batteryHealth = it }, label = { Text("Battery %") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                OutlinedTextField(imei1, { imei1 = it }, label = { Text("IMEI 1") }, singleLine = true)
                OutlinedTextField(imei2, { imei2 = it }, label = { Text("IMEI 2") }, singleLine = true)
                OutlinedTextField(serial, { serial = it }, label = { Text("Serial Number") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchasePrice,
                        onValueChange = { purchasePrice = it.filter { c -> c.isDigit() } },
                        label = { Text("Buy Rs.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = expectedSale,
                        onValueChange = { expectedSale = it.filter { c -> c.isDigit() } },
                        label = { Text("Sale Rs.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            DoubleTapSubmitButton(
                text = "Save Changes",
                isSaving = isSaving,
                onClick = {
                    onSave(
                        phone.copy(
                            brand = FormatUtils.normalizeSpec(brand),
                            model = FormatUtils.normalizeSpec(model),
                            ram = FormatUtils.normalizeSpec(ram),
                            rom = FormatUtils.normalizeSpec(rom),
                            color = FormatUtils.normalizeSpec(color),
                            ptaStatus = ptaStatus,
                            warranty = warranty.trim(),
                            conditionRating = conditionRating.trim(),
                            batteryHealth = batteryHealth.trim(),
                            imei1 = imei1.trim(),
                            imei2 = imei2.trim(),
                            serialNumber = serial.trim(),
                            purchasePrice = purchasePrice.toLongOrNull() ?: phone.purchasePrice,
                            expectedSalePrice = expectedSale.toLongOrNull() ?: phone.expectedSalePrice
                        )
                    )
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
