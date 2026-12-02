package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.ShopSnapshot
import com.example.viewmodel.ShopViewModel

private enum class UsedScanTarget { IMEI1, IMEI2, SERIAL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsedPurchaseScreen(
    snapshot: ShopSnapshot,
    viewModel: ShopViewModel,
    isSaving: Boolean,
    onBack: () -> Unit,
    onInvoiceCreated: (String) -> Unit
) {
    BackHandler { onBack() }

    // Top Seller Section
    var sellerName by remember { mutableStateOf("") }
    var sellerPhone by remember { mutableStateOf("") }
    var sellerCnic by remember { mutableStateOf("") }
    var sellerAddress by remember { mutableStateOf("") }
    var cnicFrontFile by remember { mutableStateOf("") }
    var cnicBackFile by remember { mutableStateOf("") }
    var sellerPhotoFile by remember { mutableStateOf("") }
    var autoFilledMsg by remember { mutableStateOf<String?>(null) }

    // Unit Entry
    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var ram by remember { mutableStateOf("8GB") }
    var rom by remember { mutableStateOf("128GB") }
    var color by remember { mutableStateOf("") }
    var imei1 by remember { mutableStateOf("") }
    var imei2 by remember { mutableStateOf("") }
    var serialNumber by remember { mutableStateOf("") }
    var conditionRating by remember { mutableStateOf("9/10") }
    var batteryHealth by remember { mutableStateOf("") }
    var hasBox by remember { mutableStateOf(false) }
    var ptaStatus by remember { mutableStateOf("PTA Approved") }
    var purchasePriceText by remember { mutableStateOf("") }
    var expectedSalePriceText by remember { mutableStateOf("") }
    var selectedChips by remember { mutableStateOf(setOf("3 Days Check Warranty")) }
    var phonePhotos by remember { mutableStateOf<List<String>>(emptyList()) }

    val batchUnits = remember { mutableStateListOf<PhoneUnit>() }
    var activeScanner by remember { mutableStateOf<UsedScanTarget?>(null) }

    val brandSuggestions = remember(snapshot.phones) { viewModel.getBrandSuggestions(snapshot) }
    val modelSuggestions = remember(snapshot.phones, brand) { viewModel.getModelSuggestions(snapshot, brand) }
    val ramQuickOptions = listOf("4GB", "6GB", "8GB", "12GB", "16GB")
    val romQuickOptions = listOf("64GB", "128GB", "256GB", "512GB", "1TB")
    val conditionOptions = listOf("10/10", "9.5/10", "9/10", "8/10", "7/10")
    val quickTagChips = listOf(
        "3 Days Check Warranty",
        "7 Days Check Warranty",
        "Non-PTA",
        "Panel Changed",
        "Face ID Off",
        "True Tone Off",
        "All Original"
    )

    val batchImeis = remember(batchUnits.size) {
        batchUnits.flatMap { listOf(it.imei1, it.imei2) }.map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
    val imei1Status = remember(imei1, snapshot.phones, batchImeis) {
        viewModel.validateImei(snapshot, imei1, batchImeis)
    }
    val imei2Status = remember(imei2, snapshot.phones, batchImeis) {
        viewModel.validateImei(snapshot, imei2, batchImeis)
    }
    val nextInvoiceNo = remember(snapshot.purchases) { viewModel.nextPurchaseInvoiceNo(snapshot) }
    val batchGrandTotal = batchUnits.sumOf { it.purchasePrice }

    fun buildUsedUnit(): PhoneUnit? {
        val normBrand = FormatUtils.normalizeSpec(brand)
        val normModel = FormatUtils.normalizeSpec(model)
        val pPrice = purchasePriceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
        val ePrice = expectedSalePriceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
        if (normBrand.isBlank() || normModel.isBlank()) {
            viewModel.emitToast("Enter Company and Model", isError = true)
            return null
        }
        if (pPrice <= 0L) {
            viewModel.emitToast("Enter valid Purchase Price (Rs.)", isError = true)
            return null
        }
        if (imei1Status is ImeiCheckResult.BlockedInStock || imei1Status is ImeiCheckResult.BlockedInCurrentBatch) {
            viewModel.emitToast("Duplicate IMEI 1 is blocked", isError = true)
            return null
        }
        if (imei2Status is ImeiCheckResult.BlockedInStock || imei2Status is ImeiCheckResult.BlockedInCurrentBatch) {
            viewModel.emitToast("Duplicate IMEI 2 is blocked", isError = true)
            return null
        }
        val effectivePta = if ("Non-PTA" in selectedChips) "Non-PTA" else ptaStatus
        return PhoneUnit(
            category = PhoneCategory.USED.value,
            status = PhoneStatus.IN_STOCK.value,
            brand = normBrand,
            model = normModel,
            ram = FormatUtils.normalizeSpec(ram),
            rom = FormatUtils.normalizeSpec(rom),
            color = FormatUtils.normalizeSpec(color),
            ptaStatus = effectivePta,
            warranty = selectedChips.firstOrNull { it.contains("Warranty", true) } ?: "",
            imei1 = imei1.trim(),
            imei2 = imei2.trim(),
            serialNumber = serialNumber.trim(),
            conditionRating = conditionRating.trim(),
            batteryHealth = batteryHealth.trim(),
            hasBox = hasBox,
            tags = selectedChips.toList(),
            photoFiles = phonePhotos,
            purchasePrice = pPrice,
            expectedSalePrice = ePrice
        )
    }

    fun addAnotherUsedPhone() {
        val unit = buildUsedUnit() ?: return
        batchUnits.add(unit)
        brand = ""
        model = ""
        color = ""
        imei1 = ""
        imei2 = ""
        serialNumber = ""
        batteryHealth = ""
        purchasePriceText = ""
        expectedSalePriceText = ""
        phonePhotos = emptyList()
        viewModel.emitToast("Added ${unit.displayTitle} to Used Purchase list")
    }

    if (activeScanner != null) {
        val target = activeScanner!!
        BarcodeScannerDialog(
            title = when (target) {
                UsedScanTarget.IMEI1 -> "Scan Used Phone IMEI 1"
                UsedScanTarget.IMEI2 -> "Scan Used Phone IMEI 2"
                UsedScanTarget.SERIAL -> "Scan Used Phone Serial"
            },
            onCodeScanned = { code ->
                when (target) {
                    UsedScanTarget.IMEI1 -> imei1 = code
                    UsedScanTarget.IMEI2 -> imei2 = code
                    UsedScanTarget.SERIAL -> serialNumber = code
                }
                activeScanner = null
            },
            onDismiss = { activeScanner = null }
        )
    }

    Scaffold(
        containerColor = CanvasLightGray,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Used Phone Purchase", style = MaterialTheme.typography.titleLarge, color = SlateNavy)
                        Text("Receipt $nextInvoiceNo • CNIC & Condition Record", style = MaterialTheme.typography.labelMedium, color = AmberWarning)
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
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Seller Info + CNIC Photos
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
                        Text("Seller Verification & CNIC", style = MaterialTheme.typography.titleMedium, color = SlateNavy)
                        OutlinedTextField(
                            value = sellerPhone,
                            onValueChange = { raw ->
                                sellerPhone = raw
                                val found = viewModel.findSupplierByPhone(snapshot, raw)
                                if (found != null) {
                                    sellerName = found.name
                                    if (found.cnic.isNotBlank()) sellerCnic = found.cnic
                                    if (found.address.isNotBlank()) sellerAddress = found.address
                                    autoFilledMsg = "Auto-filled repeat seller: ${found.name}"
                                } else {
                                    autoFilledMsg = null
                                }
                            },
                            label = { Text("Seller Mobile Number (Auto-Fill)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (autoFilledMsg != null) {
                            Text(autoFilledMsg!!, style = MaterialTheme.typography.labelMedium, color = EmeraldPrimary)
                        }
                        OutlinedTextField(
                            value = sellerName,
                            onValueChange = { sellerName = it },
                            label = { Text("Seller Full Name *") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("used_seller_name_input")
                        )
                        OutlinedTextField(
                            value = sellerCnic,
                            onValueChange = { sellerCnic = it },
                            label = { Text("CNIC Number (e.g. 41801-1234567-1)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = sellerAddress,
                            onValueChange = { sellerAddress = it },
                            label = { Text("Address") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SinglePhotoPickerTile(
                                label = "CNIC Front",
                                fileName = cnicFrontFile,
                                onPhotoSaved = { cnicFrontFile = it },
                                onRemove = { cnicFrontFile = "" },
                                modifier = Modifier.weight(1f)
                            )
                            SinglePhotoPickerTile(
                                label = "CNIC Back",
                                fileName = cnicBackFile,
                                onPhotoSaved = { cnicBackFile = it },
                                onRemove = { cnicBackFile = "" },
                                modifier = Modifier.weight(1f)
                            )
                            SinglePhotoPickerTile(
                                label = "Seller Photo",
                                fileName = sellerPhotoFile,
                                onPhotoSaved = { sellerPhotoFile = it },
                                onRemove = { sellerPhotoFile = "" },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2. Used Phone Specs & RAM/ROM Quick Select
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
                        Text("Used Phone Details", style = MaterialTheme.typography.titleMedium, color = SlateNavy)

                        AutoSuggestField("Company *", brand, { brand = it }, brandSuggestions)
                        AutoSuggestField("Model *", model, { model = it }, modelSuggestions)

                        // RAM Quick Select + Input
                        Text("RAM", style = MaterialTheme.typography.labelLarge, color = SlateSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ramQuickOptions) { opt ->
                                FilterChip(
                                    selected = ram.equals(opt, ignoreCase = true),
                                    onClick = { ram = opt },
                                    label = { Text(opt) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = ram,
                            onValueChange = { ram = it },
                            label = { Text("Custom RAM") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // ROM Quick Select + Input
                        Text("ROM / Storage", style = MaterialTheme.typography.labelLarge, color = SlateSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(romQuickOptions) { opt ->
                                FilterChip(
                                    selected = rom.equals(opt, ignoreCase = true),
                                    onClick = { rom = opt },
                                    label = { Text(opt) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = rom,
                            onValueChange = { rom = it },
                            label = { Text("Custom ROM") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = color,
                                onValueChange = { color = it },
                                label = { Text("Color") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = batteryHealth,
                                onValueChange = { batteryHealth = it },
                                label = { Text("Battery %") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Condition Rating Chips
                        Text("Condition", style = MaterialTheme.typography.labelLarge, color = SlateSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(conditionOptions) { cond ->
                                FilterChip(
                                    selected = conditionRating == cond,
                                    onClick = { conditionRating = cond },
                                    label = { Text(cond) }
                                )
                            }
                        }

                        // Box & PTA
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = hasBox,
                                onClick = { hasBox = !hasBox },
                                label = { Text(if (hasBox) "Box: Yes" else "Box: No") }
                            )
                            FilterChip(
                                selected = ptaStatus == "PTA Approved",
                                onClick = { ptaStatus = "PTA Approved" },
                                label = { Text("PTA Approved") }
                            )
                            FilterChip(
                                selected = ptaStatus == "Non-PTA",
                                onClick = { ptaStatus = "Non-PTA" },
                                label = { Text("Non-PTA") }
                            )
                        }

                        // Quick Condition & Warranty Chips
                        Text("Quick Condition / Warranty Chips", style = MaterialTheme.typography.labelLarge, color = SlateSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(quickTagChips) { chip ->
                                val selected = chip in selectedChips
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedChips = if (selected) selectedChips - chip else selectedChips + chip
                                        if (chip == "Non-PTA" && !selected) ptaStatus = "Non-PTA"
                                    },
                                    label = { Text(chip) }
                                )
                            }
                        }

                        ScannableInputField("IMEI 1", imei1, { imei1 = it }, { activeScanner = UsedScanTarget.IMEI1 })
                        ImeiValidationBanner(imei1Status)
                        ScannableInputField("IMEI 2 (Optional)", imei2, { imei2 = it }, { activeScanner = UsedScanTarget.IMEI2 })
                        ImeiValidationBanner(imei2Status)
                        ScannableInputField("Serial Number (Optional)", serialNumber, { serialNumber = it }, { activeScanner = UsedScanTarget.SERIAL })

                        MultiPhotoPickerRow(
                            label = "Phone Photos (Compressed)",
                            photoFiles = phonePhotos,
                            onPhotosChanged = { phonePhotos = it }
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = purchasePriceText,
                                onValueChange = { purchasePriceText = it.filter { c -> c.isDigit() } },
                                label = { Text("Purchase Price (Rs.) *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = expectedSalePriceText,
                                onValueChange = { expectedSalePriceText = it.filter { c -> c.isDigit() } },
                                label = { Text("Expected Sale (Rs.)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedButton(
                            onClick = { addAnotherUsedPhone() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, AmberWarning),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = AmberWarning)
                            Spacer(Modifier.width(8.dp))
                            Text("+ Add Another Used Phone", color = AmberWarning, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. Batch List
            if (batchUnits.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Used Batch (${batchUnits.size} pcs)", style = MaterialTheme.typography.titleMedium, color = SlateNavy)
                        MoneyText(batchGrandTotal, privacyMode = false, color = AmberWarning)
                    }
                }
                itemsIndexed(batchUnits) { idx, unit ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        border = BorderStroke(1.dp, SubtleBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${idx + 1}. ${unit.displayTitle} (${unit.ramRomLabel})", style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                                Text(
                                    "Cond: ${unit.conditionRating} • ${if (unit.hasBox) "Box" else "No Box"} • IMEI: ${unit.imei1.ifBlank { "N/A" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                                MoneyText(unit.purchasePrice, privacyMode = false, color = EmeraldPrimary, style = MaterialTheme.typography.labelLarge)
                            }
                            IconButton(onClick = { batchUnits.removeAt(idx) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove unit", tint = CrimsonUdhar)
                            }
                        }
                    }
                }
            }

            // 4. Final Save
            item {
                DoubleTapSubmitButton(
                    text = if (batchUnits.isEmpty()) "Save Used Purchase ($nextInvoiceNo)"
                    else "Save Used Batch (${batchUnits.size} pcs • ${FormatUtils.formatPkr(batchGrandTotal)})",
                    isSaving = isSaving,
                    onClick = {
                        if (sellerName.isBlank()) {
                            viewModel.emitToast("Please enter Seller Name", isError = true)
                            return@DoubleTapSubmitButton
                        }
                        val finalUnits = if (batchUnits.isNotEmpty()) {
                            batchUnits.toList()
                        } else {
                            val single = buildUsedUnit() ?: return@DoubleTapSubmitButton
                            listOf(single)
                        }
                        viewModel.submitPurchaseBatch(
                            category = PhoneCategory.USED,
                            partyName = sellerName,
                            partyPhone = sellerPhone,
                            sellerCnic = sellerCnic,
                            sellerAddress = sellerAddress,
                            cnicFrontFile = cnicFrontFile,
                            cnicBackFile = cnicBackFile,
                            sellerPhotoFile = sellerPhotoFile,
                            units = finalUnits,
                            onInvoiceCreated = onInvoiceCreated
                        )
                    },
                    icon = Icons.Default.Verified,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "save_used_purchase_button"
                )
            }
        }
    }
}
