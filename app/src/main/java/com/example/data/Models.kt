package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

object ShopDefaults {
    const val SHOP_NAME = "ABBASI COMMUNICATION MATIYARI"
    const val TAGLINE = "By Fazal Kareem"
    const val ADDRESS = "Shop No. 5, Imam Bargah Street, Press Club, Main Bus Stop, Matiyari"
    const val CURRENCY = "Rs."
    const val RECYCLE_BIN_DAYS = 30L
}

enum class PhoneCategory(val value: String) {
    NEW("NEW"),
    USED("USED");

    companion object {
        fun fromString(raw: String?): PhoneCategory =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: NEW
    }
}

enum class PhoneStatus(val value: String) {
    IN_STOCK("IN_STOCK"),
    SOLD("SOLD"),
    DELETED("DELETED");

    companion object {
        fun fromString(raw: String?): PhoneStatus =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: IN_STOCK
    }
}

enum class RecordStatus(val value: String) {
    ACTIVE("ACTIVE"),
    DELETED("DELETED");

    companion object {
        fun fromString(raw: String?): RecordStatus =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

enum class PaymentStatus(val value: String) {
    PAID("PAID"),
    UDHAR("UDHAR");

    companion object {
        fun fromString(raw: String?): PaymentStatus =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: PAID
    }
}

@Keep
@IgnoreExtraProperties
data class ShopProfile(
    @DocumentId val id: String = "main",
    val userId: String = "",
    val shopName: String = ShopDefaults.SHOP_NAME,
    val tagline: String = ShopDefaults.TAGLINE,
    val address: String = ShopDefaults.ADDRESS,
    val phone: String = "",
    val logoFileName: String = "",
    val pinCode: String = "",
    val pinEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PhoneUnit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val purchaseId: String = "",
    val purchaseInvoiceNo: String = "",
    val saleId: String = "",
    val saleInvoiceNo: String = "",
    val category: String = PhoneCategory.NEW.value,
    val status: String = PhoneStatus.IN_STOCK.value,
    val brand: String = "",
    val model: String = "",
    val ram: String = "",
    val rom: String = "",
    val color: String = "",
    val ptaStatus: String = "PTA Approved",
    val warranty: String = "",
    val imei1: String = "",
    val imei2: String = "",
    val serialNumber: String = "",
    val conditionRating: String = "",
    val batteryHealth: String = "",
    val hasBox: Boolean = true,
    val tags: List<String> = emptyList(),
    val photoFiles: List<String> = emptyList(),
    val purchasePrice: Long = 0L,
    val expectedSalePrice: Long = 0L,
    val soldPrice: Long = 0L,
    val supplierName: String = "",
    val supplierPhone: String = "",
    val purchaseDateMillis: Long = 0L,
    val deletedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val displayTitle: String
        get() = listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ")

    val ramRomLabel: String
        get() = when {
            ram.isNotBlank() && rom.isNotBlank() -> "$ram / $rom"
            ram.isNotBlank() -> ram
            rom.isNotBlank() -> rom
            else -> ""
        }
}

@Keep
@IgnoreExtraProperties
data class PurchaseInvoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val invoiceNo: String = "",
    val category: String = PhoneCategory.NEW.value,
    val partyName: String = "",
    val partyPhone: String = "",
    val dealerBillNo: String = "",
    val sellerCnic: String = "",
    val sellerAddress: String = "",
    val cnicFrontFile: String = "",
    val cnicBackFile: String = "",
    val sellerPhotoFile: String = "",
    val phoneIds: List<String> = emptyList(),
    val totalQuantity: Long = 0L,
    val grandTotal: Long = 0L,
    val status: String = RecordStatus.ACTIVE.value,
    val purchaseDateMillis: Long = 0L,
    val deletedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SoldLineItem(
    val phoneId: String = "",
    val brand: String = "",
    val model: String = "",
    val ram: String = "",
    val rom: String = "",
    val color: String = "",
    val imei1: String = "",
    val imei2: String = "",
    val serialNumber: String = "",
    val category: String = PhoneCategory.NEW.value,
    val ptaStatus: String = "PTA Approved",
    val conditionRating: String = "",
    val purchasePrice: Long = 0L,
    val salePrice: Long = 0L
) {
    val displayTitle: String
        get() = listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ")

    val ramRomLabel: String
        get() = when {
            ram.isNotBlank() && rom.isNotBlank() -> "$ram / $rom"
            ram.isNotBlank() -> ram
            rom.isNotBlank() -> rom
            else -> ""
        }

    fun toMap(): Map<String, Any> = mapOf(
        "phoneId" to phoneId,
        "brand" to brand,
        "model" to model,
        "ram" to ram,
        "rom" to rom,
        "color" to color,
        "imei1" to imei1,
        "imei2" to imei2,
        "serialNumber" to serialNumber,
        "category" to category,
        "ptaStatus" to ptaStatus,
        "conditionRating" to conditionRating,
        "purchasePrice" to purchasePrice,
        "salePrice" to salePrice
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): SoldLineItem = SoldLineItem(
            phoneId = map["phoneId"] as? String ?: "",
            brand = map["brand"] as? String ?: "",
            model = map["model"] as? String ?: "",
            ram = map["ram"] as? String ?: "",
            rom = map["rom"] as? String ?: "",
            color = map["color"] as? String ?: "",
            imei1 = map["imei1"] as? String ?: "",
            imei2 = map["imei2"] as? String ?: "",
            serialNumber = map["serialNumber"] as? String ?: "",
            category = map["category"] as? String ?: PhoneCategory.NEW.value,
            ptaStatus = map["ptaStatus"] as? String ?: "PTA Approved",
            conditionRating = map["conditionRating"] as? String ?: "",
            purchasePrice = (map["purchasePrice"] as? Number)?.toLong() ?: 0L,
            salePrice = (map["salePrice"] as? Number)?.toLong() ?: 0L
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SaleInvoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val invoiceNo: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val promiseDate: String = "",
    val handoverPhotoFile: String = "",
    val phoneIds: List<String> = emptyList(),
    val soldItems: List<Map<String, Any?>> = emptyList(),
    val subtotal: Long = 0L,
    val discount: Long = 0L,
    val netTotal: Long = 0L,
    val totalPurchaseCost: Long = 0L,
    val netProfit: Long = 0L,
    val cashPaid: Long = 0L,
    val jazzCashPaid: Long = 0L,
    val easypaisaPaid: Long = 0L,
    val bankTransferPaid: Long = 0L,
    val initialReceived: Long = 0L,
    val totalReceived: Long = 0L,
    val remainingUdhar: Long = 0L,
    val paymentStatus: String = PaymentStatus.PAID.value,
    val status: String = RecordStatus.ACTIVE.value,
    val saleDateMillis: Long = 0L,
    val deletedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedSoldItems(): List<SoldLineItem> = soldItems.map { SoldLineItem.fromMap(it) }
}

@Keep
@IgnoreExtraProperties
data class UdharPayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val receiptNo: String = "",
    val saleId: String = "",
    val saleInvoiceNo: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val cashAmount: Long = 0L,
    val jazzCashAmount: Long = 0L,
    val easypaisaAmount: Long = 0L,
    val bankTransferAmount: Long = 0L,
    val totalAmount: Long = 0L,
    val note: String = "",
    val status: String = RecordStatus.ACTIVE.value,
    val paymentDateMillis: Long = 0L,
    val deletedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// --- DERIVED UI / DOMAIN MODELS ---

data class DashboardMetrics(
    val inStockTotal: Int = 0,
    val inStockNew: Int = 0,
    val inStockUsed: Int = 0,
    val totalStockInvestment: Long = 0L,
    val todaySalesTotal: Long = 0L,
    val todayNetProfit: Long = 0L,
    val todaySalesCount: Int = 0,
    val cashCollected: Long = 0L,
    val jazzCashCollected: Long = 0L,
    val easypaisaCollected: Long = 0L,
    val bankTransferCollected: Long = 0L,
    val totalPendingUdhar: Long = 0L,
    val pendingUdharCount: Int = 0
)

data class ModelStockGroup(
    val normalizedKey: String,
    val displayModelSpec: String,
    val phones: List<PhoneUnit>,
    val colorCounts: Map<String, Int>,
    val totalInvestment: Long
)

data class CompanyStockGroup(
    val normalizedBrand: String,
    val displayBrand: String,
    val totalUnits: Int,
    val totalInvestment: Long,
    val modelGroups: List<ModelStockGroup>
)

data class CustomerSummary(
    val phoneKey: String,
    val name: String,
    val phone: String,
    val totalDeals: Int,
    val totalUnits: Int,
    val totalSpend: Long,
    val totalUdhar: Long,
    val sales: List<SaleInvoice>,
    val payments: List<UdharPayment>
)

data class SupplierSummary(
    val phoneKey: String,
    val name: String,
    val phone: String,
    val totalDeals: Int,
    val totalUnits: Int,
    val totalPurchased: Long,
    val purchases: List<PurchaseInvoice>
)

sealed interface ImeiCheckResult {
    data object Available : ImeiCheckResult
    data class BlockedInStock(val existingPhone: PhoneUnit) : ImeiCheckResult
    data object BlockedInCurrentBatch : ImeiCheckResult
    data class PreviouslySoldInfo(val previousPhone: PhoneUnit) : ImeiCheckResult
}

enum class RecycleItemType(val collectionName: String, val label: String) {
    PHONE("phones", "Phone Unit"),
    PURCHASE("purchases", "Purchase Bill"),
    SALE("sales", "Sale Invoice"),
    PAYMENT("payments", "Payment Receipt")
}

data class RecycleBinEntry(
    val id: String,
    val type: RecycleItemType,
    val title: String,
    val subtitle: String,
    val deletedAtMillis: Long,
    val daysRemaining: Int
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
