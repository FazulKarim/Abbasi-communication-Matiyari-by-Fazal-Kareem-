package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class UndoAction(
    val label: String,
    val execute: suspend () -> Result<Unit>
)

data class AppToastEvent(
    val message: String,
    val isError: Boolean = false,
    val undoAction: UndoAction? = null
)

data class PartySuggestion(
    val name: String,
    val phone: String,
    val cnic: String = "",
    val address: String = ""
)

data class ShopSnapshot(
    val profile: ShopProfile = ShopProfile(),
    val phones: List<PhoneUnit> = emptyList(),
    val purchases: List<PurchaseInvoice> = emptyList(),
    val sales: List<SaleInvoice> = emptyList(),
    val payments: List<UdharPayment> = emptyList()
)

class ShopViewModel(
    private val repository: ShopRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _privacyMode = MutableStateFlow(false)
    val privacyMode: StateFlow<Boolean> = _privacyMode.asStateFlow()

    private val _pinUnlocked = MutableStateFlow(false)
    val pinUnlocked: StateFlow<Boolean> = _pinUnlocked.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _toastEvents = MutableSharedFlow<AppToastEvent>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<AppToastEvent> = _toastEvents.asSharedFlow()

    val shopState: StateFlow<UiState<ShopSnapshot>> = combine(
        repository.observeShopProfile(currentUserId),
        repository.observePhones(currentUserId),
        repository.observePurchases(currentUserId),
        repository.observeSales(currentUserId),
        repository.observePayments(currentUserId)
    ) { profile, phones, purchases, sales, payments ->
        ShopSnapshot(
            profile = profile,
            phones = phones.sortedByDescending { it.purchaseDateMillis },
            purchases = purchases.sortedByDescending { it.purchaseDateMillis },
            sales = sales.sortedByDescending { it.saleDateMillis },
            payments = payments.sortedByDescending { it.paymentDateMillis }
        )
    }
        .map<ShopSnapshot, UiState<ShopSnapshot>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing shop data", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync shop records"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private fun currentSnapshot(): ShopSnapshot =
        (shopState.value as? UiState.Success)?.data ?: ShopSnapshot()

    fun togglePrivacyMode() {
        _privacyMode.value = !_privacyMode.value
    }

    fun unlockPin() {
        _pinUnlocked.value = true
    }

    fun emitToast(message: String, isError: Boolean = false, undoAction: UndoAction? = null) {
        _toastEvents.tryEmit(AppToastEvent(message, isError, undoAction))
    }

    // --- DERIVED METRICS & AUTO-GROUPED VIEWS ---

    fun computeDashboardMetrics(snapshot: ShopSnapshot): DashboardMetrics {
        val inStock = snapshot.phones.filter { it.status == PhoneStatus.IN_STOCK.value }
        val activeSales = snapshot.sales.filter { it.status == RecordStatus.ACTIVE.value }
        val activePayments = snapshot.payments.filter { it.status == RecordStatus.ACTIVE.value }

        val todaySales = activeSales.filter { FormatUtils.isToday(it.saleDateMillis) }
        val todayPayments = activePayments.filter { FormatUtils.isToday(it.paymentDateMillis) }

        val cashTotal = todaySales.sumOf { it.cashPaid } + todayPayments.sumOf { it.cashAmount }
        val jazzTotal = todaySales.sumOf { it.jazzCashPaid } + todayPayments.sumOf { it.jazzCashAmount }
        val easyTotal = todaySales.sumOf { it.easypaisaPaid } + todayPayments.sumOf { it.easypaisaAmount }
        val bankTotal = todaySales.sumOf { it.bankTransferPaid } + todayPayments.sumOf { it.bankTransferAmount }

        val udharSales = activeSales.filter { it.remainingUdhar > 0L }

        return DashboardMetrics(
            inStockTotal = inStock.size,
            inStockNew = inStock.count { it.category == PhoneCategory.NEW.value },
            inStockUsed = inStock.count { it.category == PhoneCategory.USED.value },
            totalStockInvestment = inStock.sumOf { it.purchasePrice },
            todaySalesTotal = todaySales.sumOf { it.netTotal },
            todayNetProfit = todaySales.sumOf { it.netProfit },
            todaySalesCount = todaySales.size,
            cashCollected = cashTotal,
            jazzCashCollected = jazzTotal,
            easypaisaCollected = easyTotal,
            bankTransferCollected = bankTotal,
            totalPendingUdhar = udharSales.sumOf { it.remainingUdhar },
            pendingUdharCount = udharSales.size
        )
    }

    fun computeModelSummary(phones: List<PhoneUnit>): List<CompanyStockGroup> {
        return phones
            .groupBy { FormatUtils.normalizeKey(it.brand).ifBlank { "other" } }
            .map { (brandKey, brandPhones) ->
                val displayBrand = brandPhones.firstOrNull()?.brand?.ifBlank { "Other" } ?: "Other"
                val modelGroups = brandPhones
                    .groupBy { p ->
                        val mKey = FormatUtils.normalizeKey(p.model)
                        val rKey = FormatUtils.normalizeKey(p.ram)
                        val sKey = FormatUtils.normalizeKey(p.rom)
                        "$mKey|$rKey|$sKey"
                    }
                    .map { (mKey, groupPhones) ->
                        val sample = groupPhones.first()
                        val spec = listOf(sample.model, sample.ramRomLabel)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                        val colorCounts = groupPhones
                            .groupingBy { FormatUtils.normalizeSpec(it.color).ifBlank { "Unspecified" } }
                            .eachCount()
                        ModelStockGroup(
                            normalizedKey = mKey,
                            displayModelSpec = spec,
                            phones = groupPhones.sortedByDescending { it.purchaseDateMillis },
                            colorCounts = colorCounts,
                            totalInvestment = groupPhones.sumOf { it.purchasePrice }
                        )
                    }
                    .sortedByDescending { it.phones.size }
                CompanyStockGroup(
                    normalizedBrand = brandKey,
                    displayBrand = displayBrand,
                    totalUnits = brandPhones.size,
                    totalInvestment = brandPhones.sumOf { it.purchasePrice },
                    modelGroups = modelGroups
                )
            }
            .sortedByDescending { it.totalUnits }
    }

    fun computeCustomers(snapshot: ShopSnapshot): List<CustomerSummary> {
        val activeSales = snapshot.sales.filter { it.status == RecordStatus.ACTIVE.value }
        val activePayments = snapshot.payments.filter { it.status == RecordStatus.ACTIVE.value }

        val groupedSales = activeSales.groupBy { sale ->
            val phoneKey = FormatUtils.normalizePhoneKey(sale.customerPhone)
            if (phoneKey.isNotBlank()) "ph_$phoneKey"
            else "nm_${FormatUtils.normalizeKey(sale.customerName).ifBlank { "walkin" }}"
        }

        return groupedSales.map { (key, salesList) ->
            val latest = salesList.maxByOrNull { it.saleDateMillis } ?: salesList.first()
            val phoneKey = FormatUtils.normalizePhoneKey(latest.customerPhone)
            val relatedSaleIds = salesList.map { it.id }.toSet()
            val custPayments = activePayments.filter { pay ->
                pay.saleId in relatedSaleIds ||
                    (phoneKey.isNotBlank() && FormatUtils.normalizePhoneKey(pay.customerPhone) == phoneKey)
            }.sortedByDescending { it.paymentDateMillis }

            CustomerSummary(
                phoneKey = key,
                name = latest.customerName.ifBlank { "Walk-in Customer" },
                phone = latest.customerPhone,
                totalDeals = salesList.size,
                totalUnits = salesList.sumOf { it.phoneIds.size },
                totalSpend = salesList.sumOf { it.netTotal },
                totalUdhar = salesList.sumOf { it.remainingUdhar },
                sales = salesList.sortedByDescending { it.saleDateMillis },
                payments = custPayments
            )
        }.sortedWith(compareByDescending<CustomerSummary> { it.totalUdhar > 0L }.thenByDescending { it.totalSpend })
    }

    fun computeSuppliers(snapshot: ShopSnapshot): List<SupplierSummary> {
        val activePurchases = snapshot.purchases.filter { it.status == RecordStatus.ACTIVE.value }
        val grouped = activePurchases.groupBy { pur ->
            val phoneKey = FormatUtils.normalizePhoneKey(pur.partyPhone)
            if (phoneKey.isNotBlank()) "ph_$phoneKey"
            else "nm_${FormatUtils.normalizeKey(pur.partyName).ifBlank { "supplier" }}"
        }

        return grouped.map { (key, list) ->
            val latest = list.maxByOrNull { it.purchaseDateMillis } ?: list.first()
            SupplierSummary(
                phoneKey = key,
                name = latest.partyName.ifBlank { "Supplier" },
                phone = latest.partyPhone,
                totalDeals = list.size,
                totalUnits = list.sumOf { it.totalQuantity.toInt() },
                totalPurchased = list.sumOf { it.grandTotal },
                purchases = list.sortedByDescending { it.purchaseDateMillis }
            )
        }.sortedByDescending { it.totalPurchased }
    }

    fun computeRecycleBin(snapshot: ShopSnapshot): List<RecycleBinEntry> {
        val list = mutableListOf<RecycleBinEntry>()
        snapshot.phones.filter { it.status == PhoneStatus.DELETED.value }.forEach { p ->
            list.add(
                RecycleBinEntry(
                    id = p.id,
                    type = RecycleItemType.PHONE,
                    title = "${p.displayTitle} ${p.ramRomLabel}".trim(),
                    subtitle = "IMEI: ${p.imei1.ifBlank { "N/A" }} • ${FormatUtils.formatPkr(p.purchasePrice)}",
                    deletedAtMillis = p.deletedAtMillis,
                    daysRemaining = FormatUtils.daysRemainingInRecycleBin(p.deletedAtMillis)
                )
            )
        }
        snapshot.purchases.filter { it.status == RecordStatus.DELETED.value }.forEach { pur ->
            list.add(
                RecycleBinEntry(
                    id = pur.id,
                    type = RecycleItemType.PURCHASE,
                    title = "${pur.invoiceNo} • ${pur.partyName}",
                    subtitle = "${pur.totalQuantity} unit(s) • ${FormatUtils.formatPkr(pur.grandTotal)}",
                    deletedAtMillis = pur.deletedAtMillis,
                    daysRemaining = FormatUtils.daysRemainingInRecycleBin(pur.deletedAtMillis)
                )
            )
        }
        snapshot.sales.filter { it.status == RecordStatus.DELETED.value }.forEach { s ->
            list.add(
                RecycleBinEntry(
                    id = s.id,
                    type = RecycleItemType.SALE,
                    title = "${s.invoiceNo} • ${s.customerName.ifBlank { "Walk-in" }}",
                    subtitle = "${s.phoneIds.size} unit(s) • ${FormatUtils.formatPkr(s.netTotal)}",
                    deletedAtMillis = s.deletedAtMillis,
                    daysRemaining = FormatUtils.daysRemainingInRecycleBin(s.deletedAtMillis)
                )
            )
        }
        snapshot.payments.filter { it.status == RecordStatus.DELETED.value }.forEach { pay ->
            list.add(
                RecycleBinEntry(
                    id = pay.id,
                    type = RecycleItemType.PAYMENT,
                    title = "${pay.receiptNo} • ${pay.customerName}",
                    subtitle = "For ${pay.saleInvoiceNo} • ${FormatUtils.formatPkr(pay.totalAmount)}",
                    deletedAtMillis = pay.deletedAtMillis,
                    daysRemaining = FormatUtils.daysRemainingInRecycleBin(pay.deletedAtMillis)
                )
            )
        }
        return list.sortedByDescending { it.deletedAtMillis }
    }

    // --- AUTO-SUGGEST & REPEAT AUTO-FILL ---

    fun getBrandSuggestions(snapshot: ShopSnapshot): List<String> {
        val defaults = listOf("Samsung", "Apple", "Infinix", "Tecno", "Vivo", "Oppo", "Xiaomi", "Redmi", "Realme", "OnePlus", "Google", "Itel", "Nokia")
        val past = snapshot.phones.map { FormatUtils.normalizeSpec(it.brand) }.filter { it.isNotBlank() }
        return (past + defaults).distinctBy { it.lowercase() }
    }

    fun getModelSuggestions(snapshot: ShopSnapshot, brandFilter: String): List<String> {
        val normBrand = FormatUtils.normalizeKey(brandFilter)
        return snapshot.phones
            .filter { normBrand.isBlank() || FormatUtils.normalizeKey(it.brand) == normBrand }
            .map { FormatUtils.normalizeSpec(it.model) }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    fun findSupplierByPhone(snapshot: ShopSnapshot, phoneInput: String): PartySuggestion? {
        val key = FormatUtils.normalizePhoneKey(phoneInput)
        if (key.length < 7) return null
        val match = snapshot.purchases.firstOrNull { FormatUtils.normalizePhoneKey(it.partyPhone) == key }
            ?: return null
        return PartySuggestion(
            name = match.partyName,
            phone = match.partyPhone,
            cnic = match.sellerCnic,
            address = match.sellerAddress
        )
    }

    fun findCustomerByPhone(snapshot: ShopSnapshot, phoneInput: String): PartySuggestion? {
        val key = FormatUtils.normalizePhoneKey(phoneInput)
        if (key.length < 7) return null
        val saleMatch = snapshot.sales.firstOrNull { FormatUtils.normalizePhoneKey(it.customerPhone) == key }
        if (saleMatch != null) {
            return PartySuggestion(name = saleMatch.customerName, phone = saleMatch.customerPhone)
        }
        val purMatch = snapshot.purchases.firstOrNull { FormatUtils.normalizePhoneKey(it.partyPhone) == key }
        if (purMatch != null) {
            return PartySuggestion(name = purMatch.partyName, phone = purMatch.partyPhone)
        }
        return null
    }

    fun getSupplierNameSuggestions(snapshot: ShopSnapshot): List<PartySuggestion> {
        return snapshot.purchases
            .filter { it.partyName.isNotBlank() }
            .distinctBy { "${FormatUtils.normalizeKey(it.partyName)}|${FormatUtils.normalizePhoneKey(it.partyPhone)}" }
            .map { PartySuggestion(it.partyName, it.partyPhone, it.sellerCnic, it.sellerAddress) }
    }

    fun getCustomerNameSuggestions(snapshot: ShopSnapshot): List<PartySuggestion> {
        return snapshot.sales
            .filter { it.customerName.isNotBlank() }
            .distinctBy { "${FormatUtils.normalizeKey(it.customerName)}|${FormatUtils.normalizePhoneKey(it.customerPhone)}" }
            .map { PartySuggestion(it.customerName, it.customerPhone) }
    }

    // --- STATUS-BASED IMEI VALIDATION ---

    fun validateImei(
        snapshot: ShopSnapshot,
        imei: String,
        currentBatchImeis: Set<String> = emptySet(),
        excludePhoneId: String? = null
    ): ImeiCheckResult {
        val clean = imei.trim()
        if (clean.isBlank()) return ImeiCheckResult.Available
        if (currentBatchImeis.any { it.equals(clean, ignoreCase = true) }) {
            return ImeiCheckResult.BlockedInCurrentBatch
        }
        val inStockMatch = snapshot.phones.firstOrNull { p ->
            p.id != excludePhoneId &&
                p.status == PhoneStatus.IN_STOCK.value &&
                (p.imei1.equals(clean, ignoreCase = true) || p.imei2.equals(clean, ignoreCase = true))
        }
        if (inStockMatch != null) {
            return ImeiCheckResult.BlockedInStock(inStockMatch)
        }
        val previouslySold = snapshot.phones.firstOrNull { p ->
            p.id != excludePhoneId &&
                p.status == PhoneStatus.SOLD.value &&
                (p.imei1.equals(clean, ignoreCase = true) || p.imei2.equals(clean, ignoreCase = true))
        }
        if (previouslySold != null) {
            return ImeiCheckResult.PreviouslySoldInfo(previouslySold)
        }
        return ImeiCheckResult.Available
    }

    // --- SEQUENTIAL INVOICE GENERATORS (max + 1 across active + recycle bin) ---

    fun nextPurchaseInvoiceNo(snapshot: ShopSnapshot = currentSnapshot()): String =
        FormatUtils.nextSequentialNumber("PUR", snapshot.purchases.map { it.invoiceNo })

    fun nextSaleInvoiceNo(snapshot: ShopSnapshot = currentSnapshot()): String =
        FormatUtils.nextSequentialNumber("SAL", snapshot.sales.map { it.invoiceNo })

    fun nextPaymentReceiptNo(snapshot: ShopSnapshot = currentSnapshot()): String =
        FormatUtils.nextSequentialNumber("PAY", snapshot.payments.map { it.receiptNo })

    // --- DOUBLE-TAP LOCKED MUTATIONS ---

    private fun runLockedAction(block: suspend () -> Unit) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                block()
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun saveShopProfile(profile: ShopProfile, onSuccess: () -> Unit = {}) {
        runLockedAction {
            repository.saveShopProfile(profile)
                .onSuccess {
                    emitToast("Shop settings saved")
                    onSuccess()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to save settings", isError = true) }
        }
    }

    fun submitPurchaseBatch(
        category: PhoneCategory,
        partyName: String,
        partyPhone: String,
        dealerBillNo: String = "",
        sellerCnic: String = "",
        sellerAddress: String = "",
        cnicFrontFile: String = "",
        cnicBackFile: String = "",
        sellerPhotoFile: String = "",
        units: List<PhoneUnit>,
        onInvoiceCreated: (String) -> Unit
    ) {
        runLockedAction {
            val snap = currentSnapshot()
            val invoiceNo = nextPurchaseInvoiceNo(snap)
            val now = System.currentTimeMillis()
            val invoice = PurchaseInvoice(
                invoiceNo = invoiceNo,
                category = category.value,
                partyName = partyName.trim(),
                partyPhone = partyPhone.trim(),
                dealerBillNo = dealerBillNo.trim(),
                sellerCnic = sellerCnic.trim(),
                sellerAddress = sellerAddress.trim(),
                cnicFrontFile = cnicFrontFile,
                cnicBackFile = cnicBackFile,
                sellerPhotoFile = sellerPhotoFile,
                purchaseDateMillis = now
            )
            repository.createPurchaseBatch(invoice, units)
                .onSuccess { purId ->
                    emitToast("Purchase $invoiceNo saved (${units.size} unit${if (units.size == 1) "" else "s"})")
                    onInvoiceCreated(purId)
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to save purchase", isError = true) }
        }
    }

    fun updatePhone(phone: PhoneUnit, onSuccess: () -> Unit = {}) {
        runLockedAction {
            val snap = currentSnapshot()
            val parent = snap.purchases.firstOrNull { it.id == phone.purchaseId }
            val siblings = snap.phones.filter { it.purchaseId == phone.purchaseId }
            repository.updatePhone(phone, parent, siblings)
                .onSuccess {
                    emitToast("Phone updated")
                    onSuccess()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Update failed", isError = true) }
        }
    }

    fun updatePurchase(
        purchase: PurchaseInvoice,
        remainingPhones: List<PhoneUnit>,
        removedUnsoldPhoneIds: List<String>,
        onSuccess: () -> Unit = {}
    ) {
        runLockedAction {
            repository.updatePurchase(purchase, remainingPhones, removedUnsoldPhoneIds)
                .onSuccess {
                    emitToast("Purchase ${purchase.invoiceNo} updated")
                    onSuccess()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to update purchase", isError = true) }
        }
    }

    fun submitSaleBatch(
        customerName: String,
        customerPhone: String,
        promiseDate: String,
        handoverPhotoFile: String,
        lineItems: List<SoldLineItem>,
        discount: Long,
        cashPaid: Long,
        jazzCashPaid: Long,
        easypaisaPaid: Long,
        bankTransferPaid: Long,
        onInvoiceCreated: (String) -> Unit
    ) {
        runLockedAction {
            val snap = currentSnapshot()
            val invoiceNo = nextSaleInvoiceNo(snap)
            val subtotal = lineItems.sumOf { it.salePrice.coerceAtLeast(0L) }
            val safeDiscount = discount.coerceIn(0L, subtotal)
            val netTotal = (subtotal - safeDiscount).coerceAtLeast(0L)
            val totalCost = lineItems.sumOf { it.purchasePrice.coerceAtLeast(0L) }
            val initialReceived = (cashPaid + jazzCashPaid + easypaisaPaid + bankTransferPaid).coerceAtLeast(0L)
            val remainingUdhar = (netTotal - initialReceived).coerceAtLeast(0L)
            val paymentStatus = if (remainingUdhar > 0L) PaymentStatus.UDHAR.value else PaymentStatus.PAID.value

            val sale = SaleInvoice(
                invoiceNo = invoiceNo,
                customerName = customerName.trim(),
                customerPhone = customerPhone.trim(),
                promiseDate = promiseDate.trim(),
                handoverPhotoFile = handoverPhotoFile,
                subtotal = subtotal,
                discount = safeDiscount,
                netTotal = netTotal,
                totalPurchaseCost = totalCost,
                netProfit = netTotal - totalCost,
                cashPaid = cashPaid,
                jazzCashPaid = jazzCashPaid,
                easypaisaPaid = easypaisaPaid,
                bankTransferPaid = bankTransferPaid,
                initialReceived = initialReceived,
                totalReceived = initialReceived,
                remainingUdhar = remainingUdhar,
                paymentStatus = paymentStatus,
                saleDateMillis = System.currentTimeMillis()
            )
            repository.createSaleBatch(sale, lineItems)
                .onSuccess { saleId ->
                    emitToast("Sale $invoiceNo completed")
                    onInvoiceCreated(saleId)
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to complete sale", isError = true) }
        }
    }

    fun updateSale(
        sale: SaleInvoice,
        updatedItems: List<SoldLineItem>,
        returnedPhoneIds: List<String>,
        onSuccess: () -> Unit = {}
    ) {
        runLockedAction {
            val snap = currentSnapshot()
            val activePayments = snap.payments.filter { it.saleId == sale.id && it.status == RecordStatus.ACTIVE.value }
            repository.updateSale(sale, updatedItems, returnedPhoneIds, activePayments)
                .onSuccess {
                    emitToast("Sale ${sale.invoiceNo} updated")
                    onSuccess()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to update sale", isError = true) }
        }
    }

    fun softDeletePhone(phone: PhoneUnit, onSuccess: () -> Unit = {}) {
        runLockedAction {
            val snap = currentSnapshot()
            val parent = snap.purchases.firstOrNull { it.id == phone.purchaseId }
            val siblings = snap.phones.filter { it.purchaseId == phone.purchaseId }
            repository.softDeletePhone(phone, parent, siblings)
                .onSuccess {
                    emitToast(
                        message = "${phone.displayTitle} moved to Recycle Bin",
                        undoAction = UndoAction("UNDO") {
                            val latestSnap = currentSnapshot()
                            repository.restorePhone(
                                phone = phone,
                                allPhones = latestSnap.phones,
                                parentPurchase = latestSnap.purchases.firstOrNull { it.id == phone.purchaseId }
                            )
                        }
                    )
                    onSuccess()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Delete blocked", isError = true) }
        }
    }

    fun softDeletePurchase(purchase: PurchaseInvoice, onSuccess: () -> Unit = {}) {
        runLockedAction {
            val snap = currentSnapshot()
            val phonesInBill = snap.phones.filter { it.purchaseId == purchase.id && it.status != PhoneStatus.DELETED.value }
            repository.softDeletePurchase(purchase, phonesInBill)
                .onSuccess {
                    emitToast(
                        message = "Purchase ${purchase.invoiceNo} moved to Recycle Bin",
                        undoAction = UndoAction("UNDO") {
                            val latestSnap = currentSnapshot()
                            val deletedInBill = latestSnap.phones.filter {
                                it.purchaseId == purchase.id && it.status == PhoneStatus.DELETED.value
                            }
                            repository.restorePurchase(purchase, deletedInBill, latestSnap.phones)
                        }
                    )
                    onSuccess()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Delete blocked", isError = true) }
        }
    }

    fun softDeleteSale(sale: SaleInvoice, returnPhonesToStock: Boolean, onSuccess: () -> Unit = {}) {
        runLockedAction {
            val snap = currentSnapshot()
            val linkedPayments = snap.payments.filter { it.saleId == sale.id && it.status == RecordStatus.ACTIVE.value }
            repository.softDeleteSale(sale, returnPhonesToStock, linkedPayments)
                .onSuccess {
                    val msg = if (returnPhonesToStock) {
                        "Sale ${sale.invoiceNo} deleted & phones returned to stock"
                    } else {
                        "Sale ${sale.invoiceNo} moved to Recycle Bin"
                    }
                    emitToast(
                        message = msg,
                        undoAction = UndoAction("UNDO") {
                            repository.restoreSale(sale)
                        }
                    )
                    onSuccess()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Delete failed", isError = true) }
        }
    }

    fun receiveUdharPayment(
        targetSale: SaleInvoice,
        cash: Long,
        jazzCash: Long,
        easypaisa: Long,
        bankTransfer: Long,
        note: String,
        onReceiptCreated: (String) -> Unit
    ) {
        runLockedAction {
            val snap = currentSnapshot()
            val total = (cash + jazzCash + easypaisa + bankTransfer).coerceAtLeast(0L)
            if (total <= 0L) {
                emitToast("Enter a payment amount greater than Rs. 0", isError = true)
                return@runLockedAction
            }
            val receiptNo = nextPaymentReceiptNo(snap)
            val payment = UdharPayment(
                receiptNo = receiptNo,
                saleId = targetSale.id,
                saleInvoiceNo = targetSale.invoiceNo,
                customerName = targetSale.customerName,
                customerPhone = targetSale.customerPhone,
                cashAmount = cash,
                jazzCashAmount = jazzCash,
                easypaisaAmount = easypaisa,
                bankTransferAmount = bankTransfer,
                totalAmount = total,
                note = note.trim(),
                paymentDateMillis = System.currentTimeMillis()
            )
            val existingForSale = snap.payments.filter { it.saleId == targetSale.id && it.status == RecordStatus.ACTIVE.value }
            repository.recordUdharPayment(payment, targetSale, existingForSale)
                .onSuccess { payId ->
                    emitToast("Payment $receiptNo recorded")
                    onReceiptCreated(payId)
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to record payment", isError = true) }
        }
    }

    fun updateUdharPayment(updatedPayment: UdharPayment, onSuccess: () -> Unit = {}) {
        runLockedAction {
            val snap = currentSnapshot()
            val targetSale = snap.sales.firstOrNull { it.id == updatedPayment.saleId }
            val allForSale = snap.payments.filter { it.saleId == updatedPayment.saleId }
            repository.updateUdharPayment(updatedPayment, targetSale, allForSale)
                .onSuccess {
                    emitToast("Payment ${updatedPayment.receiptNo} updated")
                    onSuccess()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to update payment", isError = true) }
        }
    }

    fun softDeleteUdharPayment(payment: UdharPayment, onSuccess: () -> Unit = {}) {
        runLockedAction {
            val snap = currentSnapshot()
            val targetSale = snap.sales.firstOrNull { it.id == payment.saleId }
            val allForSale = snap.payments.filter { it.saleId == payment.saleId }
            repository.softDeleteUdharPayment(payment, targetSale, allForSale)
                .onSuccess {
                    emitToast(
                        message = "Payment ${payment.receiptNo} deleted; sale Udhar recalculated",
                        undoAction = UndoAction("UNDO") {
                            val latestSnap = currentSnapshot()
                            repository.restorePayment(
                                payment = payment,
                                targetSale = latestSnap.sales.firstOrNull { it.id == payment.saleId },
                                allPaymentsForSale = latestSnap.payments.filter { it.saleId == payment.saleId }
                            )
                        }
                    )
                    onSuccess()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to delete payment", isError = true) }
        }
    }

    fun restoreRecycleEntry(entry: RecycleBinEntry) {
        runLockedAction {
            val snap = currentSnapshot()
            val result = when (entry.type) {
                RecycleItemType.PHONE -> {
                    val phone = snap.phones.firstOrNull { it.id == entry.id }
                    if (phone == null) Result.failure(IllegalStateException("Phone not found"))
                    else repository.restorePhone(phone, snap.phones, snap.purchases.firstOrNull { it.id == phone.purchaseId })
                }
                RecycleItemType.PURCHASE -> {
                    val pur = snap.purchases.firstOrNull { it.id == entry.id }
                    if (pur == null) Result.failure(IllegalStateException("Purchase not found"))
                    else {
                        val delPhones = snap.phones.filter { it.purchaseId == pur.id && it.status == PhoneStatus.DELETED.value }
                        repository.restorePurchase(pur, delPhones, snap.phones)
                    }
                }
                RecycleItemType.SALE -> {
                    val sale = snap.sales.firstOrNull { it.id == entry.id }
                    if (sale == null) Result.failure(IllegalStateException("Sale not found"))
                    else repository.restoreSale(sale)
                }
                RecycleItemType.PAYMENT -> {
                    val pay = snap.payments.firstOrNull { it.id == entry.id }
                    if (pay == null) Result.failure(IllegalStateException("Payment not found"))
                    else repository.restorePayment(
                        pay,
                        snap.sales.firstOrNull { it.id == pay.saleId },
                        snap.payments.filter { it.saleId == pay.saleId }
                    )
                }
            }
            result
                .onSuccess { emitToast("Restored ${entry.title}") }
                .onFailure { emitToast(it.localizedMessage ?: "Restore blocked", isError = true) }
        }
    }

    fun deleteForever(entry: RecycleBinEntry) {
        runLockedAction {
            repository.deleteForever(entry.type.collectionName, entry.id)
                .onSuccess { emitToast("Permanently deleted ${entry.title}") }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to delete", isError = true) }
        }
    }

    fun restoreFullBackup(backup: ParsedBackup, onDone: () -> Unit = {}) {
        runLockedAction {
            repository.restoreFromBackup(backup)
                .onSuccess { count ->
                    emitToast("Backup restored ($count records synced)")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Backup restore failed", isError = true) }
        }
    }

    private companion object {
        const val TAG = "ShopViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
