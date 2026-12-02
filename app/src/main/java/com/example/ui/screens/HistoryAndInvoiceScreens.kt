package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.ShopSnapshot
import com.example.viewmodel.ShopViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    snapshot: ShopSnapshot,
    viewModel: ShopViewModel,
    privacyMode: Boolean,
    isSaving: Boolean,
    onBack: () -> Unit,
    onOpenSaleInvoice: (String) -> Unit,
    onOpenPurchaseInvoice: (String) -> Unit,
    onRequestProtectedAction: (String, () -> Unit) -> Unit
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableStateOf(0) } // 0 = Sales, 1 = Purchases
    var searchQuery by remember { mutableStateOf("") }

    var editingSale by remember { mutableStateOf<SaleInvoice?>(null) }
    var deletingSale by remember { mutableStateOf<SaleInvoice?>(null) }
    var editingPurchase by remember { mutableStateOf<PurchaseInvoice?>(null) }
    var deletingPurchase by remember { mutableStateOf<PurchaseInvoice?>(null) }

    val activeSales = remember(snapshot.sales, searchQuery) {
        snapshot.sales.filter { s ->
            s.status == RecordStatus.ACTIVE.value &&
                (searchQuery.isBlank() ||
                    s.invoiceNo.contains(searchQuery, true) ||
                    s.customerName.contains(searchQuery, true) ||
                    s.customerPhone.contains(searchQuery, true) ||
                    s.parsedSoldItems().any { it.displayTitle.contains(searchQuery, true) || it.imei1.contains(searchQuery, true) })
        }
    }

    val activePurchases = remember(snapshot.purchases, searchQuery) {
        snapshot.purchases.filter { p ->
            p.status == RecordStatus.ACTIVE.value &&
                (searchQuery.isBlank() ||
                    p.invoiceNo.contains(searchQuery, true) ||
                    p.partyName.contains(searchQuery, true) ||
                    p.partyPhone.contains(searchQuery, true) ||
                    p.dealerBillNo.contains(searchQuery, true))
        }
    }

    // Smart Delete Sale Dialog
    if (deletingSale != null) {
        val sale = deletingSale!!
        AlertDialog(
            onDismissRequest = { deletingSale = null },
            icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = CrimsonUdhar) },
            title = { Text("Smart Delete ${sale.invoiceNo}") },
            text = {
                Text("Choose how to delete this sale (${sale.phoneIds.size} phone${if (sale.phoneIds.size == 1) "" else "s"}):")
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DoubleTapSubmitButton(
                        text = "Delete & Return Phone(s) to Stock",
                        isSaving = isSaving,
                        containerColor = EmeraldPrimary,
                        onClick = {
                            viewModel.softDeleteSale(sale, returnPhonesToStock = true) { deletingSale = null }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DoubleTapSubmitButton(
                        text = "Delete Record Only",
                        isSaving = isSaving,
                        containerColor = CrimsonUdhar,
                        onClick = {
                            viewModel.softDeleteSale(sale, returnPhonesToStock = false) { deletingSale = null }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { deletingSale = null }, modifier = Modifier.align(Alignment.End)) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    // Edit Sale Dialog (supports editing prices, discount, payments & returning individual phones to stock)
    if (editingSale != null) {
        val sale = editingSale!!
        EditSaleDialog(
            sale = sale,
            isSaving = isSaving,
            onDismiss = { editingSale = null },
            onSave = { updatedSale, remainingItems, returnedIds ->
                viewModel.updateSale(updatedSale, remainingItems, returnedIds) { editingSale = null }
            }
        )
    }

    // Delete Purchase Dialog (with Sold-Purchase Protection)
    if (deletingPurchase != null) {
        val pur = deletingPurchase!!
        val phonesInPur = snapshot.phones.filter { it.purchaseId == pur.id && it.status != PhoneStatus.DELETED.value }
        val soldCount = phonesInPur.count { it.status == PhoneStatus.SOLD.value }
        AlertDialog(
            onDismissRequest = { deletingPurchase = null },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = if (soldCount > 0) AmberWarning else CrimsonUdhar) },
            title = { Text(if (soldCount > 0) "Sold-Purchase Protection" else "Delete ${pur.invoiceNo}?") },
            text = {
                if (soldCount > 0) {
                    Text("Cannot delete ${pur.invoiceNo} because $soldCount phone(s) from this bill are currently SOLD. Open Edit to remove only unsold IN_STOCK phones.")
                } else {
                    Text("Move ${pur.invoiceNo} and its ${phonesInPur.size} IN_STOCK unit(s) to the 30-Day Recycle Bin?")
                }
            },
            confirmButton = {
                if (soldCount == 0) {
                    DoubleTapSubmitButton(
                        text = "Move to Bin",
                        isSaving = isSaving,
                        containerColor = CrimsonUdhar,
                        onClick = {
                            viewModel.softDeletePurchase(pur) { deletingPurchase = null }
                        }
                    )
                } else {
                    Button(
                        onClick = {
                            deletingPurchase = null
                            editingPurchase = pur
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Open Edit")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPurchase = null }) { Text("Cancel") }
            }
        )
    }

    // Edit Purchase Dialog (allows removing unsold IN_STOCK units from bulk bills)
    if (editingPurchase != null) {
        val pur = editingPurchase!!
        val phonesInPur = snapshot.phones.filter { it.purchaseId == pur.id && it.status != PhoneStatus.DELETED.value }
        EditPurchaseDialog(
            purchase = pur,
            phonesInPurchase = phonesInPur,
            isSaving = isSaving,
            onDismiss = { editingPurchase = null },
            onSave = { updatedPur, remaining, removedIds ->
                viewModel.updatePurchase(updatedPur, remaining, removedIds) { editingPurchase = null }
            }
        )
    }

    Scaffold(
        containerColor = CanvasLightGray,
        topBar = {
            TopAppBar(
                title = { Text("Sales & Purchase History", style = MaterialTheme.typography.titleLarge, color = SlateNavy) },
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SearchBarField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search invoice #, party, model, IMEI..."
                )
            }
            item {
                TabRow(selectedTabIndex = selectedTab, containerColor = CardWhite) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Sales (${activeSales.size})") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Purchases (${activePurchases.size})") })
                }
            }

            if (selectedTab == 0) {
                if (activeSales.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.PointOfSale,
                            title = "No Sales Yet",
                            subtitle = "Completed customer invoices (SAL-XXXX) will appear here."
                        )
                    }
                } else {
                    items(activeSales, key = { it.id }) { sale ->
                        val isUdhar = sale.remainingUdhar > 0L
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenSaleInvoice(sale.id) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = CardWhite),
                            border = BorderStroke(1.dp, SubtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${sale.invoiceNo} • ${sale.customerName.ifBlank { "Walk-in" }}", style = MaterialTheme.typography.titleSmall, color = SlateNavy, fontWeight = FontWeight.Bold)
                                        Text("${FormatUtils.formatDateTime(sale.saleDateMillis)} • ${sale.phoneIds.size} unit(s)", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                    }
                                    StatusPillBadge(
                                        text = if (isUdhar) "UDHAR" else "PAID",
                                        backgroundColor = if (isUdhar) CrimsonContainer else EmeraldContainer,
                                        contentColor = if (isUdhar) OnCrimsonContainer else OnEmeraldContainer
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        MoneyText(sale.netTotal, privacyMode = false, color = SlateNavy, style = MaterialTheme.typography.titleMedium)
                                        if (!privacyMode) {
                                            Text(
                                                "Profit: ${FormatUtils.formatPkr(sale.netProfit)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (sale.netProfit >= 0L) EmeraldPrimary else CrimsonUdhar
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            onRequestProtectedAction("edit ${sale.invoiceNo}") { editingSale = sale }
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit sale", tint = SlateSecondary)
                                        }
                                        IconButton(onClick = {
                                            onRequestProtectedAction("delete ${sale.invoiceNo}") { deletingSale = sale }
                                        }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete sale", tint = CrimsonUdhar)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (activePurchases.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.AddBox,
                            title = "No Purchases Yet",
                            subtitle = "New & Used phone purchase invoices (PUR-XXXX) will appear here."
                        )
                    }
                } else {
                    items(activePurchases, key = { it.id }) { pur ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPurchaseInvoice(pur.id) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = CardWhite),
                            border = BorderStroke(1.dp, SubtleBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${pur.invoiceNo} • ${pur.partyName}", style = MaterialTheme.typography.titleSmall, color = SlateNavy, fontWeight = FontWeight.Bold)
                                        Text("${FormatUtils.formatDateTime(pur.purchaseDateMillis)} • ${pur.totalQuantity} pcs", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                    }
                                    StatusPillBadge(
                                        text = pur.category,
                                        backgroundColor = if (pur.category == "NEW") EmeraldContainer else AmberContainer,
                                        contentColor = if (pur.category == "NEW") OnEmeraldContainer else OnAmberContainer
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    MoneyText(pur.grandTotal, privacyMode = privacyMode, sensitive = true, color = EmeraldPrimary, style = MaterialTheme.typography.titleMedium)
                                    Row {
                                        IconButton(onClick = {
                                            onRequestProtectedAction("edit ${pur.invoiceNo}") { editingPurchase = pur }
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit purchase", tint = SlateSecondary)
                                        }
                                        IconButton(onClick = {
                                            onRequestProtectedAction("delete ${pur.invoiceNo}") { deletingPurchase = pur }
                                        }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete purchase", tint = CrimsonUdhar)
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
}

@Composable
private fun EditSaleDialog(
    sale: SaleInvoice,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (SaleInvoice, List<SoldLineItem>, List<String>) -> Unit
) {
    var custName by remember { mutableStateOf(sale.customerName) }
    var custPhone by remember { mutableStateOf(sale.customerPhone) }
    var promiseDate by remember { mutableStateOf(sale.promiseDate) }
    var discount by remember { mutableStateOf(sale.discount.toString()) }
    var cash by remember { mutableStateOf(sale.cashPaid.toString()) }
    var jazz by remember { mutableStateOf(sale.jazzCashPaid.toString()) }
    var easy by remember { mutableStateOf(sale.easypaisaPaid.toString()) }
    var bank by remember { mutableStateOf(sale.bankTransferPaid.toString()) }

    val items = remember { mutableStateListOf<SoldLineItem>().apply { addAll(sale.parsedSoldItems()) } }
    val returnedIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Sale ${sale.invoiceNo}") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(custName, { custName = it }, label = { Text("Customer Name") }, singleLine = true)
                OutlinedTextField(custPhone, { custPhone = it }, label = { Text("Customer Phone") }, singleLine = true)
                OutlinedTextField(promiseDate, { promiseDate = it }, label = { Text("Promise Date") }, singleLine = true)
                OutlinedTextField(discount, { discount = it.filter { c -> c.isDigit() } }, label = { Text("Discount (Rs.)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(cash, { cash = it.filter { c -> c.isDigit() } }, label = { Text("Cash") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(jazz, { jazz = it.filter { c -> c.isDigit() } }, label = { Text("JazzCash") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(easy, { easy = it.filter { c -> c.isDigit() } }, label = { Text("Easypaisa") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(bank, { bank = it.filter { c -> c.isDigit() } }, label = { Text("Bank") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                HorizontalDivider()
                Text("Sold Phones (${items.size}):", style = MaterialTheme.typography.titleSmall)
                items.forEachIndexed { idx, item ->
                    Surface(shape = RoundedCornerShape(10.dp), color = CanvasLightGray, border = BorderStroke(1.dp, SubtleBorder)) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${item.displayTitle} ${item.ramRomLabel}".trim(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                if (items.size > 1) {
                                    TextButton(
                                        onClick = {
                                            returnedIds.add(item.phoneId)
                                            items.removeAt(idx)
                                        }
                                    ) {
                                        Text("Return to Stock", color = CrimsonUdhar, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = item.salePrice.toString(),
                                onValueChange = { raw ->
                                    val v = raw.filter { it.isDigit() }.toLongOrNull() ?: 0L
                                    items[idx] = item.copy(salePrice = v)
                                },
                                label = { Text("Unit Sale Price (Rs.)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            DoubleTapSubmitButton(
                text = "Save Sale",
                isSaving = isSaving,
                onClick = {
                    onSave(
                        sale.copy(
                            customerName = custName.trim(),
                            customerPhone = custPhone.trim(),
                            promiseDate = promiseDate.trim(),
                            discount = discount.toLongOrNull() ?: 0L,
                            cashPaid = cash.toLongOrNull() ?: 0L,
                            jazzCashPaid = jazz.toLongOrNull() ?: 0L,
                            easypaisaPaid = easy.toLongOrNull() ?: 0L,
                            bankTransferPaid = bank.toLongOrNull() ?: 0L
                        ),
                        items.toList(),
                        returnedIds.toList()
                    )
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EditPurchaseDialog(
    purchase: PurchaseInvoice,
    phonesInPurchase: List<PhoneUnit>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (PurchaseInvoice, List<PhoneUnit>, List<String>) -> Unit
) {
    var partyName by remember { mutableStateOf(purchase.partyName) }
    var partyPhone by remember { mutableStateOf(purchase.partyPhone) }
    var dealerBillNo by remember { mutableStateOf(purchase.dealerBillNo) }
    var sellerCnic by remember { mutableStateOf(purchase.sellerCnic) }
    var sellerAddress by remember { mutableStateOf(purchase.sellerAddress) }

    val remaining = remember { mutableStateListOf<PhoneUnit>().apply { addAll(phonesInPurchase) } }
    val removedIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Purchase ${purchase.invoiceNo}") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(partyName, { partyName = it }, label = { Text("Supplier / Seller Name") }, singleLine = true)
                OutlinedTextField(partyPhone, { partyPhone = it }, label = { Text("Mobile Number") }, singleLine = true)
                if (purchase.category == PhoneCategory.NEW.value) {
                    OutlinedTextField(dealerBillNo, { dealerBillNo = it }, label = { Text("Dealer Bill No.") }, singleLine = true)
                } else {
                    OutlinedTextField(sellerCnic, { sellerCnic = it }, label = { Text("CNIC") }, singleLine = true)
                    OutlinedTextField(sellerAddress, { sellerAddress = it }, label = { Text("Address") }, singleLine = true)
                }
                HorizontalDivider()
                Text("Units in Bill (${remaining.size}):", style = MaterialTheme.typography.titleSmall)
                remaining.forEach { phone ->
                    val isSold = phone.status == PhoneStatus.SOLD.value
                    Surface(shape = RoundedCornerShape(10.dp), color = CanvasLightGray, border = BorderStroke(1.dp, SubtleBorder)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${phone.displayTitle} ${phone.ramRomLabel}".trim(), style = MaterialTheme.typography.labelLarge)
                                Text("IMEI: ${phone.imei1.ifBlank { "N/A" }} • ${phone.status}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            }
                            if (isSold) {
                                StatusPillBadge("SOLD", InfoBlueContainer, OnInfoBlueContainer)
                            } else if (remaining.size > 1) {
                                IconButton(
                                    onClick = {
                                        removedIds.add(phone.id)
                                        remaining.remove(phone)
                                    }
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove unsold phone", tint = CrimsonUdhar)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            DoubleTapSubmitButton(
                text = "Save Purchase",
                isSaving = isSaving,
                onClick = {
                    onSave(
                        purchase.copy(
                            partyName = partyName.trim(),
                            partyPhone = partyPhone.trim(),
                            dealerBillNo = dealerBillNo.trim(),
                            sellerCnic = sellerCnic.trim(),
                            sellerAddress = sellerAddress.trim()
                        ),
                        remaining.toList(),
                        removedIds.toList()
                    )
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// =========================================================================
// UNIFIED INVOICE & RECEIPT VIEWER (PUR-XXXX / SAL-XXXX / PAY-XXXX)
// =========================================================================

enum class InvoiceKind { PURCHASE, SALE, PAYMENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoiceViewerScreen(
    kind: InvoiceKind,
    recordId: String,
    snapshot: ShopSnapshot,
    privacyMode: Boolean,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val profile = snapshot.profile

    val purchase = if (kind == InvoiceKind.PURCHASE) snapshot.purchases.firstOrNull { it.id == recordId } else null
    val sale = if (kind == InvoiceKind.SALE) snapshot.sales.firstOrNull { it.id == recordId } else null
    val payment = if (kind == InvoiceKind.PAYMENT) snapshot.payments.firstOrNull { it.id == recordId } else null

    val purchasePhones = remember(purchase, snapshot.phones) {
        if (purchase == null) emptyList()
        else snapshot.phones.filter { it.purchaseId == purchase.id && it.status != PhoneStatus.DELETED.value }
    }

    fun exportPdf(printInsteadOfShare: Boolean) {
        val pdfFile = when (kind) {
            InvoiceKind.PURCHASE -> {
                val p = purchase ?: return
                val meta = mutableListOf(
                    "Invoice No" to p.invoiceNo,
                    "Date & Time" to FormatUtils.formatDateTime(p.purchaseDateMillis),
                    (if (p.category == "USED") "Seller" else "Supplier") to "${p.partyName} (${p.partyPhone})"
                )
                if (p.dealerBillNo.isNotBlank()) meta.add("Dealer Bill #" to p.dealerBillNo)
                if (p.sellerCnic.isNotBlank()) meta.add("Seller CNIC" to p.sellerCnic)
                if (p.sellerAddress.isNotBlank()) meta.add("Address" to p.sellerAddress)
                val rows = purchasePhones.mapIndexed { i, u ->
                    "${i + 1}. ${u.displayTitle} | ${u.ramRomLabel} | ${u.color} | IMEI1:${u.imei1} | IMEI2:${u.imei2} | SN:${u.serialNumber} | ${FormatUtils.formatPkr(u.purchasePrice)}"
                }
                val totals = listOf(
                    "Total Quantity" to "${purchasePhones.size} unit(s)",
                    "Grand Total" to FormatUtils.formatPkr(p.grandTotal)
                )
                ImageAndExportUtils.createInvoicePdfFile(
                    context = context,
                    fileNamePrefix = p.invoiceNo,
                    profile = profile,
                    badgeText = "PURCHASED",
                    badgeColorHex = AndroidColor.parseColor("#059669"),
                    headerMeta = meta,
                    tableHeader = "#  Model | RAM/ROM | Color | IMEI 1 | IMEI 2 | Serial | Price",
                    tableRows = rows,
                    totalsLines = totals
                )
            }
            InvoiceKind.SALE -> {
                val s = sale ?: return
                val items = s.parsedSoldItems()
                val isUdhar = s.remainingUdhar > 0L
                val meta = mutableListOf(
                    "Invoice No" to s.invoiceNo,
                    "Date & Time" to FormatUtils.formatDateTime(s.saleDateMillis),
                    "Customer" to "${s.customerName.ifBlank { "Walk-in" }} (${s.customerPhone})"
                )
                if (s.promiseDate.isNotBlank()) meta.add("Promise Date" to s.promiseDate)
                val rows = items.mapIndexed { i, it ->
                    "${i + 1}. ${it.displayTitle} | ${it.ramRomLabel} | ${it.color} | IMEI1:${it.imei1} | IMEI2:${it.imei2} | SN:${it.serialNumber} | ${it.ptaStatus} | ${FormatUtils.formatPkr(it.salePrice)}"
                }
                val totals = mutableListOf<Pair<String, String>>()
                totals.add("Subtotal" to FormatUtils.formatPkr(s.subtotal))
                if (s.discount > 0L) totals.add("Discount" to "- ${FormatUtils.formatPkr(s.discount)}")
                totals.add("Net Total" to FormatUtils.formatPkr(s.netTotal))
                val splitParts = listOfNotNull(
                    s.cashPaid.takeIf { it > 0L }?.let { "Cash: ${FormatUtils.formatPkr(it)}" },
                    s.jazzCashPaid.takeIf { it > 0L }?.let { "JazzCash: ${FormatUtils.formatPkr(it)}" },
                    s.easypaisaPaid.takeIf { it > 0L }?.let { "Easypaisa: ${FormatUtils.formatPkr(it)}" },
                    s.bankTransferPaid.takeIf { it > 0L }?.let { "Bank: ${FormatUtils.formatPkr(it)}" }
                ).joinToString(", ")
                totals.add("Paid Amount" to "${FormatUtils.formatPkr(s.totalReceived)}${if (splitParts.isNotBlank()) " ($splitParts)" else ""}")
                totals.add("Remaining Baqaya" to FormatUtils.formatPkr(s.remainingUdhar))

                ImageAndExportUtils.createInvoicePdfFile(
                    context = context,
                    fileNamePrefix = s.invoiceNo,
                    profile = profile,
                    badgeText = if (isUdhar) "UDHAR / BAQAYA" else "PAID",
                    badgeColorHex = AndroidColor.parseColor(if (isUdhar) "#DC2626" else "#059669"),
                    headerMeta = meta,
                    tableHeader = "#  Model | RAM/ROM | Color | IMEI 1 | IMEI 2 | Serial | PTA | Sale Price",
                    tableRows = rows,
                    totalsLines = totals
                )
            }
            InvoiceKind.PAYMENT -> {
                val pay = payment ?: return
                val meta = listOf(
                    "Receipt No" to pay.receiptNo,
                    "Sale Invoice" to pay.saleInvoiceNo,
                    "Date & Time" to FormatUtils.formatDateTime(pay.paymentDateMillis),
                    "Customer" to "${pay.customerName} (${pay.customerPhone})"
                )
                val rows = listOfNotNull(
                    pay.cashAmount.takeIf { it > 0L }?.let { "Cash: ${FormatUtils.formatPkr(it)}" },
                    pay.jazzCashAmount.takeIf { it > 0L }?.let { "JazzCash: ${FormatUtils.formatPkr(it)}" },
                    pay.easypaisaAmount.takeIf { it > 0L }?.let { "Easypaisa: ${FormatUtils.formatPkr(it)}" },
                    pay.bankTransferAmount.takeIf { it > 0L }?.let { "Bank Transfer: ${FormatUtils.formatPkr(it)}" },
                    pay.note.takeIf { it.isNotBlank() }?.let { "Note: $it" }
                )
                ImageAndExportUtils.createInvoicePdfFile(
                    context = context,
                    fileNamePrefix = pay.receiptNo,
                    profile = profile,
                    badgeText = "PAYMENT RECEIVED",
                    badgeColorHex = AndroidColor.parseColor("#059669"),
                    headerMeta = meta,
                    tableHeader = "Payment Channel Breakdown",
                    tableRows = rows,
                    totalsLines = listOf("Total Paid" to FormatUtils.formatPkr(pay.totalAmount))
                )
            }
        }

        val docLabel = purchase?.invoiceNo ?: sale?.invoiceNo ?: payment?.receiptNo ?: "Invoice"
        if (printInsteadOfShare) {
            ImageAndExportUtils.printPdfFile(context, pdfFile, docLabel)
        } else {
            ImageAndExportUtils.sharePdfFile(context, pdfFile, "${profile.shopName} - $docLabel")
        }
    }

    Scaffold(
        containerColor = CanvasLightGray,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = purchase?.invoiceNo ?: sale?.invoiceNo ?: payment?.receiptNo ?: "Invoice",
                        style = MaterialTheme.typography.titleLarge,
                        color = SlateNavy
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { exportPdf(printInsteadOfShare = false) }) {
                        Icon(Icons.Default.Share, contentDescription = "Share Invoice PDF", tint = EmeraldPrimary)
                    }
                    IconButton(onClick = { exportPdf(printInsteadOfShare = true) }) {
                        Icon(Icons.Default.Print, contentDescription = "Print Invoice", tint = SlateNavy)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CardWhite)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                border = BorderStroke(1.dp, SubtleBorder)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Shop Header + Stamp
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.shopName.ifBlank { ShopDefaults.SHOP_NAME }, style = MaterialTheme.typography.titleLarge, color = SlateNavy, fontWeight = FontWeight.ExtraBold)
                            Text(profile.tagline.ifBlank { ShopDefaults.TAGLINE }, style = MaterialTheme.typography.labelLarge, color = EmeraldPrimary)
                            Text(profile.address.ifBlank { ShopDefaults.ADDRESS }, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            if (profile.phone.isNotBlank()) {
                                Text("Ph: ${profile.phone}", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            }
                        }
                        val (stampText, stampBg, stampFg) = when (kind) {
                            InvoiceKind.PURCHASE -> Triple("PURCHASED", EmeraldContainer, OnEmeraldContainer)
                            InvoiceKind.PAYMENT -> Triple("RECEIVED", EmeraldContainer, OnEmeraldContainer)
                            InvoiceKind.SALE -> if ((sale?.remainingUdhar ?: 0L) > 0L) {
                                Triple("UDHAR / BAQAYA", CrimsonContainer, OnCrimsonContainer)
                            } else {
                                Triple("PAID", EmeraldContainer, OnEmeraldContainer)
                            }
                        }
                        StatusPillBadge(stampText, stampBg, stampFg)
                    }

                    HorizontalDivider(color = SubtleBorder)

                    when {
                        purchase != null -> {
                            InvoiceMetaRow("Invoice #", purchase.invoiceNo)
                            InvoiceMetaRow("Date & Time", FormatUtils.formatDateTime(purchase.purchaseDateMillis))
                            InvoiceMetaRow(if (purchase.category == "USED") "Seller" else "Supplier", purchase.partyName)
                            if (purchase.partyPhone.isNotBlank()) InvoiceMetaRow("Mobile", purchase.partyPhone)
                            if (purchase.dealerBillNo.isNotBlank()) InvoiceMetaRow("Dealer Bill #", purchase.dealerBillNo)
                            if (purchase.sellerCnic.isNotBlank()) InvoiceMetaRow("Seller CNIC", purchase.sellerCnic)
                            if (purchase.sellerAddress.isNotBlank()) InvoiceMetaRow("Address", purchase.sellerAddress)

                            if (purchase.cnicFrontFile.isNotBlank() || purchase.cnicBackFile.isNotBlank() || purchase.sellerPhotoFile.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        "CNIC Front" to purchase.cnicFrontFile,
                                        "CNIC Back" to purchase.cnicBackFile,
                                        "Seller" to purchase.sellerPhotoFile
                                    ).filter { it.second.isNotBlank() }.forEach { (lbl, file) ->
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            LocalPhotoThumbnail(file, lbl, Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)))
                                            Text(lbl, style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = SubtleBorder)
                            Text("Itemized Phones (${purchasePhones.size})", style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                            purchasePhones.forEachIndexed { idx, u ->
                                Surface(shape = RoundedCornerShape(10.dp), color = CanvasLightGray, border = BorderStroke(1.dp, SubtleBorder)) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${idx + 1}. ${u.displayTitle} ${u.ramRomLabel}".trim(), style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                                            MoneyText(u.purchasePrice, privacyMode = privacyMode, sensitive = true, color = EmeraldPrimary, style = MaterialTheme.typography.labelLarge)
                                        }
                                        Text("${u.color} • ${u.ptaStatus} ${if (u.conditionRating.isNotBlank()) "• Cond: ${u.conditionRating}" else ""}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                        if (u.imei1.isNotBlank()) CopyableCodeRow("IMEI 1", u.imei1)
                                        if (u.imei2.isNotBlank()) CopyableCodeRow("IMEI 2", u.imei2)
                                        if (u.serialNumber.isNotBlank()) CopyableCodeRow("Serial", u.serialNumber)
                                    }
                                }
                            }
                            HorizontalDivider(color = SubtleBorder)
                            InvoiceMetaRow("Total Quantity", "${purchasePhones.size} unit(s)")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Grand Total", style = MaterialTheme.typography.titleMedium, color = SlateNavy, fontWeight = FontWeight.Bold)
                                MoneyText(purchase.grandTotal, privacyMode = privacyMode, sensitive = true, color = EmeraldPrimary, style = MaterialTheme.typography.titleLarge)
                            }
                        }

                        sale != null -> {
                            val items = sale.parsedSoldItems()
                            InvoiceMetaRow("Invoice #", sale.invoiceNo)
                            InvoiceMetaRow("Date & Time", FormatUtils.formatDateTime(sale.saleDateMillis))
                            InvoiceMetaRow("Customer", sale.customerName.ifBlank { "Walk-in Customer" })
                            if (sale.customerPhone.isNotBlank()) InvoiceMetaRow("Mobile", sale.customerPhone)
                            if (sale.promiseDate.isNotBlank()) InvoiceMetaRow("Promise Date", sale.promiseDate)

                            HorizontalDivider(color = SubtleBorder)
                            Text("Sold Phones (${items.size})", style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                            items.forEachIndexed { idx, it ->
                                Surface(shape = RoundedCornerShape(10.dp), color = CanvasLightGray, border = BorderStroke(1.dp, SubtleBorder)) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${idx + 1}. ${it.displayTitle} ${it.ramRomLabel}".trim(), style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                                            MoneyText(it.salePrice, privacyMode = false, color = SlateNavy, style = MaterialTheme.typography.labelLarge)
                                        }
                                        Text("${it.color} • ${it.category} • ${it.ptaStatus} ${if (it.conditionRating.isNotBlank()) "• ${it.conditionRating}" else ""}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                        if (it.imei1.isNotBlank()) CopyableCodeRow("IMEI 1", it.imei1)
                                        if (it.imei2.isNotBlank()) CopyableCodeRow("IMEI 2", it.imei2)
                                        if (it.serialNumber.isNotBlank()) CopyableCodeRow("Serial", it.serialNumber)
                                    }
                                }
                            }

                            HorizontalDivider(color = SubtleBorder)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Subtotal", color = SlateSecondary)
                                MoneyText(sale.subtotal, privacyMode = false)
                            }
                            if (sale.discount > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Discount", color = AmberWarning)
                                    Text("- ${FormatUtils.formatPkr(sale.discount)}", color = AmberWarning, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Net Total", style = MaterialTheme.typography.titleMedium, color = SlateNavy, fontWeight = FontWeight.Bold)
                                MoneyText(sale.netTotal, privacyMode = false, color = EmeraldPrimary, style = MaterialTheme.typography.titleLarge)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Paid Amount", color = SlateSecondary)
                                MoneyText(sale.totalReceived, privacyMode = false, color = EmeraldPrimary)
                            }
                            val splitInfo = listOfNotNull(
                                sale.cashPaid.takeIf { it > 0L }?.let { "Cash: ${FormatUtils.formatPkr(it)}" },
                                sale.jazzCashPaid.takeIf { it > 0L }?.let { "JazzCash: ${FormatUtils.formatPkr(it)}" },
                                sale.easypaisaPaid.takeIf { it > 0L }?.let { "Easypaisa: ${FormatUtils.formatPkr(it)}" },
                                sale.bankTransferPaid.takeIf { it > 0L }?.let { "Bank: ${FormatUtils.formatPkr(it)}" }
                            ).joinToString(" | ")
                            if (splitInfo.isNotBlank()) {
                                Text("Initial Split: $splitInfo", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Remaining Baqaya", color = if (sale.remainingUdhar > 0L) CrimsonUdhar else SlateSecondary, fontWeight = FontWeight.Bold)
                                MoneyText(sale.remainingUdhar, privacyMode = false, color = if (sale.remainingUdhar > 0L) CrimsonUdhar else EmeraldPrimary, style = MaterialTheme.typography.titleMedium)
                            }
                            if (sale.handoverPhotoFile.isNotBlank()) {
                                LocalPhotoThumbnail(sale.handoverPhotoFile, "Handover photo", Modifier.size(90.dp).clip(RoundedCornerShape(10.dp)))
                            }
                        }

                        payment != null -> {
                            InvoiceMetaRow("Receipt #", payment.receiptNo)
                            InvoiceMetaRow("Against Sale", payment.saleInvoiceNo)
                            InvoiceMetaRow("Date & Time", FormatUtils.formatDateTime(payment.paymentDateMillis))
                            InvoiceMetaRow("Customer", payment.customerName)
                            if (payment.customerPhone.isNotBlank()) InvoiceMetaRow("Mobile", payment.customerPhone)
                            HorizontalDivider(color = SubtleBorder)
                            if (payment.cashAmount > 0L) InvoiceMetaRow("Cash", FormatUtils.formatPkr(payment.cashAmount))
                            if (payment.jazzCashAmount > 0L) InvoiceMetaRow("JazzCash", FormatUtils.formatPkr(payment.jazzCashAmount))
                            if (payment.easypaisaAmount > 0L) InvoiceMetaRow("Easypaisa", FormatUtils.formatPkr(payment.easypaisaAmount))
                            if (payment.bankTransferAmount > 0L) InvoiceMetaRow("Bank Transfer", FormatUtils.formatPkr(payment.bankTransferAmount))
                            if (payment.note.isNotBlank()) InvoiceMetaRow("Note", payment.note)
                            HorizontalDivider(color = SubtleBorder)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total Received", style = MaterialTheme.typography.titleMedium, color = SlateNavy, fontWeight = FontWeight.Bold)
                                MoneyText(payment.totalAmount, privacyMode = false, color = EmeraldPrimary, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
            }

            // Share / Download / Print Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { exportPdf(printInsteadOfShare = false) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share / Save PDF")
                }
                OutlinedButton(
                    onClick = { exportPdf(printInsteadOfShare = true) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, SlateNavy),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, tint = SlateNavy, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Print Invoice", color = SlateNavy)
                }
            }
        }
    }
}

@Composable
private fun InvoiceMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
        Text(value, style = MaterialTheme.typography.bodySmall, color = SlateNavy, fontWeight = FontWeight.SemiBold)
    }
}
