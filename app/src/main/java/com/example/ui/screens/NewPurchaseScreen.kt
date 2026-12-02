package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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

private enum class ScanTarget { IMEI1, IMEI2, SERIAL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewPurchaseScreen(
    snapshot: ShopSnapshot,
    viewModel: ShopViewModel,
    isSaving: Boolean,
    onBack: () -> Unit,
    onInvoiceCreated: (String) -> Unit
) {
    BackHandler { onBack() }

    // Top Supplier Section
    var supplierName by remember { mutableStateOf("") }
    var supplierPhone by remember { mutableStateOf("") }
    var dealerBillNo by remember { mutableStateOf("") }
    var autoFilledMsg by remember { mutableStateOf<String?>(null) }

    // Current Unit Entry
    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var ram by remember { mutableStateOf("") }
    var rom by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }
    var ptaStatus by remember { mutableStateOf("PTA Approved") }
    var warranty by remember { mutableStateOf("1 Year Official") }
    var imei1 by remember { mutableStateOf("") }
    var imei2 by remember { mutableStateOf("") }
    var serialNumber by remember { mutableStateOf("") }
    var purchasePriceText by remember { mutableStateOf("") }
    var expectedSalePriceText by remember { mutableStateOf("") }
    var keepSameSpecs by remember { mutableStateOf(true) }

    // Batch Cart
    val batchUnits = remember { mutableStateListOf<PhoneUnit>() }
    var activeScanner by remember { mutableStateOf<ScanTarget?>(null) }

    val brandSuggestions = remember(snapshot.phones) { viewModel.getBrandSuggestions(snapshot) }
    val modelSuggestions = remember(snapshot.phones, brand) { viewModel.getModelSuggestions(snapshot, brand) }
    val supplierSuggestions = remember(snapshot.purchases) { viewModel.getSupplierNameSuggestions(snapshot) }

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

    fun buildUnitFromForm(): PhoneUnit? {
        val normBrand = FormatUtils.normalizeSpec(brand)
        val normModel = FormatUtils.normalizeSpec(model)
        val pPrice = purchasePriceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
        val ePrice = expectedSalePriceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
        if (normBrand.isBlank() || normModel.isBlank()) {
            viewModel.emitToast("Enter Company/Brand and Model", isError = true)
            return null
        }
        if (pPrice <= 0L) {
            viewModel.emitToast("Enter valid Purchase Price (Rs.)", isError = true)
            return null
        }
        if (imei1Status is ImeiCheckResult.BlockedInStock || imei1Status is ImeiCheckResult.BlockedInCurrentBatch) {
            viewModel.emitToast("Duplicate IMEI 1 is blocked (already in stock or batch)", isError = true)
            return null
        }
        if (imei2Status is ImeiCheckResult.BlockedInStock || imei2Status is ImeiCheckResult.BlockedInCurrentBatch) {
            viewModel.emitToast("Duplicate IMEI 2 is blocked (already in stock or batch)", isError = true)
            return null
        }
        if (imei1.isNotBlank() && imei2.isNotBlank() && imei1.trim().equals(imei2.trim(), ignoreCase = true)) {
            viewModel.emitToast("IMEI 1 and IMEI 2 cannot be identical", isError = true)
            return null
        }
        return PhoneUnit(
            category = PhoneCategory.NEW.value,
            status = PhoneStatus.IN_STOCK.value,
            brand = normBrand,
            model = normModel,
            ram = FormatUtils.normalizeSpec(ram),
            rom = FormatUtils.normalizeSpec(rom),
            color = FormatUtils.normalizeSpec(color),
            ptaStatus = ptaStatus,
            warranty = warranty.trim(),
            imei1 = imei1.trim(),
            imei2 = imei2.trim(),
            serialNumber = serialNumber.trim(),
            hasBox = true,
            purchasePrice = pPrice,
            expectedSalePrice = ePrice
        )
    }

    fun addUnitToBatch() {
        val unit = buildUnitFromForm() ?: return
        batchUnits.add(unit)
        imei1 = ""
        imei2 = ""
        serialNumber = ""
        if (!keepSameSpecs) {
            brand = ""
            model = ""
            ram = ""
            rom = ""
            color = ""
            purchasePriceText = ""
            expectedSalePriceText = ""
        }
        viewModel.emitToast("Added ${unit.displayTitle} to batch (${batchUnits.size} pcs)")
    }

