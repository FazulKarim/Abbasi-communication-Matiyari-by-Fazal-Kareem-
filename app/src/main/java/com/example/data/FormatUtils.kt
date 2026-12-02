package com.example.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max

enum class StockAgingLevel {
    NEUTRAL,
    AMBER,
    RED
}

object FormatUtils {
    private val whitespaceRegex = Regex("\\s+")
    private val numberFormat = NumberFormat.getNumberInstance(Locale.US)

    fun normalizeSpec(input: String): String {
        return input.trim().replace(whitespaceRegex, " ")
    }

    fun normalizeKey(input: String): String {
        return normalizeSpec(input).lowercase(Locale.ROOT)
    }

    fun normalizePhoneKey(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (digits.length >= 10) digits.takeLast(10) else digits
    }

    fun formatPkr(amount: Long, privacyMode: Boolean = false, sensitive: Boolean = false): String {
        if (privacyMode && sensitive) {
            return "${ShopDefaults.CURRENCY} ••••••"
        }
        val sign = if (amount < 0) "-" else ""
        val absVal = kotlin.math.abs(amount)
        return "$sign${ShopDefaults.CURRENCY} ${numberFormat.format(absVal)}"
    }

    fun daysInStock(purchaseDateMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        if (purchaseDateMillis <= 0L) return 0
        val startCal = Calendar.getInstance().apply {
            timeInMillis = purchaseDateMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diff = todayCal.timeInMillis - startCal.timeInMillis
        return max(0L, TimeUnit.MILLISECONDS.toDays(diff)).toInt()
    }

    fun daysInStockLabel(days: Int): String = when (days) {
        0 -> "Today"
        1 -> "1 day"
        else -> "$days days"
    }

    fun stockAgingLevel(days: Int): StockAgingLevel = when {
        days >= 30 -> StockAgingLevel.RED
        days >= 15 -> StockAgingLevel.AMBER
        else -> StockAgingLevel.NEUTRAL
    }

    fun isToday(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (epochMillis <= 0L) return false
        val c1 = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val c2 = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "—"
        val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
        return fmt.format(Date(millis))
    }

    fun formatDateOnly(millis: Long): String {
        if (millis <= 0L) return "—"
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        return fmt.format(Date(millis))
    }

    fun nextSequentialNumber(prefix: String, existingNumbers: List<String>): String {
        val maxNum = existingNumbers.mapNotNull { code ->
            val trimmed = code.trim()
            val numPart = trimmed.substringAfter("$prefix-", "")
            numPart.toIntOrNull()
        }.maxOrNull() ?: 0
        val next = maxNum + 1
        return "$prefix-${next.toString().padStart(4, '0')}"
    }

    fun daysRemainingInRecycleBin(deletedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        if (deletedAtMillis <= 0L) return 30
        val elapsed = TimeUnit.MILLISECONDS.toDays(max(0L, nowMillis - deletedAtMillis))
        return max(0L, ShopDefaults.RECYCLE_BIN_DAYS - elapsed).toInt()
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        if (text.isBlank()) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied!", Toast.LENGTH_SHORT).show()
    }

    fun launchCall(context: Context, phone: String) {
        val clean = phone.filter { it.isDigit() || it == '+' }
        if (clean.isBlank()) {
            Toast.makeText(context, "No phone number available", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, "Unable to open dialer", Toast.LENGTH_SHORT).show() }
    }

    fun launchWhatsApp(context: Context, phone: String, message: String = "") {
        var digits = phone.filter { it.isDigit() }
        if (digits.isBlank()) {
            Toast.makeText(context, "No phone number available", Toast.LENGTH_SHORT).show()
            return
        }
        // Normalize Pakistani local numbers (03XXXXXXXXX -> 923XXXXXXXXX)
        if (digits.startsWith("0") && digits.length == 11) {
            digits = "92${digits.drop(1)}"
        }
        val encoded = Uri.encode(message)
        val url = if (message.isNotBlank()) "https://wa.me/$digits?text=$encoded" else "https://wa.me/$digits"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, "Unable to open WhatsApp", Toast.LENGTH_SHORT).show() }
    }
}
