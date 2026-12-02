package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Base64
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class ParsedBackup(
    val profile: ShopProfile?,
    val phones: List<PhoneUnit>,
    val purchases: List<PurchaseInvoice>,
    val sales: List<SaleInvoice>,
    val payments: List<UdharPayment>
)

object ImageAndExportUtils {
    private const val MAX_PHOTO_DIM = 900
    private const val JPEG_QUALITY = 72
    private const val PHOTOS_DIR = "shop_photos"

    fun getPhotosDir(context: Context): File {
        val dir = File(context.filesDir, PHOTOS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getPhotoFile(context: Context, fileName: String): File? {
        if (fileName.isBlank()) return null
        val file = File(getPhotosDir(context), File(fileName).name)
        return if (file.exists()) file else null
    }

    fun loadPhotoBitmap(context: Context, fileName: String): Bitmap? {
        val file = getPhotoFile(context, fileName) ?: return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    /**
     * Compresses any picked URI to max 900px dimension at JPEG 72% quality (~80-170KB)
     * and stores it locally under app-private filesDir/shop_photos/.
     */
    fun compressAndSavePhoto(context: Context, uri: Uri, fixedName: String? = null): String? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sampleSize = 1
            val maxSource = max(bounds.outWidth, bounds.outHeight)
            while (maxSource / sampleSize > MAX_PHOTO_DIM * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null
            val saved = compressBitmapAndSave(context, decoded, fixedName)
            decoded.recycle()
            saved
        }.getOrNull()
    }

    fun compressBitmapAndSave(context: Context, bitmap: Bitmap, fixedName: String? = null): String? {
        return runCatching {
            val w = bitmap.width
            val h = bitmap.height
            val scale = if (max(w, h) > MAX_PHOTO_DIM) {
                MAX_PHOTO_DIM.toFloat() / max(w, h).toFloat()
            } else {
                1f
            }
            val target = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    max(1, (w * scale).roundToInt()),
                    max(1, (h * scale).roundToInt()),
                    true
                )
            } else {
                bitmap
            }
            val fileName = fixedName ?: "img_${UUID.randomUUID().toString().take(12)}.jpg"
            val outFile = File(getPhotosDir(context), fileName)
            FileOutputStream(outFile).use { fos ->
                target.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
            }
            if (target !== bitmap) {
                target.recycle()
            }
            fileName
        }.getOrNull()
    }

    // --- FULL OFFLINE JSON BACKUP EXPORT & RESTORE (INCLUDES COMPRESSED PHOTOS) ---

    fun buildJsonBackup(
        context: Context,
        profile: ShopProfile,
        phones: List<PhoneUnit>,
        purchases: List<PurchaseInvoice>,
        sales: List<SaleInvoice>,
        payments: List<UdharPayment>
    ): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAtMillis", System.currentTimeMillis())

        root.put("shopProfile", JSONObject().apply {
            put("shopName", profile.shopName)
            put("tagline", profile.tagline)
            put("address", profile.address)
            put("phone", profile.phone)
            put("logoFileName", profile.logoFileName)
            put("pinCode", profile.pinCode)
            put("pinEnabled", profile.pinEnabled)
        })

        val referencedPhotos = mutableSetOf<String>()
        if (profile.logoFileName.isNotBlank()) referencedPhotos.add(profile.logoFileName)

        val phonesArr = JSONArray()
        phones.forEach { p ->
            referencedPhotos.addAll(p.photoFiles.filter { it.isNotBlank() })
            phonesArr.put(JSONObject().apply {
                put("id", p.id)
                put("purchaseId", p.purchaseId)
                put("purchaseInvoiceNo", p.purchaseInvoiceNo)
                put("saleId", p.saleId)
                put("saleInvoiceNo", p.saleInvoiceNo)
                put("category", p.category)
                put("status", p.status)
                put("brand", p.brand)
                put("model", p.model)
                put("ram", p.ram)
                put("rom", p.rom)
                put("color", p.color)
                put("ptaStatus", p.ptaStatus)
                put("warranty", p.warranty)
                put("imei1", p.imei1)
                put("imei2", p.imei2)
                put("serialNumber", p.serialNumber)
                put("conditionRating", p.conditionRating)
                put("batteryHealth", p.batteryHealth)
                put("hasBox", p.hasBox)
                put("tags", JSONArray(p.tags))
                put("photoFiles", JSONArray(p.photoFiles))
                put("purchasePrice", p.purchasePrice)
                put("expectedSalePrice", p.expectedSalePrice)
                put("soldPrice", p.soldPrice)
                put("supplierName", p.supplierName)
                put("supplierPhone", p.supplierPhone)
                put("purchaseDateMillis", p.purchaseDateMillis)
                put("deletedAtMillis", p.deletedAtMillis)
            })
        }
        root.put("phones", phonesArr)

