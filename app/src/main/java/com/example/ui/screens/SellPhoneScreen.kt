package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

private data class CartSaleEntry(
    val phone: PhoneUnit,
    val salePriceText: String
) {
    val salePrice: Long
        get() = salePriceText.filter { it.isDigit() }.toLongOrNull() ?: 0L
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellPhoneScreen(
    snapshot: ShopSnapshot,
    viewModel: ShopViewModel,
    privacyMode: Boolean,
    isSaving: Boolean,
    preselectedPhoneId: String? = null,
    onBack: () -> Unit,
    onInvoiceCreated: (String) -> Unit
) {
    BackHandler { onBack() }

    val inStockPhones = remember(snapshot.phones) {
        snapshot.phones.filter { it.status == PhoneStatus.IN_STOCK.value }
    }

    val cart = remember { mutableStateListOf<CartSaleEntry>() }
    var showStockPicker by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var stockPickerQuery by remember { mutableStateOf("") }

    // Preselect phone if launched via "Sell Now"
    LaunchedEffect(preselectedPhoneId, inStockPhones) {
        if (!preselectedPhoneId.isNullOrBlank() && cart.none { it.phone.id == preselectedPhoneId }) {
            val found = inStockPhones.firstOrNull { it.id == preselectedPhoneId }
            if (found != null) {
                val defaultPrice = if (found.expectedSalePrice > 0L) found.expectedSalePrice else found.purchasePrice
                cart.add(CartSaleEntry(found, defaultPrice.toString()))
            }
        }
    }

    var discountText by remember { mutableStateOf("0") }
    var cashText by remember { mutableStateOf("0") }
    var jazzCashText by remember { mutableStateOf("0") }
    var easypaisaText by remember { mutableStateOf("0") }
    var bankText by remember { mutableStateOf("0") }
    var manualPaymentEdited by remember { mutableStateOf(false) }

    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var promiseDate by remember { mutableStateOf("") }
    var handoverPhotoFile by remember { mutableStateOf("") }
    var autoFillNote by remember { mutableStateOf<String?>(null) }

    val subtotal = cart.sumOf { it.salePrice }
    val rawDiscount = discountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val clampedDiscount = rawDiscount.coerceIn(0L, subtotal)
    val netTotal = (subtotal - clampedDiscount).coerceAtLeast(0L)
    val totalPurchaseCost = cart.sumOf { it.phone.purchasePrice }
    val netProfit = netTotal - totalPurchaseCost

    // Auto-update Received Amount (Cash) whenever Subtotal or Discount changes unless user manually adjusted split/Udhar
    LaunchedEffect(netTotal, manualPaymentEdited) {
        if (!manualPaymentEdited) {
            cashText = netTotal.toString()
            jazzCashText = "0"
            easypaisaText = "0"
            bankText = "0"
        }
    }

    val cashPaid = cashText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val jazzPaid = jazzCashText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val easyPaid = easypaisaText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val bankPaid = bankText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val totalReceived = cashPaid + jazzPaid + easyPaid + bankPaid
    val remainingUdhar = (netTotal - totalReceived).coerceAtLeast(0L)

    val nextSaleNo = remember(snapshot.sales) { viewModel.nextSaleInvoiceNo(snapshot) }
    val customerSuggestions = remember(snapshot.sales) { viewModel.getCustomerNameSuggestions(snapshot) }

    fun addPhoneToCart(phone: PhoneUnit) {
        if (cart.any { it.phone.id == phone.id }) {
            viewModel.emitToast("Phone already added to this bill", isError = true)
            return
        }
        val defaultPrice = if (phone.expectedSalePrice > 0L) phone.expectedSalePrice else phone.purchasePrice
        cart.add(CartSaleEntry(phone, defaultPrice.toString()))
        manualPaymentEdited = false
        viewModel.emitToast("Added ${phone.displayTitle} to sale cart")
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            title = "Scan IN-STOCK Phone IMEI / Serial",
            onCodeScanned = { code ->
                showBarcodeScanner = false
                val matched = inStockPhones.firstOrNull { p ->
                    p.imei1.equals(code, ignoreCase = true) ||
                        p.imei2.equals(code, ignoreCase = true) ||
                        p.serialNumber.equals(code, ignoreCase = true)
                }
                if (matched != null) {
                    addPhoneToCart(matched)
                } else {
                    viewModel.emitToast("No IN-STOCK phone matched code: $code", isError = true)
                }
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }

    if (showStockPicker) {
        val available = inStockPhones.filter { p ->
            cart.none { it.phone.id == p.id } && (
                stockPickerQuery.isBlank() ||
                    p.displayTitle.contains(stockPickerQuery, true) ||
                    p.imei1.contains(stockPickerQuery, true) ||
                    p.imei2.contains(stockPickerQuery, true) ||
                    p.serialNumber.contains(stockPickerQuery, true) ||
                    p.color.contains(stockPickerQuery, true)
                )
        }
        AlertDialog(
            onDismissRequest = { showStockPicker = false },
            title = { Text("Select IN-STOCK Phone") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SearchBarField(
                        query = stockPickerQuery,
                        onQueryChange = { stockPickerQuery = it },
                        placeholder = "Search model, IMEI, serial..."
                    )
                    if (available.isEmpty()) {
                        Text("No matching IN-STOCK phones found.", color = SlateMuted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(available, key = { it.id }) { phone ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CanvasLightGray,
                                    border = BorderStroke(1.dp, SubtleBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            addPhoneToCart(phone)
                                            showStockPicker = false
                                        }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "${phone.displayTitle} ${phone.ramRomLabel}".trim(),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = SlateNavy
                                            )
                                            StatusPillBadge(
                                                text = phone.category,
                                                backgroundColor = if (phone.category == "NEW") EmeraldContainer else AmberContainer,
                                                contentColor = if (phone.category == "NEW") OnEmeraldContainer else OnAmberContainer
                                            )
                                        }
                                        Text(
                                            "IMEI: ${phone.imei1.ifBlank { "N/A" }} • ${phone.color}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateMuted
                                        )
                                        if (phone.expectedSalePrice > 0L) {
                                            Text(
                                                "Expected: ${FormatUtils.formatPkr(phone.expectedSalePrice)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStockPicker = false }) { Text("Close") }
            }
        )
    }

    Scaffold(
        containerColor = CanvasLightGray,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Sell Phone", style = MaterialTheme.typography.titleLarge, color = SlateNavy)
                        Text("Invoice $nextSaleNo • Single or Bulk Bill", style = MaterialTheme.typography.labelMedium, color = EmeraldPrimary)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Add / Scan Phones into Sale Cart
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showStockPicker = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_phone_to_sale_button")
                    ) {
                        Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (cart.isEmpty()) "Select Stock Phone" else "+ Add Another Phone")
                    }
                    OutlinedButton(
                        onClick = { showBarcodeScanner = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, SlateNavy),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("scan_phone_to_sale_button")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan phone barcode", tint = SlateNavy)
                        Spacer(Modifier.width(4.dp))
                        Text("Scan", color = SlateNavy)
                    }
                }
            }

            // 2. Cart Line Items
            if (cart.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.PointOfSale,
                        title = "Sale Cart is Empty",
                        subtitle = "Select or camera-scan 1 or more IN-STOCK phones to build a combined customer invoice."
                    )
                }
            } else {
                items(cart.indices.toList(), key = { cart[it].phone.id }) { idx ->
                    val entry = cart[idx]
                    val p = entry.phone
                    val unitProfit = entry.salePrice - p.purchasePrice
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        border = BorderStroke(1.dp, SubtleBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "${p.displayTitle} ${p.ramRomLabel}".trim(),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SlateNavy,
                                        fontWeight = FontWeight.Bold
                                    )
                                    StatusPillBadge(
                                        text = p.category,
                                        backgroundColor = if (p.category == "NEW") EmeraldContainer else AmberContainer,
                                        contentColor = if (p.category == "NEW") OnEmeraldContainer else OnAmberContainer
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        cart.removeAt(idx)
                                        manualPaymentEdited = false
                                    }
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove from bill", tint = CrimsonUdhar)
                                }
                            }
                            Text(
                                text = listOf(p.color, p.ptaStatus, p.imei1.takeIf { it.isNotBlank() }?.let { "IMEI1: $it" }, p.imei2.takeIf { it.isNotBlank() }?.let { "IMEI2: $it" }, p.serialNumber.takeIf { it.isNotBlank() }?.let { "SN: $it" })
                                    .filterNotNull()
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = entry.salePriceText,
                                    onValueChange = { raw ->
                                        cart[idx] = entry.copy(salePriceText = raw.filter { it.isDigit() })
                                        manualPaymentEdited = false
                                    },
                                    label = { Text("Sale Price (Rs.)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                if (!privacyMode) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Cost: ${FormatUtils.formatPkr(p.purchasePrice)}", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                                        MoneyText(
                                            amount = unitProfit,
                                            privacyMode = false,
                                            color = if (unitProfit >= 0L) EmeraldPrimary else CrimsonUdhar,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Totals, Discount & Split Payment Section
            if (cart.isNotEmpty()) {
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
                            Text("Bill Summary & Discount", style = MaterialTheme.typography.titleMedium, color = SlateNavy)

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Subtotal (${cart.size} unit${if (cart.size == 1) "" else "s"})", color = SlateSecondary)
                                MoneyText(subtotal, privacyMode = false)
                            }

                            OutlinedTextField(
                                value = discountText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }
                                    val parsed = digits.toLongOrNull() ?: 0L
                                    discountText = if (parsed > subtotal) subtotal.toString() else digits
                                    manualPaymentEdited = false
                                },
                                label = { Text("Optional Discount (Rs.)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sale_discount_input")
                            )

                            HorizontalDivider(color = SubtleBorder)

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Net Total", style = MaterialTheme.typography.titleMedium, color = SlateNavy, fontWeight = FontWeight.Bold)
                                MoneyText(netTotal, privacyMode = false, color = EmeraldPrimary, style = MaterialTheme.typography.titleLarge)
                            }

                            if (!privacyMode) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Estimated Net Profit", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                    MoneyText(
                                        amount = netProfit,
                                        privacyMode = false,
                                        color = if (netProfit >= 0L) EmeraldPrimary else CrimsonUdhar,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            HorizontalDivider(color = SubtleBorder)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Split Payment Received", style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                                TextButton(
                                    onClick = {
                                        manualPaymentEdited = false
                                        cashText = netTotal.toString()
                                        jazzCashText = "0"
                                        easypaisaText = "0"
                                        bankText = "0"
                                    }
                                ) {
                                    Text("Full Cash")
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = cashText,
                                    onValueChange = {
                                        manualPaymentEdited = true
                                        cashText = it.filter { c -> c.isDigit() }
                                    },
                                    label = { Text("Cash") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = jazzCashText,
                                    onValueChange = {
                                        manualPaymentEdited = true
                                        jazzCashText = it.filter { c -> c.isDigit() }
                                    },
                                    label = { Text("JazzCash") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = easypaisaText,
                                    onValueChange = {
                                        manualPaymentEdited = true
                                        easypaisaText = it.filter { c -> c.isDigit() }
                                    },
                                    label = { Text("Easypaisa") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = bankText,
                                    onValueChange = {
                                        manualPaymentEdited = true
                                        bankText = it.filter { c -> c.isDigit() }
                                    },
                                    label = { Text("Bank Transfer") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Surface(
                                color = if (remainingUdhar > 0L) CrimsonContainer else EmeraldContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = if (remainingUdhar > 0L) "Remaining Baqaya / Udhar" else "Fully Paid",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (remainingUdhar > 0L) OnCrimsonContainer else OnEmeraldContainer
                                        )
                                        Text(
                                            text = "Received: ${FormatUtils.formatPkr(totalReceived)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateSecondary
                                        )
                                    }
                                    MoneyText(
                                        amount = remainingUdhar,
                                        privacyMode = false,
                                        color = if (remainingUdhar > 0L) CrimsonUdhar else EmeraldPrimary,
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Customer Details & Handover Photo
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
                            Text(
                                text = if (remainingUdhar > 0L) "Customer Details (Required for Udhar)" else "Customer Details",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (remainingUdhar > 0L) CrimsonUdhar else SlateNavy
                            )
                            OutlinedTextField(
                                value = customerPhone,
                                onValueChange = { raw ->
                                    customerPhone = raw
                                    val found = viewModel.findCustomerByPhone(snapshot, raw)
                                    if (found != null) {
                                        customerName = found.name
                                        autoFillNote = "Auto-filled repeat customer: ${found.name}"
                                    } else {
                                        autoFillNote = null
                                    }
                                },
                                label = { Text(if (remainingUdhar > 0L) "Customer Mobile Number *" else "Customer Mobile Number") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sale_customer_phone_input")
                            )
                            if (autoFillNote != null) {
                                Text(autoFillNote!!, style = MaterialTheme.typography.labelMedium, color = EmeraldPrimary)
                            }
                            AutoSuggestField(
                                label = if (remainingUdhar > 0L) "Customer Name *" else "Customer Name (Optional)",
                                value = customerName,
                                onValueChange = { typed ->
                                    customerName = typed
                                    val match = customerSuggestions.firstOrNull { it.name.equals(typed, true) }
                                    if (match != null && customerPhone.isBlank()) customerPhone = match.phone
                                },
                                suggestions = customerSuggestions.map { it.name }
                            )
                            if (remainingUdhar > 0L) {
                                OutlinedTextField(
                                    value = promiseDate,
                                    onValueChange = { promiseDate = it },
                                    label = { Text("Due / Promise Date (Optional, e.g. 15 Dec 2026)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            SinglePhotoPickerTile(
                                label = "Optional Handover Photo",
                                fileName = handoverPhotoFile,
                                onPhotoSaved = { handoverPhotoFile = it },
                                onRemove = { handoverPhotoFile = "" },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // 5. Complete Sale CTA
                item {
                    DoubleTapSubmitButton(
                        text = "Complete Sale ($nextSaleNo • ${FormatUtils.formatPkr(netTotal)})",
                        isSaving = isSaving,
                        onClick = {
                            if (cart.isEmpty()) {
                                viewModel.emitToast("Add at least one phone to the bill", isError = true)
                                return@DoubleTapSubmitButton
                            }
                            if (remainingUdhar > 0L && (customerName.isBlank() || customerPhone.isBlank())) {
                                viewModel.emitToast("Customer Name & Mobile Number are required when Udhar > 0", isError = true)
                                return@DoubleTapSubmitButton
                            }
                            val items = cart.map { entry ->
                                val p = entry.phone
                                SoldLineItem(
                                    phoneId = p.id,
                                    brand = p.brand,
                                    model = p.model,
                                    ram = p.ram,
                                    rom = p.rom,
                                    color = p.color,
                                    imei1 = p.imei1,
                                    imei2 = p.imei2,
                                    serialNumber = p.serialNumber,
                                    category = p.category,
                                    ptaStatus = p.ptaStatus,
                                    conditionRating = p.conditionRating,
                                    purchasePrice = p.purchasePrice,
                                    salePrice = entry.salePrice
                                )
                            }
                            viewModel.submitSaleBatch(
                                customerName = customerName.ifBlank { "Walk-in Customer" },
                                customerPhone = customerPhone,
                                promiseDate = promiseDate,
                                handoverPhotoFile = handoverPhotoFile,
                                lineItems = items,
                                discount = clampedDiscount,
                                cashPaid = cashPaid,
                                jazzCashPaid = jazzPaid,
                                easypaisaPaid = easyPaid,
                                bankTransferPaid = bankPaid,
                                onInvoiceCreated = onInvoiceCreated
                            )
                        },
                        icon = Icons.Default.Receipt,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "complete_sale_button"
                    )
                }
            }
        }
    }
}
