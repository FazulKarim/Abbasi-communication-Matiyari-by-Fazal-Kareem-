package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    // --- REALTIME OBSERVERS (First-party snapshots() + ServerTimestampBehavior.ESTIMATE) ---

    fun observeShopProfile(userId: String): Flow<ShopProfile> = flow {
        val path = "users/$userId/shop_profile/main"
        emitAll(
            userDoc(userId).collection("shop_profile").document("main")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(ShopProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: ShopProfile(userId = userId)
                    } else {
                        ShopProfile(userId = userId)
                    }
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observePhones(userId: String): Flow<List<PhoneUnit>> = flow {
        val path = "users/$userId/phones"
        emitAll(
            userDoc(userId).collection("phones")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PhoneUnit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observePurchases(userId: String): Flow<List<PurchaseInvoice>> = flow {
        val path = "users/$userId/purchases"
        emitAll(
            userDoc(userId).collection("purchases")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PurchaseInvoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeSales(userId: String): Flow<List<SaleInvoice>> = flow {
        val path = "users/$userId/sales"
        emitAll(
            userDoc(userId).collection("sales")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SaleInvoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observePayments(userId: String): Flow<List<UdharPayment>> = flow {
        val path = "users/$userId/payments"
        emitAll(
            userDoc(userId).collection("payments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UdharPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfSignedIn(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfSignedIn(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(firestoreError ?: error, operationType, path)
        }
    }

    // --- PAYLOAD BUILDERS (1:1 PARITY WITH firestore.rules, NO "id" KEY) ---

    private fun phoneCreateMap(uid: String, p: PhoneUnit): Map<String, Any> = mapOf(
        "userId" to uid,
        "purchaseId" to p.purchaseId.take(128),
        "purchaseInvoiceNo" to p.purchaseInvoiceNo.take(40),
        "saleId" to p.saleId.take(128),
        "saleInvoiceNo" to p.saleInvoiceNo.take(40),
        "category" to PhoneCategory.fromString(p.category).value,
        "status" to PhoneStatus.fromString(p.status).value,
        "brand" to FormatUtils.normalizeSpec(p.brand).ifBlank { "Unknown" }.take(80),
        "model" to FormatUtils.normalizeSpec(p.model).ifBlank { "Unknown" }.take(100),
        "ram" to FormatUtils.normalizeSpec(p.ram).take(30),
        "rom" to FormatUtils.normalizeSpec(p.rom).take(30),
        "color" to FormatUtils.normalizeSpec(p.color).take(50),
        "ptaStatus" to if (p.ptaStatus == "Non-PTA") "Non-PTA" else "PTA Approved",
        "warranty" to p.warranty.trim().take(120),
        "imei1" to p.imei1.trim().take(40),
        "imei2" to p.imei2.trim().take(40),
        "serialNumber" to p.serialNumber.trim().take(60),
        "conditionRating" to p.conditionRating.trim().take(30),
        "batteryHealth" to p.batteryHealth.trim().take(20),
        "hasBox" to p.hasBox,
        "tags" to p.tags.take(12),
        "photoFiles" to p.photoFiles.take(6),
        "purchasePrice" to p.purchasePrice.coerceAtLeast(0L),
        "expectedSalePrice" to p.expectedSalePrice.coerceAtLeast(0L),
        "soldPrice" to p.soldPrice.coerceAtLeast(0L),
        "supplierName" to p.supplierName.trim().take(120),
        "supplierPhone" to p.supplierPhone.trim().take(30),
        "purchaseDateMillis" to p.purchaseDateMillis.coerceAtLeast(0L),
        "deletedAtMillis" to p.deletedAtMillis.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun purchaseCreateMap(uid: String, pur: PurchaseInvoice): Map<String, Any> = mapOf(
        "userId" to uid,
        "invoiceNo" to pur.invoiceNo.ifBlank { "PUR-0001" }.take(40),
        "category" to PhoneCategory.fromString(pur.category).value,
        "partyName" to pur.partyName.trim().ifBlank { "Walk-in" }.take(120),
        "partyPhone" to pur.partyPhone.trim().take(30),
        "dealerBillNo" to pur.dealerBillNo.trim().take(60),
        "sellerCnic" to pur.sellerCnic.trim().take(30),
        "sellerAddress" to pur.sellerAddress.trim().take(250),
        "cnicFrontFile" to pur.cnicFrontFile.take(200),
        "cnicBackFile" to pur.cnicBackFile.take(200),
        "sellerPhotoFile" to pur.sellerPhotoFile.take(200),
        "phoneIds" to pur.phoneIds.take(100),
        "totalQuantity" to pur.totalQuantity.coerceAtLeast(0L),
        "grandTotal" to pur.grandTotal.coerceAtLeast(0L),
        "status" to RecordStatus.fromString(pur.status).value,
        "purchaseDateMillis" to pur.purchaseDateMillis.coerceAtLeast(0L),
        "deletedAtMillis" to pur.deletedAtMillis.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun saleCreateMap(uid: String, s: SaleInvoice): Map<String, Any> {
        val safeSubtotal = s.subtotal.coerceAtLeast(0L)
        val safeDiscount = s.discount.coerceIn(0L, safeSubtotal)
        val safeNetTotal = (safeSubtotal - safeDiscount).coerceAtLeast(0L)
        val safeTotalReceived = s.totalReceived.coerceAtLeast(0L)
        val safeRemaining = (safeNetTotal - safeTotalReceived).coerceAtLeast(0L)
        val payStatus = if (safeRemaining > 0L) PaymentStatus.UDHAR.value else PaymentStatus.PAID.value
        return mapOf(
            "userId" to uid,
            "invoiceNo" to s.invoiceNo.ifBlank { "SAL-0001" }.take(40),
            "customerName" to s.customerName.trim().take(120),
            "customerPhone" to s.customerPhone.trim().take(30),
            "promiseDate" to s.promiseDate.trim().take(40),
            "handoverPhotoFile" to s.handoverPhotoFile.take(200),
            "phoneIds" to s.phoneIds.take(100),
            "soldItems" to s.parsedSoldItems().take(100).map { it.toMap() },
            "subtotal" to safeSubtotal,
            "discount" to safeDiscount,
            "netTotal" to safeNetTotal,
            "totalPurchaseCost" to s.totalPurchaseCost.coerceAtLeast(0L),
            "netProfit" to (safeNetTotal - s.totalPurchaseCost.coerceAtLeast(0L)),
            "cashPaid" to s.cashPaid.coerceAtLeast(0L),
            "jazzCashPaid" to s.jazzCashPaid.coerceAtLeast(0L),
            "easypaisaPaid" to s.easypaisaPaid.coerceAtLeast(0L),
            "bankTransferPaid" to s.bankTransferPaid.coerceAtLeast(0L),
            "initialReceived" to s.initialReceived.coerceAtLeast(0L),
            "totalReceived" to safeTotalReceived,
            "remainingUdhar" to safeRemaining,
            "paymentStatus" to payStatus,
            "status" to RecordStatus.fromString(s.status).value,
            "saleDateMillis" to s.saleDateMillis.coerceAtLeast(0L),
            "deletedAtMillis" to s.deletedAtMillis.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun paymentCreateMap(uid: String, pay: UdharPayment): Map<String, Any> = mapOf(
        "userId" to uid,
        "receiptNo" to pay.receiptNo.ifBlank { "PAY-0001" }.take(40),
        "saleId" to pay.saleId.take(128),
        "saleInvoiceNo" to pay.saleInvoiceNo.ifBlank { "SAL-0001" }.take(40),
        "customerName" to pay.customerName.trim().take(120),
        "customerPhone" to pay.customerPhone.trim().take(30),
        "cashAmount" to pay.cashAmount.coerceAtLeast(0L),
        "jazzCashAmount" to pay.jazzCashAmount.coerceAtLeast(0L),
        "easypaisaAmount" to pay.easypaisaAmount.coerceAtLeast(0L),
        "bankTransferAmount" to pay.bankTransferAmount.coerceAtLeast(0L),
        "totalAmount" to pay.totalAmount.coerceAtLeast(0L),
        "note" to pay.note.trim().take(250),
        "status" to RecordStatus.fromString(pay.status).value,
        "paymentDateMillis" to pay.paymentDateMillis.coerceAtLeast(0L),
        "deletedAtMillis" to pay.deletedAtMillis.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    // --- MUTATIONS (ALL RETURN Result<T> AND LOG VIA handleFirestoreError) ---

    suspend fun saveShopProfile(profile: ShopProfile): Result<Unit> {
        var path = "users/unauthenticated/shop_profile/main"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("shop_profile").document("main")
            path = ref.path
            val snap = ref.get().await()
            val cleanShopName = profile.shopName.trim().ifBlank { ShopDefaults.SHOP_NAME }.take(120)
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "shopName" to cleanShopName,
                        "tagline" to profile.tagline.trim().take(120),
                        "address" to profile.address.trim().take(300),
                        "phone" to profile.phone.trim().take(30),
                        "logoFileName" to profile.logoFileName.take(200),
                        "pinCode" to profile.pinCode.take(10),
                        "pinEnabled" to profile.pinEnabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "shopName" to cleanShopName,
                        "tagline" to profile.tagline.trim().take(120),
                        "address" to profile.address.trim().take(300),
                        "phone" to profile.phone.trim().take(30),
                        "logoFileName" to profile.logoFileName.take(200),
                        "pinCode" to profile.pinCode.take(10),
                        "pinEnabled" to profile.pinEnabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createPurchaseBatch(
        invoice: PurchaseInvoice,
        units: List<PhoneUnit>
    ): Result<String> {
        var path = "users/unauthenticated/purchases"
        return try {
            val uid = requireUserId()
            require(units.isNotEmpty()) { "Add at least one phone to the purchase list." }
            val purchaseRef = userDoc(uid).collection("purchases").document()
            path = purchaseRef.path
            val phonesCol = userDoc(uid).collection("phones")

            val batch = db.batch()
            val createdPhoneIds = mutableListOf<String>()
            var totalCost = 0L

            units.take(100).forEach { unit ->
                val phoneRef = phonesCol.document()
                createdPhoneIds.add(phoneRef.id)
                totalCost += unit.purchasePrice.coerceAtLeast(0L)
                val readyPhone = unit.copy(
                    userId = uid,
                    purchaseId = purchaseRef.id,
                    purchaseInvoiceNo = invoice.invoiceNo,
                    status = PhoneStatus.IN_STOCK.value,
                    supplierName = invoice.partyName,
                    supplierPhone = invoice.partyPhone,
                    purchaseDateMillis = invoice.purchaseDateMillis,
                    deletedAtMillis = 0L
                )
                batch.set(phoneRef, phoneCreateMap(uid, readyPhone))
            }

            val readyInvoice = invoice.copy(
                userId = uid,
                phoneIds = createdPhoneIds,
                totalQuantity = createdPhoneIds.size.toLong(),
                grandTotal = totalCost,
                status = RecordStatus.ACTIVE.value,
                deletedAtMillis = 0L
            )
            batch.set(purchaseRef, purchaseCreateMap(uid, readyInvoice))
            batch.commit().await()
            Result.success(purchaseRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePhone(
        phone: PhoneUnit,
        parentPurchase: PurchaseInvoice?,
        siblingsInPurchase: List<PhoneUnit>
    ): Result<Unit> {
        var path = "users/unauthenticated/phones/${phone.id}"
        return try {
            val uid = requireUserId()
            require(phone.id.isNotBlank()) { "Phone ID is required" }
            val phoneRef = userDoc(uid).collection("phones").document(phone.id)
            path = phoneRef.path
            val batch = db.batch()
            batch.update(
                phoneRef,
                mapOf(
                    "brand" to FormatUtils.normalizeSpec(phone.brand).ifBlank { "Unknown" }.take(80),
                    "model" to FormatUtils.normalizeSpec(phone.model).ifBlank { "Unknown" }.take(100),
                    "ram" to FormatUtils.normalizeSpec(phone.ram).take(30),
                    "rom" to FormatUtils.normalizeSpec(phone.rom).take(30),
                    "color" to FormatUtils.normalizeSpec(phone.color).take(50),
                    "ptaStatus" to if (phone.ptaStatus == "Non-PTA") "Non-PTA" else "PTA Approved",
                    "warranty" to phone.warranty.trim().take(120),
                    "imei1" to phone.imei1.trim().take(40),
                    "imei2" to phone.imei2.trim().take(40),
                    "serialNumber" to phone.serialNumber.trim().take(60),
                    "conditionRating" to phone.conditionRating.trim().take(30),
                    "batteryHealth" to phone.batteryHealth.trim().take(20),
                    "hasBox" to phone.hasBox,
                    "tags" to phone.tags.take(12),
                    "photoFiles" to phone.photoFiles.take(6),
                    "purchasePrice" to phone.purchasePrice.coerceAtLeast(0L),
                    "expectedSalePrice" to phone.expectedSalePrice.coerceAtLeast(0L),
                    "supplierName" to phone.supplierName.trim().take(120),
                    "supplierPhone" to phone.supplierPhone.trim().take(30),
                    "purchaseDateMillis" to phone.purchaseDateMillis.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Recalculate parent purchase grand total automatically
            if (parentPurchase != null && parentPurchase.id.isNotBlank()) {
                val activePhones = siblingsInPurchase
                    .filter { it.status != PhoneStatus.DELETED.value }
                    .map { if (it.id == phone.id) phone else it }
                val newTotal = activePhones.sumOf { it.purchasePrice.coerceAtLeast(0L) }
                val purRef = userDoc(uid).collection("purchases").document(parentPurchase.id)
                batch.update(
                    purRef,
                    mapOf(
                        "grandTotal" to newTotal,
                        "totalQuantity" to activePhones.size.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePurchase(
        purchase: PurchaseInvoice,
        remainingPhones: List<PhoneUnit>,
        removedUnsoldPhoneIds: List<String>
    ): Result<Unit> {
        var path = "users/unauthenticated/purchases/${purchase.id}"
        return try {
            val uid = requireUserId()
            require(purchase.id.isNotBlank()) { "Purchase ID required" }
            val purRef = userDoc(uid).collection("purchases").document(purchase.id)
            path = purRef.path
            val phonesCol = userDoc(uid).collection("phones")
            val now = System.currentTimeMillis()
            val batch = db.batch()

            // Soft-delete any removed unsold IN_STOCK units into Recycle Bin
            removedUnsoldPhoneIds.forEach { pid ->
                batch.update(
                    phonesCol.document(pid),
                    mapOf(
                        "status" to PhoneStatus.DELETED.value,
                        "deletedAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Sync supplier name/phone/date onto remaining phones
            remainingPhones.forEach { p ->
                batch.update(
                    phonesCol.document(p.id),
                    mapOf(
                        "supplierName" to purchase.partyName.trim().take(120),
                        "supplierPhone" to purchase.partyPhone.trim().take(30),
                        "purchaseDateMillis" to purchase.purchaseDateMillis.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val newGrandTotal = remainingPhones.sumOf { it.purchasePrice.coerceAtLeast(0L) }
            batch.update(
                purRef,
                mapOf(
                    "partyName" to purchase.partyName.trim().ifBlank { "Walk-in" }.take(120),
                    "partyPhone" to purchase.partyPhone.trim().take(30),
                    "dealerBillNo" to purchase.dealerBillNo.trim().take(60),
                    "sellerCnic" to purchase.sellerCnic.trim().take(30),
                    "sellerAddress" to purchase.sellerAddress.trim().take(250),
                    "cnicFrontFile" to purchase.cnicFrontFile.take(200),
                    "cnicBackFile" to purchase.cnicBackFile.take(200),
                    "sellerPhotoFile" to purchase.sellerPhotoFile.take(200),
                    "phoneIds" to remainingPhones.map { it.id }.take(100),
                    "totalQuantity" to remainingPhones.size.toLong(),
                    "grandTotal" to newGrandTotal,
                    "purchaseDateMillis" to purchase.purchaseDateMillis.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createSaleBatch(
        sale: SaleInvoice,
        lineItems: List<SoldLineItem>
    ): Result<String> {
        var path = "users/unauthenticated/sales"
        return try {
            val uid = requireUserId()
            require(lineItems.isNotEmpty()) { "Select at least one phone to sell." }
            val saleRef = userDoc(uid).collection("sales").document()
            path = saleRef.path
            val phonesCol = userDoc(uid).collection("phones")
            val batch = db.batch()

            lineItems.take(100).forEach { item ->
                batch.update(
                    phonesCol.document(item.phoneId),
                    mapOf(
                        "status" to PhoneStatus.SOLD.value,
                        "saleId" to saleRef.id,
                        "saleInvoiceNo" to sale.invoiceNo,
                        "soldPrice" to item.salePrice.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val readySale = sale.copy(
                userId = uid,
                phoneIds = lineItems.map { it.phoneId },
                soldItems = lineItems.map { it.toMap() },
                status = RecordStatus.ACTIVE.value,
                deletedAtMillis = 0L
            )
            batch.set(saleRef, saleCreateMap(uid, readySale))
            batch.commit().await()
            Result.success(saleRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSale(
        sale: SaleInvoice,
        updatedItems: List<SoldLineItem>,
        returnedPhoneIds: List<String>,
        activePaymentsForSale: List<UdharPayment>
    ): Result<Unit> {
        var path = "users/unauthenticated/sales/${sale.id}"
        return try {
            val uid = requireUserId()
            require(sale.id.isNotBlank()) { "Sale ID required" }
            val saleRef = userDoc(uid).collection("sales").document(sale.id)
            path = saleRef.path
            val phonesCol = userDoc(uid).collection("phones")
            val batch = db.batch()

            // Return removed individual phones back to IN_STOCK
            returnedPhoneIds.forEach { pid ->
                batch.update(
                    phonesCol.document(pid),
                    mapOf(
                        "status" to PhoneStatus.IN_STOCK.value,
                        "saleId" to "",
                        "saleInvoiceNo" to "",
                        "soldPrice" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Update soldPrice on remaining sold phones
            updatedItems.forEach { item ->
                batch.update(
                    phonesCol.document(item.phoneId),
                    mapOf(
                        "status" to PhoneStatus.SOLD.value,
                        "saleId" to sale.id,
                        "saleInvoiceNo" to sale.invoiceNo,
                        "soldPrice" to item.salePrice.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val subtotal = updatedItems.sumOf { it.salePrice.coerceAtLeast(0L) }
            val discount = sale.discount.coerceIn(0L, subtotal)
            val netTotal = (subtotal - discount).coerceAtLeast(0L)
            val totalPurchaseCost = updatedItems.sumOf { it.purchasePrice.coerceAtLeast(0L) }
            val netProfit = netTotal - totalPurchaseCost
            val initialReceived = (sale.cashPaid + sale.jazzCashPaid + sale.easypaisaPaid + sale.bankTransferPaid)
                .coerceAtLeast(0L)
            val installmentsSum = activePaymentsForSale
                .filter { it.status == RecordStatus.ACTIVE.value }
                .sumOf { it.totalAmount.coerceAtLeast(0L) }
            val totalReceived = initialReceived + installmentsSum
            val remainingUdhar = (netTotal - totalReceived).coerceAtLeast(0L)
            val paymentStatus = if (remainingUdhar > 0L) PaymentStatus.UDHAR.value else PaymentStatus.PAID.value

            batch.update(
                saleRef,
                mapOf(
                    "customerName" to sale.customerName.trim().take(120),
                    "customerPhone" to sale.customerPhone.trim().take(30),
                    "promiseDate" to sale.promiseDate.trim().take(40),
                    "handoverPhotoFile" to sale.handoverPhotoFile.take(200),
                    "phoneIds" to updatedItems.map { it.phoneId }.take(100),
                    "soldItems" to updatedItems.take(100).map { it.toMap() },
                    "subtotal" to subtotal,
                    "discount" to discount,
                    "netTotal" to netTotal,
                    "totalPurchaseCost" to totalPurchaseCost,
                    "netProfit" to netProfit,
                    "cashPaid" to sale.cashPaid.coerceAtLeast(0L),
                    "jazzCashPaid" to sale.jazzCashPaid.coerceAtLeast(0L),
                    "easypaisaPaid" to sale.easypaisaPaid.coerceAtLeast(0L),
                    "bankTransferPaid" to sale.bankTransferPaid.coerceAtLeast(0L),
                    "initialReceived" to initialReceived,
                    "totalReceived" to totalReceived,
                    "remainingUdhar" to remainingUdhar,
                    "paymentStatus" to paymentStatus,
                    "saleDateMillis" to sale.saleDateMillis.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun softDeletePhone(
        phone: PhoneUnit,
        parentPurchase: PurchaseInvoice?,
        remainingSiblings: List<PhoneUnit>
    ): Result<Unit> {
        var path = "users/unauthenticated/phones/${phone.id}"
        return try {
            val uid = requireUserId()
            if (phone.status == PhoneStatus.SOLD.value) {
                return Result.failure(IllegalStateException("Cannot delete a SOLD phone. Delete or edit its Sale invoice first."))
            }
            val now = System.currentTimeMillis()
            val phoneRef = userDoc(uid).collection("phones").document(phone.id)
            path = phoneRef.path
            val batch = db.batch()
            batch.update(
                phoneRef,
                mapOf(
                    "status" to PhoneStatus.DELETED.value,
                    "deletedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (parentPurchase != null && parentPurchase.id.isNotBlank()) {
                val activeAfter = remainingSiblings.filter { it.id != phone.id && it.status != PhoneStatus.DELETED.value }
                batch.update(
                    userDoc(uid).collection("purchases").document(parentPurchase.id),
                    mapOf(
                        "phoneIds" to activeAfter.map { it.id }.take(100),
                        "totalQuantity" to activeAfter.size.toLong(),
                        "grandTotal" to activeAfter.sumOf { it.purchasePrice.coerceAtLeast(0L) },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun softDeletePurchase(
        purchase: PurchaseInvoice,
        phonesInPurchase: List<PhoneUnit>
    ): Result<Unit> {
        var path = "users/unauthenticated/purchases/${purchase.id}"
        return try {
            val uid = requireUserId()
            val hasSoldPhone = phonesInPurchase.any { it.status == PhoneStatus.SOLD.value }
            if (hasSoldPhone) {
                return Result.failure(
                    IllegalStateException("Cannot delete this purchase bill because one or more phones in it are SOLD. Use Edit to remove only unsold IN_STOCK phones.")
                )
            }
            val now = System.currentTimeMillis()
            val purRef = userDoc(uid).collection("purchases").document(purchase.id)
            path = purRef.path
            val phonesCol = userDoc(uid).collection("phones")
            val batch = db.batch()
            batch.update(
                purRef,
                mapOf(
                    "status" to RecordStatus.DELETED.value,
                    "deletedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            phonesInPurchase.filter { it.status == PhoneStatus.IN_STOCK.value }.forEach { p ->
                batch.update(
                    phonesCol.document(p.id),
                    mapOf(
                        "status" to PhoneStatus.DELETED.value,
                        "deletedAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteSale(
        sale: SaleInvoice,
        returnPhonesToStock: Boolean,
        linkedPayments: List<UdharPayment>
    ): Result<Unit> {
        var path = "users/unauthenticated/sales/${sale.id}"
        return try {
            val uid = requireUserId()
            val now = System.currentTimeMillis()
            val saleRef = userDoc(uid).collection("sales").document(sale.id)
            path = saleRef.path
            val phonesCol = userDoc(uid).collection("phones")
            val paymentsCol = userDoc(uid).collection("payments")
            val batch = db.batch()

            batch.update(
                saleRef,
                mapOf(
                    "status" to RecordStatus.DELETED.value,
                    "deletedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (returnPhonesToStock) {
                sale.phoneIds.forEach { pid ->
                    batch.update(
                        phonesCol.document(pid),
                        mapOf(
                            "status" to PhoneStatus.IN_STOCK.value,
                            "saleId" to "",
                            "saleInvoiceNo" to "",
                            "soldPrice" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            linkedPayments.filter { it.status == RecordStatus.ACTIVE.value }.forEach { pay ->
                batch.update(
                    paymentsCol.document(pay.id),
                    mapOf(
                        "status" to RecordStatus.DELETED.value,
                        "deletedAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordUdharPayment(
        payment: UdharPayment,
        targetSale: SaleInvoice,
        existingActivePayments: List<UdharPayment>
    ): Result<String> {
        var path = "users/unauthenticated/payments"
        return try {
            val uid = requireUserId()
            require(payment.totalAmount > 0L) { "Payment amount must be greater than Rs. 0" }
            val payRef = userDoc(uid).collection("payments").document()
            path = payRef.path
            val saleRef = userDoc(uid).collection("sales").document(targetSale.id)
            val batch = db.batch()

            batch.set(payRef, paymentCreateMap(uid, payment.copy(userId = uid)))

            val newInstallmentsSum = existingActivePayments
                .filter { it.status == RecordStatus.ACTIVE.value }
                .sumOf { it.totalAmount } + payment.totalAmount
            val newTotalReceived = targetSale.initialReceived + newInstallmentsSum
            val newRemaining = (targetSale.netTotal - newTotalReceived).coerceAtLeast(0L)
            val newPayStatus = if (newRemaining > 0L) PaymentStatus.UDHAR.value else PaymentStatus.PAID.value

            batch.update(
                saleRef,
                mapOf(
                    "totalReceived" to newTotalReceived,
                    "remainingUdhar" to newRemaining,
                    "paymentStatus" to newPayStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(payRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUdharPayment(
        updatedPayment: UdharPayment,
        targetSale: SaleInvoice?,
        allPaymentsForSale: List<UdharPayment>
    ): Result<Unit> {
        var path = "users/unauthenticated/payments/${updatedPayment.id}"
        return try {
            val uid = requireUserId()
            require(updatedPayment.id.isNotBlank()) { "Payment ID required" }
            val payRef = userDoc(uid).collection("payments").document(updatedPayment.id)
            path = payRef.path
            val batch = db.batch()

            batch.update(
                payRef,
                mapOf(
                    "customerName" to updatedPayment.customerName.trim().take(120),
                    "customerPhone" to updatedPayment.customerPhone.trim().take(30),
                    "cashAmount" to updatedPayment.cashAmount.coerceAtLeast(0L),
                    "jazzCashAmount" to updatedPayment.jazzCashAmount.coerceAtLeast(0L),
                    "easypaisaAmount" to updatedPayment.easypaisaAmount.coerceAtLeast(0L),
                    "bankTransferAmount" to updatedPayment.bankTransferAmount.coerceAtLeast(0L),
                    "totalAmount" to updatedPayment.totalAmount.coerceAtLeast(0L),
                    "note" to updatedPayment.note.trim().take(250),
                    "paymentDateMillis" to updatedPayment.paymentDateMillis.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (targetSale != null && targetSale.id.isNotBlank()) {
                val recalculatedInstallments = allPaymentsForSale
                    .filter { it.status == RecordStatus.ACTIVE.value }
                    .sumOf { if (it.id == updatedPayment.id) updatedPayment.totalAmount else it.totalAmount }
                val newTotalReceived = targetSale.initialReceived + recalculatedInstallments
                val newRemaining = (targetSale.netTotal - newTotalReceived).coerceAtLeast(0L)
                val newPayStatus = if (newRemaining > 0L) PaymentStatus.UDHAR.value else PaymentStatus.PAID.value
                batch.update(
                    userDoc(uid).collection("sales").document(targetSale.id),
                    mapOf(
                        "totalReceived" to newTotalReceived,
                        "remainingUdhar" to newRemaining,
                        "paymentStatus" to newPayStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteUdharPayment(
        payment: UdharPayment,
        targetSale: SaleInvoice?,
        allPaymentsForSale: List<UdharPayment>
    ): Result<Unit> {
        var path = "users/unauthenticated/payments/${payment.id}"
        return try {
            val uid = requireUserId()
            val now = System.currentTimeMillis()
            val payRef = userDoc(uid).collection("payments").document(payment.id)
            path = payRef.path
            val batch = db.batch()

            batch.update(
                payRef,
                mapOf(
                    "status" to RecordStatus.DELETED.value,
                    "deletedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Re-open sale back to UDHAR / BAQAYA automatically if remaining balance becomes > 0
            if (targetSale != null && targetSale.id.isNotBlank()) {
                val remainingInstallments = allPaymentsForSale
                    .filter { it.status == RecordStatus.ACTIVE.value && it.id != payment.id }
                    .sumOf { it.totalAmount }
                val newTotalReceived = targetSale.initialReceived + remainingInstallments
                val newRemaining = (targetSale.netTotal - newTotalReceived).coerceAtLeast(0L)
                val newPayStatus = if (newRemaining > 0L) PaymentStatus.UDHAR.value else PaymentStatus.PAID.value
                batch.update(
                    userDoc(uid).collection("sales").document(targetSale.id),
                    mapOf(
                        "totalReceived" to newTotalReceived,
                        "remainingUdhar" to newRemaining,
                        "paymentStatus" to newPayStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 30-DAY RECYCLE BIN RESTORE & DELETE FOREVER ---

    suspend fun restorePhone(
        phone: PhoneUnit,
        allPhones: List<PhoneUnit>,
        parentPurchase: PurchaseInvoice?
    ): Result<Unit> {
        var path = "users/unauthenticated/phones/${phone.id}"
        return try {
            val uid = requireUserId()
            // Block restore if the same IMEI is already IN_STOCK
            val imeisToCheck = listOf(phone.imei1, phone.imei2).map { it.trim() }.filter { it.isNotBlank() }
            val conflict = allPhones.firstOrNull { other ->
                other.id != phone.id &&
                    other.status == PhoneStatus.IN_STOCK.value &&
                    imeisToCheck.any { imei ->
                        other.imei1.equals(imei, ignoreCase = true) || other.imei2.equals(imei, ignoreCase = true)
                    }
            }
            if (conflict != null) {
                return Result.failure(
                    IllegalStateException("Cannot restore: IMEI is already IN STOCK (${conflict.displayTitle}).")
                )
            }
            val phoneRef = userDoc(uid).collection("phones").document(phone.id)
            path = phoneRef.path
            val batch = db.batch()
            batch.update(
                phoneRef,
                mapOf(
                    "status" to PhoneStatus.IN_STOCK.value,
                    "deletedAtMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (parentPurchase != null && parentPurchase.id.isNotBlank() && parentPurchase.status == RecordStatus.ACTIVE.value) {
                val restoredIds = (parentPurchase.phoneIds + phone.id).distinct()
                val restoredTotal = allPhones
                    .filter { it.id in restoredIds && (it.id == phone.id || it.status != PhoneStatus.DELETED.value) }
                    .sumOf { it.purchasePrice }
                batch.update(
                    userDoc(uid).collection("purchases").document(parentPurchase.id),
                    mapOf(
                        "phoneIds" to restoredIds.take(100),
                        "totalQuantity" to restoredIds.size.toLong(),
                        "grandTotal" to restoredTotal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun restorePurchase(
        purchase: PurchaseInvoice,
        deletedPhonesInPurchase: List<PhoneUnit>,
        allPhones: List<PhoneUnit>
    ): Result<Unit> {
        var path = "users/unauthenticated/purchases/${purchase.id}"
        return try {
            val uid = requireUserId()
            // Check IMEI conflicts against current IN_STOCK phones
            deletedPhonesInPurchase.forEach { p ->
                val imeis = listOf(p.imei1, p.imei2).map { it.trim() }.filter { it.isNotBlank() }
                val conflict = allPhones.firstOrNull { other ->
                    other.id != p.id && other.status == PhoneStatus.IN_STOCK.value &&
                        imeis.any { imei -> other.imei1.equals(imei, true) || other.imei2.equals(imei, true) }
                }
                if (conflict != null) {
                    return Result.failure(
                        IllegalStateException("Cannot restore bill: IMEI ${p.imei1} is already IN STOCK.")
                    )
                }
            }
            val purRef = userDoc(uid).collection("purchases").document(purchase.id)
            path = purRef.path
            val phonesCol = userDoc(uid).collection("phones")
            val batch = db.batch()
            batch.update(
                purRef,
                mapOf(
                    "status" to RecordStatus.ACTIVE.value,
                    "deletedAtMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            deletedPhonesInPurchase.forEach { p ->
                batch.update(
                    phonesCol.document(p.id),
                    mapOf(
                        "status" to PhoneStatus.IN_STOCK.value,
                        "deletedAtMillis" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun restoreSale(sale: SaleInvoice): Result<Unit> {
        var path = "users/unauthenticated/sales/${sale.id}"
        return try {
            val uid = requireUserId()
            val saleRef = userDoc(uid).collection("sales").document(sale.id)
            path = saleRef.path
            saleRef.update(
                mapOf(
                    "status" to RecordStatus.ACTIVE.value,
                    "deletedAtMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun restorePayment(
        payment: UdharPayment,
        targetSale: SaleInvoice?,
        allPaymentsForSale: List<UdharPayment>
    ): Result<Unit> {
        var path = "users/unauthenticated/payments/${payment.id}"
        return try {
            val uid = requireUserId()
            val payRef = userDoc(uid).collection("payments").document(payment.id)
            path = payRef.path
            val batch = db.batch()
            batch.update(
                payRef,
                mapOf(
                    "status" to RecordStatus.ACTIVE.value,
                    "deletedAtMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (targetSale != null && targetSale.id.isNotBlank()) {
                val activeSum = allPaymentsForSale
                    .filter { it.status == RecordStatus.ACTIVE.value || it.id == payment.id }
                    .sumOf { it.totalAmount }
                val newTotalReceived = targetSale.initialReceived + activeSum
                val newRemaining = (targetSale.netTotal - newTotalReceived).coerceAtLeast(0L)
                val newPayStatus = if (newRemaining > 0L) PaymentStatus.UDHAR.value else PaymentStatus.PAID.value
                batch.update(
                    userDoc(uid).collection("sales").document(targetSale.id),
                    mapOf(
                        "totalReceived" to newTotalReceived,
                        "remainingUdhar" to newRemaining,
                        "paymentStatus" to newPayStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteForever(collectionName: String, docId: String): Result<Unit> {
        var path = "users/unauthenticated/$collectionName/$docId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection(collectionName).document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun restoreFromBackup(backup: ParsedBackup): Result<Int> {
        var path = "users/unauthenticated/backup_restore"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            var count = 0
            backup.profile?.let { saveShopProfile(it) }

            suspend fun writeInChunks(ops: List<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>) {
                ops.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { (ref, map) -> batch.set(ref, map) }
                    batch.commit().await()
                }
            }

            val phonesOps = backup.phones.map { p ->
                val ref = if (p.id.isNotBlank() && p.id.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                    userDoc(uid).collection("phones").document(p.id)
                } else {
                    userDoc(uid).collection("phones").document()
                }
                ref to phoneCreateMap(uid, p)
            }
            writeInChunks(phonesOps)
            count += phonesOps.size

            val purOps = backup.purchases.map { pur ->
                val ref = if (pur.id.isNotBlank() && pur.id.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                    userDoc(uid).collection("purchases").document(pur.id)
                } else {
                    userDoc(uid).collection("purchases").document()
                }
                ref to purchaseCreateMap(uid, pur)
            }
            writeInChunks(purOps)
            count += purOps.size

            val salesOps = backup.sales.map { s ->
                val ref = if (s.id.isNotBlank() && s.id.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                    userDoc(uid).collection("sales").document(s.id)
                } else {
                    userDoc(uid).collection("sales").document()
                }
                ref to saleCreateMap(uid, s)
            }
            writeInChunks(salesOps)
            count += salesOps.size

            val payOps = backup.payments.map { pay ->
                val ref = if (pay.id.isNotBlank() && pay.id.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                    userDoc(uid).collection("payments").document(pay.id)
                } else {
                    userDoc(uid).collection("payments").document()
                }
                ref to paymentCreateMap(uid, pay)
            }
            writeInChunks(payOps)
            count += payOps.size

            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