        val purchasesArr = JSONArray()
        purchases.forEach { pur ->
            listOf(pur.cnicFrontFile, pur.cnicBackFile, pur.sellerPhotoFile)
                .filter { it.isNotBlank() }
                .forEach { referencedPhotos.add(it) }
            purchasesArr.put(JSONObject().apply {
                put("id", pur.id)
                put("invoiceNo", pur.invoiceNo)
                put("category", pur.category)
                put("partyName", pur.partyName)
                put("partyPhone", pur.partyPhone)
                put("dealerBillNo", pur.dealerBillNo)
                put("sellerCnic", pur.sellerCnic)
                put("sellerAddress", pur.sellerAddress)
                put("cnicFrontFile", pur.cnicFrontFile)
                put("cnicBackFile", pur.cnicBackFile)
                put("sellerPhotoFile", pur.sellerPhotoFile)
                put("phoneIds", JSONArray(pur.phoneIds))
                put("totalQuantity", pur.totalQuantity)
                put("grandTotal", pur.grandTotal)
                put("status", pur.status)
                put("purchaseDateMillis", pur.purchaseDateMillis)
                put("deletedAtMillis", pur.deletedAtMillis)
            })
        }
        root.put("purchases", purchasesArr)

        val salesArr = JSONArray()
        sales.forEach { s ->
            if (s.handoverPhotoFile.isNotBlank()) referencedPhotos.add(s.handoverPhotoFile)
            val itemsArr = JSONArray()
            s.parsedSoldItems().forEach { item ->
                itemsArr.put(JSONObject(item.toMap()))
            }
            salesArr.put(JSONObject().apply {
                put("id", s.id)
                put("invoiceNo", s.invoiceNo)
                put("customerName", s.customerName)
                put("customerPhone", s.customerPhone)
                put("promiseDate", s.promiseDate)
                put("handoverPhotoFile", s.handoverPhotoFile)
                put("phoneIds", JSONArray(s.phoneIds))
                put("soldItems", itemsArr)
                put("subtotal", s.subtotal)
                put("discount", s.discount)
                put("netTotal", s.netTotal)
                put("totalPurchaseCost", s.totalPurchaseCost)
                put("netProfit", s.netProfit)
                put("cashPaid", s.cashPaid)
                put("jazzCashPaid", s.jazzCashPaid)
                put("easypaisaPaid", s.easypaisaPaid)
                put("bankTransferPaid", s.bankTransferPaid)
                put("initialReceived", s.initialReceived)
                put("totalReceived", s.totalReceived)
                put("remainingUdhar", s.remainingUdhar)
                put("paymentStatus", s.paymentStatus)
                put("status", s.status)
                put("saleDateMillis", s.saleDateMillis)
                put("deletedAtMillis", s.deletedAtMillis)
            })
        }
        root.put("sales", salesArr)

        val paymentsArr = JSONArray()
        payments.forEach { pay ->
            paymentsArr.put(JSONObject().apply {
                put("id", pay.id)
                put("receiptNo", pay.receiptNo)
                put("saleId", pay.saleId)
                put("saleInvoiceNo", pay.saleInvoiceNo)
                put("customerName", pay.customerName)
                put("customerPhone", pay.customerPhone)
                put("cashAmount", pay.cashAmount)
                put("jazzCashAmount", pay.jazzCashAmount)
                put("easypaisaAmount", pay.easypaisaAmount)
                put("bankTransferAmount", pay.bankTransferAmount)
                put("totalAmount", pay.totalAmount)
                put("note", pay.note)
                put("status", pay.status)
                put("paymentDateMillis", pay.paymentDateMillis)
                put("deletedAtMillis", pay.deletedAtMillis)
            })
        }
        root.put("payments", paymentsArr)

