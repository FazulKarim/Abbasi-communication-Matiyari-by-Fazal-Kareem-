package com.example.ui.screens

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
fun UdharScreen(
    snapshot: ShopSnapshot,
    viewModel: ShopViewModel,
    isSaving: Boolean,
    onBack: () -> Unit,
    onOpenSaleInvoice: (String) -> Unit,
    onOpenPaymentReceipt: (String) -> Unit,
    onRequestProtectedAction: (String, () -> Unit) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf(0) } // 0 = Pending Udhar, 1 = Payment Receipts
    var searchQuery by remember { mutableStateOf("") }
    var receiveForSale by remember { mutableStateOf<SaleInvoice?>(null) }
    var editingPayment by remember { mutableStateOf<UdharPayment?>(null) }
    var deletingPayment by remember { mutableStateOf<UdharPayment?>(null) }

    val pendingSales = remember(snapshot.sales, searchQuery) {
        snapshot.sales.filter { s ->
            s.status == RecordStatus.ACTIVE.value &&
                s.remainingUdhar > 0L &&
                (searchQuery.isBlank() ||
                    s.customerName.contains(searchQuery, true) ||
                    s.customerPhone.contains(searchQuery, true) ||
                    s.invoiceNo.contains(searchQuery, true))
        }
    }

    val activePayments = remember(snapshot.payments, searchQuery) {
        snapshot.payments.filter { p ->
            p.status == RecordStatus.ACTIVE.value &&
                (searchQuery.isBlank() ||
                    p.customerName.contains(searchQuery, true) ||
                    p.customerPhone.contains(searchQuery, true) ||
                    p.receiptNo.contains(searchQuery, true) ||
                    p.saleInvoiceNo.contains(searchQuery, true))
        }
    }

    val totalPending = remember(pendingSales) { pendingSales.sumOf { it.remainingUdhar } }

    if (receiveForSale != null) {
        val sale = receiveForSale!!
        ReceiveUdharPaymentDialog(
            sale = sale,
            nextReceiptNo = viewModel.nextPaymentReceiptNo(snapshot),
            isSaving = isSaving,
            onDismiss = { receiveForSale = null },
            onConfirm = { cash, jazz, easy, bank, note ->
                viewModel.receiveUdharPayment(
                    targetSale = sale,
                    cash = cash,
                    jazzCash = jazz,
                    easypaisa = easy,
                    bankTransfer = bank,
                    note = note,
                    onReceiptCreated = { payId ->
                        receiveForSale = null
                        onOpenPaymentReceipt(payId)
                    }
                )
            }
        )
    }

    if (editingPayment != null) {
        val pay = editingPayment!!
        EditPaymentDialog(
            payment = pay,
            isSaving = isSaving,
            onDismiss = { editingPayment = null },
            onSave = { updated ->
                viewModel.updateUdharPayment(updated) { editingPayment = null }
            }
        )
    }

    if (deletingPayment != null) {
        val pay = deletingPayment!!
        AlertDialog(
            onDismissRequest = { deletingPayment = null },
            title = { Text("Delete Payment ${pay.receiptNo}?") },
            text = {
                Text("Deleting this installment payment (${FormatUtils.formatPkr(pay.totalAmount)}) will automatically recalculate ${pay.saleInvoiceNo} and re-open it to UDHAR / BAQAYA if balance becomes > 0.")
            },
            confirmButton = {
                DoubleTapSubmitButton(
                    text = "Delete Payment",
                    isSaving = isSaving,
                    containerColor = CrimsonUdhar,
                    onClick = { viewModel.softDeleteUdharPayment(pay) { deletingPayment = null } }
                )
            },
            dismissButton = {
                TextButton(onClick = { deletingPayment = null }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        containerColor = CanvasLightGray,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Udhar / Baqaya", style = MaterialTheme.typography.titleLarge, color = SlateNavy)
                        Text("Total Pending: ${FormatUtils.formatPkr(totalPending)}", style = MaterialTheme.typography.labelMedium, color = CrimsonUdhar)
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
            item {
                SearchBarField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search customer, mobile, SAL/PAY no..."
                )
            }
            item {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = CardWhite
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Pending (${pendingSales.size})") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Receipts (${activePayments.size})") }
                    )
                }
            }

            if (selectedTab == 0) {
                if (pendingSales.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.CheckCircle,
                            title = "No Pending Udhar",
                            subtitle = "All customer invoices are currently settled."
                        )
                    }
                } else {
                    items(pendingSales, key = { it.id }) { sale ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenSaleInvoice(sale.id) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = CardWhite),
                            border = BorderStroke(1.dp, CrimsonUdhar.copy(alpha = 0.3f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sale.customerName.ifBlank { "Customer" },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SlateNavy,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${sale.invoiceNo} • ${sale.customerPhone} • ${FormatUtils.formatDateOnly(sale.saleDateMillis)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateMuted
                                        )
                                        if (sale.promiseDate.isNotBlank()) {
                                            Text(
                                                text = "Promise Date: ${sale.promiseDate}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = AmberWarning
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        StatusPillBadge("UDHAR", CrimsonContainer, OnCrimsonContainer)
                                        Spacer(Modifier.height(4.dp))
                                        MoneyText(sale.remainingUdhar, privacyMode = false, color = CrimsonUdhar, style = MaterialTheme.typography.titleMedium)
                                    }
                                }

                                Text(
                                    text = "Bill: ${FormatUtils.formatPkr(sale.netTotal)} | Paid: ${FormatUtils.formatPkr(sale.totalReceived)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateSecondary
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedIconButton(
                                        onClick = { FormatUtils.launchCall(context, sale.customerPhone) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = "Call customer", tint = EmeraldPrimary)
                                    }
                                    OutlinedIconButton(
                                        onClick = {
                                            val reminder = "Assalam-o-Alaikum ${sale.customerName}, reminder from ${snapshot.profile.shopName}: Remaining Baqaya for Invoice ${sale.invoiceNo} is ${FormatUtils.formatPkr(sale.remainingUdhar)}."
                                            FormatUtils.launchWhatsApp(context, sale.customerPhone, reminder)
                                        },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Default.Chat, contentDescription = "WhatsApp reminder", tint = EasypaisaGreen)
                                    }
                                    Button(
                                        onClick = { receiveForSale = sale },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("receive_udhar_${sale.invoiceNo}")
                                    ) {
                                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Receive Payment")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (activePayments.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.ReceiptLong,
                            title = "No Payment Receipts Yet",
                            subtitle = "Udhar installment receipts (PAY-XXXX) appear here once recorded."
                        )
                    }
                } else {
                    items(activePayments, key = { it.id }) { pay ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPaymentReceipt(pay.id) },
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
                                    Text("${pay.receiptNo} • ${pay.customerName}", style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                                    Text("Against ${pay.saleInvoiceNo} • ${FormatUtils.formatDateTime(pay.paymentDateMillis)}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                    MoneyText(pay.totalAmount, privacyMode = false, color = EmeraldPrimary, style = MaterialTheme.typography.labelLarge)
                                }
                                Row {
                                    IconButton(onClick = {
                                        onRequestProtectedAction("edit payment ${pay.receiptNo}") { editingPayment = pay }
                                    }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit payment", tint = SlateSecondary)
                                    }
                                    IconButton(onClick = {
                                        onRequestProtectedAction("delete payment ${pay.receiptNo}") { deletingPayment = pay }
                                    }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete payment", tint = CrimsonUdhar)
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
private fun ReceiveUdharPaymentDialog(
    sale: SaleInvoice,
    nextReceiptNo: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long, Long, Long, String) -> Unit
) {
    var cash by remember { mutableStateOf(sale.remainingUdhar.toString()) }
    var jazz by remember { mutableStateOf("0") }
    var easy by remember { mutableStateOf("0") }
    var bank by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("") }

    val total = (cash.toLongOrNull() ?: 0L) + (jazz.toLongOrNull() ?: 0L) +
        (easy.toLongOrNull() ?: 0L) + (bank.toLongOrNull() ?: 0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Receive Payment ($nextReceiptNo)")
                Text("${sale.customerName} • Remaining: ${FormatUtils.formatPkr(sale.remainingUdhar)}", style = MaterialTheme.typography.labelMedium, color = CrimsonUdhar)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(cash, { cash = it.filter { c -> c.isDigit() } }, label = { Text("Cash") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(jazz, { jazz = it.filter { c -> c.isDigit() } }, label = { Text("JazzCash") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(easy, { easy = it.filter { c -> c.isDigit() } }, label = { Text("Easypaisa") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(bank, { bank = it.filter { c -> c.isDigit() } }, label = { Text("Bank") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note (Optional)") }, singleLine = true)
                Text("Total Receiving: ${FormatUtils.formatPkr(total)}", style = MaterialTheme.typography.titleSmall, color = EmeraldPrimary)
            }
        },
        confirmButton = {
            DoubleTapSubmitButton(
                text = "Save Receipt",
                isSaving = isSaving,
                enabled = total > 0L,
                onClick = {
                    onConfirm(
                        cash.toLongOrNull() ?: 0L,
                        jazz.toLongOrNull() ?: 0L,
                        easy.toLongOrNull() ?: 0L,
                        bank.toLongOrNull() ?: 0L,
                        note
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
private fun EditPaymentDialog(
    payment: UdharPayment,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (UdharPayment) -> Unit
) {
    var cash by remember { mutableStateOf(payment.cashAmount.toString()) }
    var jazz by remember { mutableStateOf(payment.jazzCashAmount.toString()) }
    var easy by remember { mutableStateOf(payment.easypaisaAmount.toString()) }
    var bank by remember { mutableStateOf(payment.bankTransferAmount.toString()) }
    var note by remember { mutableStateOf(payment.note) }

    val total = (cash.toLongOrNull() ?: 0L) + (jazz.toLongOrNull() ?: 0L) +
        (easy.toLongOrNull() ?: 0L) + (bank.toLongOrNull() ?: 0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Payment ${payment.receiptNo}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(cash, { cash = it.filter { c -> c.isDigit() } }, label = { Text("Cash") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(jazz, { jazz = it.filter { c -> c.isDigit() } }, label = { Text("JazzCash") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(easy, { easy = it.filter { c -> c.isDigit() } }, label = { Text("Easypaisa") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(bank, { bank = it.filter { c -> c.isDigit() } }, label = { Text("Bank") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note") }, singleLine = true)
                Text("New Total: ${FormatUtils.formatPkr(total)}", style = MaterialTheme.typography.titleSmall, color = EmeraldPrimary)
            }
        },
        confirmButton = {
            DoubleTapSubmitButton(
                text = "Update Payment",
                isSaving = isSaving,
                onClick = {
                    onSave(
                        payment.copy(
                            cashAmount = cash.toLongOrNull() ?: 0L,
                            jazzCashAmount = jazz.toLongOrNull() ?: 0L,
                            easypaisaAmount = easy.toLongOrNull() ?: 0L,
                            bankTransferAmount = bank.toLongOrNull() ?: 0L,
                            totalAmount = total,
                            note = note.trim()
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

// =========================================================================
// AUTO-GENERATED CUSTOMERS & SUPPLIERS DIRECTORY
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectoryScreen(
    snapshot: ShopSnapshot,
    viewModel: ShopViewModel,
    onBack: () -> Unit,
    onOpenSaleInvoice: (String) -> Unit,
    onOpenPurchaseInvoice: (String) -> Unit,
    onOpenPaymentReceipt: (String) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf(0) } // 0 = Customers, 1 = Suppliers
    var onlyWithUdhar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf<CustomerSummary?>(null) }
    var selectedSupplier by remember { mutableStateOf<SupplierSummary?>(null) }

    val customers = remember(snapshot, onlyWithUdhar, searchQuery) {
        viewModel.computeCustomers(snapshot).filter { c ->
            (!onlyWithUdhar || c.totalUdhar > 0L) &&
                (searchQuery.isBlank() || c.name.contains(searchQuery, true) || c.phone.contains(searchQuery, true))
        }
    }

    val suppliers = remember(snapshot, searchQuery) {
        viewModel.computeSuppliers(snapshot).filter { s ->
            searchQuery.isBlank() || s.name.contains(searchQuery, true) || s.phone.contains(searchQuery, true)
        }
    }

    if (selectedCustomer != null) {
        val cust = selectedCustomer!!
        // Combined chronological Sales & Payments history
        val timeline = remember(cust) {
            val entries = mutableListOf<Triple<Long, String, Pair<String, () -> Unit>>>()
            cust.sales.forEach { s ->
                entries.add(
                    Triple(
                        s.saleDateMillis,
                        "${s.invoiceNo} • Sale (${s.phoneIds.size} unit${if (s.phoneIds.size == 1) "" else "s"})",
                        "${FormatUtils.formatPkr(s.netTotal)} • ${s.paymentStatus}" to {
                            selectedCustomer = null
                            onOpenSaleInvoice(s.id)
                        }
                    )
                )
            }
            cust.payments.forEach { p ->
                entries.add(
                    Triple(
                        p.paymentDateMillis,
                        "${p.receiptNo} • Udhar Payment (${p.saleInvoiceNo})",
                        "+ ${FormatUtils.formatPkr(p.totalAmount)}" to {
                            selectedCustomer = null
                            onOpenPaymentReceipt(p.id)
                        }
                    )
                )
            }
            entries.sortedByDescending { it.first }
        }
        AlertDialog(
            onDismissRequest = { selectedCustomer = null },
            title = {
                Column {
                    Text(cust.name)
                    Text("${cust.phone.ifBlank { "No Phone" }} • ${cust.totalDeals} Deals (${cust.totalUnits} pcs)", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (cust.totalUdhar > 0L) {
                        StatusPillBadge("Pending Udhar: ${FormatUtils.formatPkr(cust.totalUdhar)}", CrimsonContainer, OnCrimsonContainer)
                    }
                    Text("Tap any row to open exact Invoice / Receipt:", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                    timeline.forEach { (time, title, subAndClick) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CanvasLightGray,
                            border = BorderStroke(1.dp, SubtleBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { subAndClick.second() }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                                Text("${FormatUtils.formatDateTime(time)} • ${subAndClick.first}", style = MaterialTheme.typography.bodySmall, color = SlateSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedCustomer = null }) { Text("Close") }
            }
        )
    }

    if (selectedSupplier != null) {
        val sup = selectedSupplier!!
        AlertDialog(
            onDismissRequest = { selectedSupplier = null },
            title = {
                Column {
                    Text(sup.name)
                    Text("${sup.phone.ifBlank { "No Phone" }} • ${sup.totalDeals} Bills (${sup.totalUnits} pcs)", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Tap any purchase bill to view invoice:", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                    sup.purchases.forEach { pur ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CanvasLightGray,
                            border = BorderStroke(1.dp, SubtleBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSupplier = null
                                    onOpenPurchaseInvoice(pur.id)
                                }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("${pur.invoiceNo} • ${pur.category} (${pur.totalQuantity} pcs)", style = MaterialTheme.typography.titleSmall, color = SlateNavy)
                                Text("${FormatUtils.formatDateTime(pur.purchaseDateMillis)} • ${FormatUtils.formatPkr(pur.grandTotal)}", style = MaterialTheme.typography.bodySmall, color = EmeraldPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedSupplier = null }) { Text("Close") }
            }
        )
    }

    Scaffold(
        containerColor = CanvasLightGray,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Customers & Suppliers", style = MaterialTheme.typography.titleLarge, color = SlateNavy)
                        Text("Auto-grouped by Mobile Number", style = MaterialTheme.typography.labelMedium, color = InfoBlue)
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SearchBarField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search name or mobile number..."
                )
            }
            item {
                TabRow(selectedTabIndex = selectedTab, containerColor = CardWhite) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Customers (${customers.size})") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Suppliers (${suppliers.size})") })
                }
            }

            if (selectedTab == 0) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !onlyWithUdhar, onClick = { onlyWithUdhar = false }, label = { Text("All") })
                        FilterChip(selected = onlyWithUdhar, onClick = { onlyWithUdhar = true }, label = { Text("With Udhar") })
                    }
                }
                if (customers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.PeopleOutline,
                            title = "No Customers Yet",
                            subtitle = "Customers are added automatically whenever you complete a sale."
                        )
                    }
                } else {
                    items(customers, key = { it.phoneKey }) { cust ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedCustomer = cust },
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
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(cust.name, style = MaterialTheme.typography.titleSmall, color = SlateNavy, fontWeight = FontWeight.Bold)
                                    Text(cust.phone.ifBlank { "No Mobile Number" }, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                    Text("${cust.totalDeals} deals • ${cust.totalUnits} pcs • ${FormatUtils.formatPkr(cust.totalSpend)}", style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
                                    if (cust.totalUdhar > 0L) {
                                        StatusPillBadge("Udhar: ${FormatUtils.formatPkr(cust.totalUdhar)}", CrimsonContainer, OnCrimsonContainer)
                                    }
                                }
                                Row {
                                    IconButton(onClick = { FormatUtils.launchCall(context, cust.phone) }) {
                                        Icon(Icons.Default.Call, contentDescription = "Call customer", tint = EmeraldPrimary)
                                    }
                                    IconButton(onClick = { FormatUtils.launchWhatsApp(context, cust.phone) }) {
                                        Icon(Icons.Default.Chat, contentDescription = "WhatsApp customer", tint = EasypaisaGreen)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (suppliers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Storefront,
                            title = "No Suppliers Yet",
                            subtitle = "Suppliers and used-phone sellers are grouped automatically from Purchases."
                        )
                    }
                } else {
                    items(suppliers, key = { it.phoneKey }) { sup ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedSupplier = sup },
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
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(sup.name, style = MaterialTheme.typography.titleSmall, color = SlateNavy, fontWeight = FontWeight.Bold)
                                    Text(sup.phone.ifBlank { "No Mobile Number" }, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                    Text("${sup.totalDeals} bills • ${sup.totalUnits} pcs • ${FormatUtils.formatPkr(sup.totalPurchased)}", style = MaterialTheme.typography.labelMedium, color = EmeraldPrimary)
                                }
                                Row {
                                    IconButton(onClick = { FormatUtils.launchCall(context, sup.phone) }) {
                                        Icon(Icons.Default.Call, contentDescription = "Call supplier", tint = EmeraldPrimary)
                                    }
                                    IconButton(onClick = { FormatUtils.launchWhatsApp(context, sup.phone) }) {
                                        Icon(Icons.Default.Chat, contentDescription = "WhatsApp supplier", tint = EasypaisaGreen)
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
