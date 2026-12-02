package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FormatUtils
import com.example.data.ImageAndExportUtils
import com.example.data.StockAgingLevel
import com.example.ui.theme.*

@Composable
fun MoneyText(
    amount: Long,
    privacyMode: Boolean,
    sensitive: Boolean = false,
    modifier: Modifier = Modifier,
    color: Color = SlateNavy,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium,
    fontWeight: FontWeight? = FontWeight.Bold
) {
    Text(
        text = FormatUtils.formatPkr(amount, privacyMode = privacyMode, sensitive = sensitive),
        modifier = modifier,
        color = color,
        style = style.copy(fontFamily = MonoFontFamily),
        fontWeight = fontWeight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun DaysInStockBadge(
    purchaseDateMillis: Long,
    modifier: Modifier = Modifier
) {
    val days = remember(purchaseDateMillis) { FormatUtils.daysInStock(purchaseDateMillis) }
    val label = remember(days) { FormatUtils.daysInStockLabel(days) }
    val level = remember(days) { FormatUtils.stockAgingLevel(days) }
    val (bg, fg) = when (level) {
        StockAgingLevel.NEUTRAL -> SurfaceMuted to SlateSecondary
        StockAgingLevel.AMBER -> AmberContainer to OnAmberContainer
        StockAgingLevel.RED -> CrimsonContainer to OnCrimsonContainer
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun StatusPillBadge(
    text: String,
    backgroundColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = backgroundColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun CopyableCodeRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    if (value.isBlank()) return
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CanvasLightGray)
            .clickable { FormatUtils.copyToClipboard(context, label, value) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = "$label:",
                style = MaterialTheme.typography.labelMedium,
                color = SlateMuted,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = SlateNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = { FormatUtils.copyToClipboard(context, label, value) },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy $label",
                tint = EmeraldPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun SearchBarField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = SlateMuted) },
        leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = null, tint = SlateMuted)
        },
        trailingIcon = {
            if (query.isNotBlank()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search", tint = SlateMuted)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = CardWhite,
            unfocusedContainerColor = CardWhite,
            focusedBorderColor = EmeraldPrimary,
            unfocusedBorderColor = SubtleBorder
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun DoubleTapSubmitButton(
    text: String,
    savingText: String = "Saving...",
    isSaving: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = EmeraldPrimary,
    icon: ImageVector? = null,
    testTag: String = "submit_action_button"
) {
    Button(
        onClick = { if (!isSaving) onClick() },
        enabled = enabled && !isSaving,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White
        ),
        modifier = modifier
            .height(52.dp)
            .testTag(testTag)
    ) {
        if (isSaving) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = Color.White,
                strokeWidth = 2.dp
            )
            Spacer(Modifier.width(10.dp))
            Text(savingText, fontWeight = FontWeight.Bold)
        } else {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        border = BorderStroke(1.dp, SubtleBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(EmeraldContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = SlateNavy,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun LocalPhotoThumbnail(
    fileName: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmap: Bitmap? = remember(fileName) {
        if (fileName.isBlank()) null else ImageAndExportUtils.loadPhotoBitmap(context, fileName)
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(SurfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = contentDescription,
                tint = SlateMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun SinglePhotoPickerTile(
    label: String,
    fileName: String,
    onPhotoSaved: (String) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val saved = ImageAndExportUtils.compressAndSavePhoto(context, uri)
            if (saved != null) onPhotoSaved(saved)
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            val saved = ImageAndExportUtils.compressBitmapAndSave(context, bmp)
            if (saved != null) onPhotoSaved(saved)
        }
    }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CanvasLightGray),
        border = BorderStroke(1.dp, SubtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = SlateSecondary, fontWeight = FontWeight.SemiBold)
            if (fileName.isNotBlank()) {
                Box(modifier = Modifier.size(72.dp)) {
                    LocalPhotoThumbnail(
                        fileName = fileName,
                        contentDescription = label,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                    )
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(CrimsonUdhar)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove $label",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalIconButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = "Pick $label from gallery", modifier = Modifier.size(18.dp))
                    }
                    FilledTonalIconButton(
                        onClick = { cameraLauncher.launch(null) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = "Capture $label", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun MultiPhotoPickerRow(
    label: String,
    photoFiles: List<String>,
    maxPhotos: Int = 5,
    onPhotosChanged: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && photoFiles.size < maxPhotos) {
            val saved = ImageAndExportUtils.compressAndSavePhoto(context, uri)
            if (saved != null) onPhotosChanged(photoFiles + saved)
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null && photoFiles.size < maxPhotos) {
            val saved = ImageAndExportUtils.compressBitmapAndSave(context, bmp)
            if (saved != null) onPhotosChanged(photoFiles + saved)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = SlateNavy)
            if (photoFiles.size < maxPhotos) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gallery", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { cameraLauncher.launch(null) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Camera", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        if (photoFiles.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(photoFiles) { fileName ->
                    Box(modifier = Modifier.size(72.dp)) {
                        LocalPhotoThumbnail(
                            fileName = fileName,
                            contentDescription = "Attached phone photo",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                        )
                        IconButton(
                            onClick = { onPhotosChanged(photoFiles - fileName) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(CrimsonUdhar)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AutoSuggestField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    modifier: Modifier = Modifier
) {
    val filtered = remember(value, suggestions) {
        if (value.isBlank()) suggestions.take(6)
        else suggestions.filter {
            it.contains(value.trim(), ignoreCase = true) && !it.equals(value.trim(), ignoreCase = true)
        }.take(6)
    }
    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        if (filtered.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                items(filtered) { item ->
                    SuggestionChip(
                        onClick = { onValueChange(item) },
                        label = { Text(item, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }
    }
}

@Composable
fun PinLockScreen(
    shopName: String,
    expectedPin: String,
    onUnlocked: () -> Unit
) {
    var entered by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    Scaffold(containerColor = CanvasLightGray) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(EmeraldContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(shopName, style = MaterialTheme.typography.titleLarge, color = SlateNavy, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Enter 4-Digit Shop PIN", style = MaterialTheme.typography.bodyMedium, color = SlateMuted)
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = entered,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(4)
                    entered = digits
                    error = false
                    if (digits.length == 4) {
                        if (digits == expectedPin) {
                            onUnlocked()
                        } else {
                            error = true
                            entered = ""
                        }
                    }
                },
                label = { Text("4-Digit PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                isError = error,
                supportingText = if (error) ({ Text("Incorrect PIN. Try again.") }) else null,
                modifier = Modifier.width(200.dp)
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    if (entered == expectedPin) onUnlocked() else {
                        error = true
                        entered = ""
                    }
                },
                enabled = entered.length == 4,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Unlock")
            }
        }
    }
}

@Composable
fun PinConfirmDialog(
    expectedPin: String,
    actionTitle: String,
    onDismiss: () -> Unit,
    onVerified: () -> Unit
) {
    var entered by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldPrimary) },
        title = { Text("PIN Required") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter your 4-digit shop PIN to $actionTitle.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = entered,
                    onValueChange = { raw ->
                        entered = raw.filter { it.isDigit() }.take(4)
                        isError = false
                    },
                    label = { Text("4-Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = isError,
                    supportingText = if (isError) ({ Text("Incorrect PIN") }) else null
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (entered == expectedPin) onVerified() else isError = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