        // Embed compressed JPEG photos as base64 strings
        val photosObj = JSONObject()
        referencedPhotos.forEach { name ->
            val file = getPhotoFile(context, name)
            if (file != null && file.exists()) {
                runCatching {
                    val bytes = file.readBytes()
                    photosObj.put(name, Base64.encodeToString(bytes, Base64.NO_WRAP))
                }
            }
        }
        root.put("photosBase64", photosObj)

        return root.toString(2)
    }

    fun parseJsonBackup(context: Context, jsonText: String): ParsedBackup {
        val root = JSONObject(jsonText)

        // Restore embedded compressed photos locally
        val photosObj = root.optJSONObject("photosBase64")
        if (photosObj != null) {
            val dir = getPhotosDir(context)
            val keys = photosObj.keys()
            while (keys.hasNext()) {
                val name = File(keys.next()).name
                val b64 = photosObj.optString(name, "")
                if (name.isNotBlank() && b64.isNotBlank()) {
                    runCatching {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        File(dir, name).writeBytes(bytes)
                    }
                }
            }
        }

        val profObj = root.optJSONObject("shopProfile")
        val profile = profObj?.let {
            ShopProfile(
                shopName = it.optString("shopName", ShopDefaults.SHOP_NAME),
                tagline = it.optString("tagline", ShopDefaults.TAGLINE),
                address = it.optString("address", ShopDefaults.ADDRESS),
                phone = it.optString("phone", ""),
                logoFileName = it.optString("logoFileName", ""),
                pinCode = it.optString("pinCode", ""),
                pinEnabled = it.optBoolean("pinEnabled", false)
            )
        }

        fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            return (0 until length()).mapNotNull { idx -> optString(idx, null) }
        }

        val phones = mutableListOf<PhoneUnit>()
        val phonesArr = root.optJSONArray("phones") ?: JSONArray()
        for (i in 0 until phonesArr.length()) {
            val o = phonesArr.getJSONObject(i)
            phones.add(
                PhoneUnit(
                    id = o.optString("id", ""),
                    purchaseId = o.optString("purchaseId", ""),
                    purchaseInvoiceNo = o.optString("purchaseInvoiceNo", ""),
                    saleId = o.optString("saleId", ""),
                    saleInvoiceNo = o.optString("saleInvoiceNo", ""),
                    category = o.optString("category", PhoneCategory.NEW.value),
                    status = o.optString("status", PhoneStatus.IN_STOCK.value),
                    brand = o.optString("brand", ""),
                    model = o.optString("model", ""),
                    ram = o.optString("ram", ""),
                    rom = o.optString("rom", ""),
                    color = o.optString("color", ""),
                    ptaStatus = o.optString("ptaStatus", "PTA Approved"),
                    warranty = o.optString("warranty", ""),
                    imei1 = o.optString("imei1", ""),
                    imei2 = o.optString("imei2", ""),
                    serialNumber = o.optString("serialNumber", ""),
                    conditionRating = o.optString("conditionRating", ""),
                    batteryHealth = o.optString("batteryHealth", ""),
                    hasBox = o.optBoolean("hasBox", true),
                    tags = o.optJSONArray("tags").toStringList(),
                    photoFiles = o.optJSONArray("photoFiles").toStringList(),
                    purchasePrice = o.optLong("purchasePrice", 0L),
                    expectedSalePrice = o.optLong("expectedSalePrice", 0L),
                    soldPrice = o.optLong("soldPrice", 0L),
                    supplierName = o.optString("supplierName", ""),
                    supplierPhone = o.optString("supplierPhone", ""),
                    purchaseDateMillis = o.optLong("purchaseDateMillis", System.currentTimeMillis()),
                    deletedAtMillis = o.optLong("deletedAtMillis", 0L)
                )
            )
        }

        val purchases = mutableListOf<PurchaseInvoice>()
        val purArr = root.optJSONArray("purchases") ?: JSONArray()
        for (i in 0 until purArr.length()) {
            val o = purArr.getJSONObject(i)
            purchases.add(
                PurchaseInvoice(
                    id = o.optString("id", ""),
                    invoiceNo = o.optString("invoiceNo", ""),
                    category = o.optString("category", PhoneCategory.NEW.value),
                    partyName = o.optString("partyName", ""),
                    partyPhone = o.optString("partyPhone", ""),
                    dealerBillNo = o.optString("dealerBillNo", ""),
                    sellerCnic = o.optString("sellerCnic", ""),
                    sellerAddress = o.optString("sellerAddress", ""),
                    cnicFrontFile = o.optString("cnicFrontFile", ""),
                    cnicBackFile = o.optString("cnicBackFile", ""),
                    sellerPhotoFile = o.optString("sellerPhotoFile", ""),
                    phoneIds = o.optJSONArray("phoneIds").toStringList(),
                    totalQuantity = o.optLong("totalQuantity", 0L),
                    grandTotal = o.optLong("grandTotal", 0L),
                    status = o.optString("status", RecordStatus.ACTIVE.value),
                    purchaseDateMillis = o.optLong("purchaseDateMillis", System.currentTimeMillis()),
                    deletedAtMillis = o.optLong("deletedAtMillis", 0L)
                )
            )
        }

        val sales = mutableListOf<SaleInvoice>()
        val salesArr = root.optJSONArray("sales") ?: JSONArray()
        for (i in 0 until salesArr.length()) {
            val o = salesArr.getJSONObject(i)
            val itemsArr = o.optJSONArray("soldItems") ?: JSONArray()
            val itemMaps = mutableListOf<Map<String, Any?>>()
            for (j in 0 until itemsArr.length()) {
                val itObj = itemsArr.getJSONObject(j)
                itemMaps.add(
                    mapOf(
                        "phoneId" to itObj.optString("phoneId", ""),
                        "brand" to itObj.optString("brand", ""),
                        "model" to itObj.optString("model", ""),
                        "ram" to itObj.optString("ram", ""),
                        "rom" to itObj.optString("rom", ""),
                        "color" to itObj.optString("color", ""),
                        "imei1" to itObj.optString("imei1", ""),
                        "imei2" to itObj.optString("imei2", ""),
                        "serialNumber" to itObj.optString("serialNumber", ""),
                        "category" to itObj.optString("category", PhoneCategory.NEW.value),
                        "ptaStatus" to itObj.optString("ptaStatus", "PTA Approved"),
                        "conditionRating" to itObj.optString("conditionRating", ""),
                        "purchasePrice" to itObj.optLong("purchasePrice", 0L),
                        "salePrice" to itObj.optLong("salePrice", 0L)
                    )
                )
            }
            sales.add(
                SaleInvoice(
                    id = o.optString("id", ""),
                    invoiceNo = o.optString("invoiceNo", ""),
                    customerName = o.optString("customerName", ""),
                    customerPhone = o.optString("customerPhone", ""),
                    promiseDate = o.optString("promiseDate", ""),
                    handoverPhotoFile = o.optString("handoverPhotoFile", ""),
                    phoneIds = o.optJSONArray("phoneIds").toStringList(),
                    soldItems = itemMaps,
                    subtotal = o.optLong("subtotal", 0L),
                    discount = o.optLong("discount", 0L),
                    netTotal = o.optLong("netTotal", 0L),
                    totalPurchaseCost = o.optLong("totalPurchaseCost", 0L),
                    netProfit = o.optLong("netProfit", 0L),
                    cashPaid = o.optLong("cashPaid", 0L),
                    jazzCashPaid = o.optLong("jazzCashPaid", 0L),
                    easypaisaPaid = o.optLong("easypaisaPaid", 0L),
                    bankTransferPaid = o.optLong("bankTransferPaid", 0L),
                    initialReceived = o.optLong("initialReceived", 0L),
                    totalReceived = o.optLong("totalReceived", 0L),
                    remainingUdhar = o.optLong("remainingUdhar", 0L),
                    paymentStatus = o.optString("paymentStatus", PaymentStatus.PAID.value),
                    status = o.optString("status", RecordStatus.ACTIVE.value),
                    saleDateMillis = o.optLong("saleDateMillis", System.currentTimeMillis()),
                    deletedAtMillis = o.optLong("deletedAtMillis", 0L)
                )
            )
        }

        val payments = mutableListOf<UdharPayment>()
        val payArr = root.optJSONArray("payments") ?: JSONArray()
        for (i in 0 until payArr.length()) {
            val o = payArr.getJSONObject(i)
            payments.add(
                UdharPayment(
                    id = o.optString("id", ""),
                    receiptNo = o.optString("receiptNo", ""),
                    saleId = o.optString("saleId", ""),
                    saleInvoiceNo = o.optString("saleInvoiceNo", ""),
                    customerName = o.optString("customerName", ""),
                    customerPhone = o.optString("customerPhone", ""),
                    cashAmount = o.optLong("cashAmount", 0L),
                    jazzCashAmount = o.optLong("jazzCashAmount", 0L),
                    easypaisaAmount = o.optLong("easypaisaAmount", 0L),
                    bankTransferAmount = o.optLong("bankTransferAmount", 0L),
                    totalAmount = o.optLong("totalAmount", 0L),
                    note = o.optString("note", ""),
                    status = o.optString("status", RecordStatus.ACTIVE.value),
                    paymentDateMillis = o.optLong("paymentDateMillis", System.currentTimeMillis()),
                    deletedAtMillis = o.optLong("deletedAtMillis", 0L)
                )
            )
        }

        return ParsedBackup(profile, phones, purchases, sales, payments)
    }

    // --- EXCEL-COMPATIBLE CSV EXPORT ---

    fun buildCsvExport(
        phones: List<PhoneUnit>,
        sales: List<SaleInvoice>,
        payments: List<UdharPayment>
    ): String {
        fun esc(s: String): String = "\"${s.replace("\"", "\"\"")}\""
        val sb = StringBuilder()
        sb.appendLine("=== INVENTORY & PURCHASES ===")
        sb.appendLine("Purchase Invoice,Date,Category,Status,Brand,Model,RAM,ROM,Color,PTA,IMEI 1,IMEI 2,Serial,Purchase Price (Rs.),Expected Sale (Rs.),Sold Price (Rs.),Supplier,Supplier Phone")
        phones.filter { it.status != PhoneStatus.DELETED.value }.forEach { p ->
            sb.appendLine(
                listOf(
                    p.purchaseInvoiceNo,
                    FormatUtils.formatDateOnly(p.purchaseDateMillis),
                    p.category,
                    p.status,
                    p.brand,
                    p.model,
                    p.ram,
                    p.rom,
                    p.color,
                    p.ptaStatus,
                    p.imei1,
                    p.imei2,
                    p.serialNumber,
                    p.purchasePrice.toString(),
                    p.expectedSalePrice.toString(),
                    p.soldPrice.toString(),
                    p.supplierName,
                    p.supplierPhone
                ).joinToString(",") { esc(it) }
            )
        }
        sb.appendLine()
        sb.appendLine("=== SALES INVOICES ===")
        sb.appendLine("Sale Invoice,Date,Customer,Phone,Units,Subtotal,Discount,Net Total,Received,Remaining Udhar,Net Profit,Status")
        sales.filter { it.status == RecordStatus.ACTIVE.value }.forEach { s ->
            sb.appendLine(
                listOf(
                    s.invoiceNo,
                    FormatUtils.formatDateOnly(s.saleDateMillis),
                    s.customerName,
                    s.customerPhone,
                    s.phoneIds.size.toString(),
                    s.subtotal.toString(),
                    s.discount.toString(),
                    s.netTotal.toString(),
                    s.totalReceived.toString(),
                    s.remainingUdhar.toString(),
                    s.netProfit.toString(),
                    s.paymentStatus
                ).joinToString(",") { esc(it) }
            )
        }
        sb.appendLine()
        sb.appendLine("=== UDHAR PAYMENTS ===")
        sb.appendLine("Receipt No,Date,Sale Invoice,Customer,Phone,Cash,JazzCash,Easypaisa,Bank Transfer,Total Paid,Note")
        payments.filter { it.status == RecordStatus.ACTIVE.value }.forEach { pay ->
            sb.appendLine(
                listOf(
                    pay.receiptNo,
                    FormatUtils.formatDateOnly(pay.paymentDateMillis),
                    pay.saleInvoiceNo,
                    pay.customerName,
                    pay.customerPhone,
                    pay.cashAmount.toString(),
                    pay.jazzCashAmount.toString(),
                    pay.easypaisaAmount.toString(),
                    pay.bankTransferAmount.toString(),
                    pay.totalAmount.toString(),
                    pay.note
                ).joinToString(",") { esc(it) }
            )
        }
        return sb.toString()
    }

    // --- PDF GENERATION, SHARE, & PRINT ---

    fun createInvoicePdfFile(
        context: Context,
        fileNamePrefix: String,
        profile: ShopProfile,
        badgeText: String,
        badgeColorHex: Int,
        headerMeta: List<Pair<String, String>>,
        tableHeader: String,
        tableRows: List<String>,
        totalsLines: List<Pair<String, String>>,
        footerNote: String = "Thank you for your business!"
    ): File {
        val pageWidth = 595
        val pageHeight = 842
        val document = PdfDocument()

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#059669")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 10f
            isAntiAlias = true
        }
        val boldPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val monoPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }
        val badgePaint = Paint().apply {
            color = badgeColorHex
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        var pageNum = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas
        var y = 44f
        val left = 36f
        val right = pageWidth - 36f

        // Header
        canvas.drawText(profile.shopName.ifBlank { ShopDefaults.SHOP_NAME }, left, y, titlePaint)
        y += 16f
        if (profile.tagline.isNotBlank()) {
            canvas.drawText(profile.tagline, left, y, subtitlePaint)
            y += 14f
        }
        if (profile.address.isNotBlank()) {
            canvas.drawText(profile.address, left, y, bodyPaint)
            y += 13f
        }
        if (profile.phone.isNotBlank()) {
            canvas.drawText("Phone: ${profile.phone}", left, y, bodyPaint)
            y += 13f
        }

        // Stamp Badge on top right
        val badgeW = badgePaint.measureText(badgeText)
        canvas.drawText(badgeText, right - badgeW, 44f, badgePaint)

        y += 6f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 18f

        headerMeta.forEach { (k, v) ->
            canvas.drawText("$k:", left, y, boldPaint)
            canvas.drawText(v, left + 125f, y, bodyPaint)
            y += 15f
        }

        y += 8f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 16f
        canvas.drawText(tableHeader, left, y, boldPaint)
        y += 12f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 15f

        tableRows.forEach { row ->
            if (y > pageHeight - 130f) {
                document.finishPage(page)
                pageNum += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 44f
            }
            // Wrap long lines cleanly
            val chunks = row.chunked(78)
            chunks.forEach { chunk ->
                canvas.drawText(chunk, left, y, monoPaint)
                y += 13f
            }
            y += 4f
        }

        y += 6f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 18f

        totalsLines.forEach { (label, value) ->
            if (y > pageHeight - 60f) {
                document.finishPage(page)
                pageNum += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 44f
            }
            canvas.drawText(label, left, y, boldPaint)
            val valW = boldPaint.measureText(value)
            canvas.drawText(value, right - valW, y, boldPaint)
            y += 17f
        }

        y += 18f
        canvas.drawText(footerNote, left, y, bodyPaint)

        document.finishPage(page)

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = fileNamePrefix.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportsDir, "$safeName.pdf")
        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()
        return outFile
    }

    fun sharePdfFile(context: Context, pdfFile: File, subject: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share Invoice PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                runCatching {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure {
                    callback.onWriteFailed(it.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }
}