    if (activeScanner != null) {
        val target = activeScanner!!
        BarcodeScannerDialog(
            title = when (target) {
                ScanTarget.IMEI1 -> "Scan IMEI 1"
                ScanTarget.IMEI2 -> "Scan IMEI 2"
                ScanTarget.SERIAL -> "Scan Serial Number"
            },
            onCodeScanned = { code ->
                when (target) {
                    ScanTarget.IMEI1 -> imei1 = code
                    ScanTarget.IMEI2 -> imei2 = code
                    ScanTarget.SERIAL -> serialNumber = code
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
                        Text("New Phone Purchase", style = MaterialTheme.typography.titleLarge, color = SlateNavy)
                        Text("Invoice $nextInvoiceNo • Single or Bulk Batch", style = MaterialTheme.typography.labelMedium, color = EmeraldPrimary)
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
            // 1. Top Supplier Section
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Supplier Details", style = MaterialTheme.typography.titleMedium, color = SlateNavy)
                            Text(
                                text = FormatUtils.formatDateTime(System.currentTimeMillis()),
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateMuted
                            )
                        }
                        OutlinedTextField(
                            value = supplierPhone,
                            onValueChange = { raw ->
                                supplierPhone = raw
                                val found = viewModel.findSupplierByPhone(snapshot, raw)
                                if (found != null) {
                                    supplierName = found.name
                                    autoFilledMsg = "Auto-filled repeat supplier: ${found.name}"
                                } else {
                                    autoFilledMsg = null
                                }
                            },
                            label = { Text("Supplier Mobile Number (Auto-Fill)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("supplier_phone_input")
                        )
                        if (autoFilledMsg != null) {
                            Text(autoFilledMsg!!, style = MaterialTheme.typography.labelMedium, color = EmeraldPrimary)
                        }
                        AutoSuggestField(
                            label = "Supplier / Dealer Name *",
                            value = supplierName,
                            onValueChange = { typed ->
                                supplierName = typed
                                val match = supplierSuggestions.firstOrNull { it.name.equals(typed, ignoreCase = true) }
                                if (match != null && supplierPhone.isBlank()) {
                                    supplierPhone = match.phone
                                }
                            },
                            suggestions = supplierSuggestions.map { it.name }
                        )
                        OutlinedTextField(
                            value = dealerBillNo,
                            onValueChange = { dealerBillNo = it },
                            label = { Text("Dealer Bill / Invoice No. (Optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 2. Unit Entry Section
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Add Phone Unit", style = MaterialTheme.typography.titleMedium, color = SlateNavy)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Keep Specs", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                                Spacer(Modifier.width(6.dp))
                                Switch(
                                    checked = keepSameSpecs,
                                    onCheckedChange = { keepSameSpecs = it },
                                    modifier = Modifier.testTag("keep_same_specs_toggle")
                                )
                            }
                        }

                        AutoSuggestField(
                            label = "Company / Brand *",
                            value = brand,
                            onValueChange = { brand = it },
                            suggestions = brandSuggestions
                        )
                        AutoSuggestField(
                            label = "Model *",
                            value = model,
                            onValueChange = { model = it },
                            suggestions = modelSuggestions
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = ram,
                                onValueChange = { ram = it },
                                label = { Text("RAM (e.g. 8GB)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = rom,
                                onValueChange = { rom = it },
                                label = { Text("ROM (e.g. 256GB)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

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
                                value = warranty,
                                onValueChange = { warranty = it },
                                label = { Text("Warranty") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // PTA Status selector
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("PTA Approved", "Non-PTA").forEach { statusOpt ->
                                FilterChip(
                                    selected = ptaStatus == statusOpt,
                                    onClick = { ptaStatus = statusOpt },
                                    label = { Text(statusOpt) }
                                )
                            }
                        }

                        // IMEI 1 + Camera Scanner + Status Validation Alert
                        ScannableInputField(
                            label = "IMEI 1",
                            value = imei1,
                            onValueChange = { imei1 = it },
                            onScanClick = { activeScanner = ScanTarget.IMEI1 },
                            testTag = "new_imei1_input"
                        )
                        ImeiValidationBanner(imei1Status)

                        // IMEI 2 + Camera Scanner
                        ScannableInputField(
                            label = "IMEI 2 (Optional)",
                            value = imei2,
                            onValueChange = { imei2 = it },
                            onScanClick = { activeScanner = ScanTarget.IMEI2 },
                            testTag = "new_imei2_input"
                        )
                        ImeiValidationBanner(imei2Status)

                        // Serial + Camera Scanner
                        ScannableInputField(
                            label = "Serial Number (Optional)",
                            value = serialNumber,
                            onValueChange = { serialNumber = it },
                            onScanClick = { activeScanner = ScanTarget.SERIAL },
                            testTag = "new_serial_input"
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = purchasePriceText,
                                onValueChange = { purchasePriceText = it.filter { c -> c.isDigit() } },
                                label = { Text("Purchase Price (Rs.) *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("new_purchase_price_input")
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
                            onClick = { addUnitToBatch() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, EmeraldPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("add_phone_to_batch_button")
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = EmeraldPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Add Phone to List", color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. Batch Cart List
            if (batchUnits.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Batch List (${batchUnits.size} unit${if (batchUnits.size == 1) "" else "s"})",
                            style = MaterialTheme.typography.titleMedium,
                            color = SlateNavy
                        )
                        MoneyText(
                            amount = batchGrandTotal,
                            privacyMode = false,
                            color = EmeraldPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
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
                                Text(
                                    text = "${idx + 1}. ${unit.displayTitle} ${unit.ramRomLabel}".trim(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SlateNavy
                                )
                                Text(
                                    text = listOf(unit.color, unit.ptaStatus, unit.imei1.takeIf { it.isNotBlank() }?.let { "IMEI: $it" })
                                        .filterNotNull()
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                                MoneyText(
                                    amount = unit.purchasePrice,
                                    privacyMode = false,
                                    color = EmeraldPrimary,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            IconButton(onClick = { batchUnits.removeAt(idx) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove unit", tint = CrimsonUdhar)
                            }
                        }
                    }
                }
            }

            // 4. Final Save Button (Double-Tap Locked)
            item {
                DoubleTapSubmitButton(
                    text = if (batchUnits.isEmpty()) "Save Single Purchase ($nextInvoiceNo)"
                    else "Save Batch (${batchUnits.size} pcs • ${FormatUtils.formatPkr(batchGrandTotal)})",
                    isSaving = isSaving,
                    onClick = {
                        if (supplierName.isBlank()) {
                            viewModel.emitToast("Please enter Supplier Name", isError = true)
                            return@DoubleTapSubmitButton
                        }
                        val finalUnits = if (batchUnits.isNotEmpty()) {
                            batchUnits.toList()
                        } else {
                            val single = buildUnitFromForm() ?: return@DoubleTapSubmitButton
                            listOf(single)
                        }
                        viewModel.submitPurchaseBatch(
                            category = PhoneCategory.NEW,
                            partyName = supplierName,
                            partyPhone = supplierPhone,
                            dealerBillNo = dealerBillNo,
                            units = finalUnits,
                            onInvoiceCreated = onInvoiceCreated
                        )
                    },
                    icon = Icons.Default.CheckCircle,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "save_new_purchase_button"
                )
            }
        }
    }
}

@Composable
fun ScannableInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onScanClick: () -> Unit,
    testTag: String = ""
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        trailingIcon = {
            IconButton(onClick = onScanClick) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = "Scan $label",
                    tint = EmeraldPrimary
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag.isNotBlank()) it.testTag(testTag) else it }
    )
}

@Composable
fun ImeiValidationBanner(status: ImeiCheckResult) {
    when (status) {
        ImeiCheckResult.Available -> Unit
        ImeiCheckResult.BlockedInCurrentBatch -> {
            Surface(
                color = CrimsonContainer,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CrimsonUdhar.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Blocked: This IMEI is already added in the current batch list.",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnCrimsonContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        is ImeiCheckResult.BlockedInStock -> {
            Surface(
                color = CrimsonContainer,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CrimsonUdhar.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Blocked: IMEI is already IN STOCK (${status.existingPhone.displayTitle} • ${status.existingPhone.purchaseInvoiceNo}).",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnCrimsonContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        is ImeiCheckResult.PreviouslySoldInfo -> {
            Surface(
                color = InfoBlueContainer,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Re-Purchase Notice: This IMEI was previously SOLD (${status.previousPhone.displayTitle} on ${status.previousPhone.saleInvoiceNo}). Allowed to re-purchase.",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnInfoBlueContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}
