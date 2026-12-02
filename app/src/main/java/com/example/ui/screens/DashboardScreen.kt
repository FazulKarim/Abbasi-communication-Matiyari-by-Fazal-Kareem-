package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DashboardMetrics
import com.example.data.ShopDefaults
import com.example.data.ShopProfile
import com.example.ui.components.LocalPhotoThumbnail
import com.example.ui.components.MoneyText
import com.example.ui.theme.*

@Composable
fun DashboardScreen(
    profile: ShopProfile,
    metrics: DashboardMetrics,
    privacyMode: Boolean,
    onTogglePrivacy: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewPurchase: () -> Unit,
    onUsedPurchase: () -> Unit,
    onSellPhone: () -> Unit,
    onOpenStock: () -> Unit,
    onOpenUdhar: () -> Unit,
    onOpenDirectory: () -> Unit,
    onOpenHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasLightGray),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Top Brand Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(SlateNavy, Color(0xFF1E293B))
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (profile.logoFileName.isNotBlank()) {
                            LocalPhotoThumbnail(
                                fileName = profile.logoFileName,
                                contentDescription = "Shop Logo",
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(EmeraldPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Smartphone,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.shopName.ifBlank { ShopDefaults.SHOP_NAME },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = profile.tagline.ifBlank { ShopDefaults.TAGLINE },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF6EE7B7),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalIconButton(
                            onClick = onTogglePrivacy,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (privacyMode) AmberWarning else Color.White.copy(alpha = 0.12f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("privacy_mode_toggle")
                        ) {
                            Icon(
                                imageVector = if (privacyMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (privacyMode) "Disable Privacy Mode" else "Enable Privacy Mode"
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onOpenSettings,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.White.copy(alpha = 0.12f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings"
                            )
                        }
                    }
                }
            }
        }

        // Privacy Mode Active Banner
        if (privacyMode) {
            item {
                Surface(
                    color = AmberContainer,
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.VisibilityOff,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Privacy Mode ON — Purchase prices, profit & stock investment masked",
                            style = MaterialTheme.typography.labelMedium,
                            color = OnAmberContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 4 Compact Summary Cards (2x2 Fintech Grid)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Card 1: Available Stock
                    SummaryMetricCard(
                        title = "Available Stock",
                        icon = Icons.Default.Inventory2,
                        iconBg = EmeraldContainer,
                        iconTint = EmeraldPrimary,
                        onClick = onOpenStock,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_available_stock")
                    ) {
                        Text(
                            text = "${metrics.inStockTotal} pcs",
                            style = MaterialTheme.typography.headlineSmall,
                            color = SlateNavy,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "New: ${metrics.inStockNew} • Used: ${metrics.inStockUsed}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SlateMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        MoneyText(
                            amount = metrics.totalStockInvestment,
                            privacyMode = privacyMode,
                            sensitive = true,
                            color = EmeraldPrimary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    // Card 2: Today's Sales & Net Profit
                    SummaryMetricCard(
                        title = "Today's Sales",
                        icon = Icons.Default.TrendingUp,
                        iconBg = InfoBlueContainer,
                        iconTint = InfoBlue,
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_today_sales")
                    ) {
                        MoneyText(
                            amount = metrics.todaySalesTotal,
                            privacyMode = privacyMode,
                            sensitive = false,
                            color = SlateNavy,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${metrics.todaySalesCount} sale${if (metrics.todaySalesCount == 1) "" else "s"} today",
                            style = MaterialTheme.typography.labelMedium,
                            color = SlateMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Profit: ",
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateSecondary
                            )
                            MoneyText(
                                amount = metrics.todayNetProfit,
                                privacyMode = privacyMode,
                                sensitive = true,
                                color = if (metrics.todayNetProfit >= 0L) EmeraldPrimary else CrimsonUdhar,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                // Card 3: Cash & Online Collections Breakdown (Full-width compact strip)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    border = BorderStroke(1.dp, SubtleBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Today's Cash & Online Collections",
                                style = MaterialTheme.typography.titleSmall,
                                color = SlateNavy
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CollectionChip("Cash", metrics.cashCollected, EmeraldPrimary, Modifier.weight(1f))
                            CollectionChip("JazzCash", metrics.jazzCashCollected, JazzCashRed, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CollectionChip("Easypaisa", metrics.easypaisaCollected, EasypaisaGreen, Modifier.weight(1f))
                            CollectionChip("Bank", metrics.bankTransferCollected, BankIndigo, Modifier.weight(1f))
                        }
                    }
                }

                // Card 4: Total Pending Udhar / Baqaya
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenUdhar() }
                        .testTag("card_pending_udhar"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (metrics.totalPendingUdhar > 0L) CrimsonContainer else CardWhite
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (metrics.totalPendingUdhar > 0L) CrimsonUdhar.copy(alpha = 0.35f) else SubtleBorder
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CrimsonUdhar.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Payments,
                                    contentDescription = null,
                                    tint = CrimsonUdhar,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Total Pending Udhar / Baqaya",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = OnCrimsonContainer
                                )
                                Text(
                                    text = "${metrics.pendingUdharCount} pending invoice${if (metrics.pendingUdharCount == 1) "" else "s"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateSecondary
                                )
                            }
                        }
                        MoneyText(
                            amount = metrics.totalPendingUdhar,
                            privacyMode = false,
                            sensitive = false,
                            color = CrimsonUdhar,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }
            }
        }

        // Primary POS Counter Actions
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Quick Counter Actions",
                    style = MaterialTheme.typography.titleMedium,
                    color = SlateNavy,
                    fontWeight = FontWeight.Bold
                )

                // Prominent Primary Sell Phone CTA
                Button(
                    onClick = onSellPhone,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("action_sell_phone")
                ) {
                    Icon(Icons.Default.PointOfSale, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Sell Phone (Single / Bulk Invoice)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                // New & Used Purchase side by side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PosActionTile(
                        title = "+ New Phone\nPurchase",
                        subtitle = "Supplier batch",
                        icon = Icons.Default.AddBox,
                        accent = EmeraldPrimary,
                        bg = EmeraldContainer,
                        onClick = onNewPurchase,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_new_purchase")
                    )
                    PosActionTile(
                        title = "+ Used Phone\nPurchase",
                        subtitle = "Seller & CNIC",
                        icon = Icons.Default.PhonelinkSetup,
                        accent = AmberWarning,
                        bg = AmberContainer,
                        onClick = onUsedPurchase,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_used_purchase")
                    )
                }

                // Stock & Udhar side by side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PosActionTile(
                        title = "Available\nStock",
                        subtitle = "Model summary",
                        icon = Icons.Default.Inventory,
                        accent = SlateNavy,
                        bg = SurfaceMuted,
                        onClick = onOpenStock,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_available_stock")
                    )
                    PosActionTile(
                        title = "Udhar /\nBaqaya",
                        subtitle = "Receive cash",
                        icon = Icons.Default.AccountBalance,
                        accent = CrimsonUdhar,
                        bg = CrimsonContainer,
                        onClick = onOpenUdhar,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_udhar")
                    )
                }

                // Directory & History side by side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PosActionTile(
                        title = "Customers &\nSuppliers",
                        subtitle = "Auto directory",
                        icon = Icons.Default.Groups,
                        accent = InfoBlue,
                        bg = InfoBlueContainer,
                        onClick = onOpenDirectory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_directory")
                    )
                    PosActionTile(
                        title = "Sales & Purchase\nHistory",
                        subtitle = "Edit & invoices",
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        accent = Color(0xFF7C3AED),
                        bg = Color(0xFFF5F3FF),
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("action_history")
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricCard(
    title: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        border = BorderStroke(1.dp, SubtleBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = SlateSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun CollectionChip(
    label: String,
    amount: Long,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = CanvasLightGray,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SubtleBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(label, style = MaterialTheme.typography.labelMedium, color = SlateSecondary)
            }
            Spacer(Modifier.height(2.dp))
            MoneyText(
                amount = amount,
                privacyMode = false,
                color = SlateNavy,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun PosActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        border = BorderStroke(1.dp, SubtleBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = SlateNavy,
                fontWeight = FontWeight.Bold,
                minLines = 2
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }
    }
}
