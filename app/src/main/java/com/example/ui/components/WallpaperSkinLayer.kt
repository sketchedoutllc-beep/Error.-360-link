package com.example.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.WallpaperSkin
import com.example.model.WallpaperSkinCatalog
import com.example.model.WallpaperSkinSettings
import com.example.model.WallpaperSkinType
import com.example.ui.theme.AcidLime
import com.example.ui.theme.BluetoothCyan
import com.example.ui.theme.ChassisDark
import com.example.ui.theme.ChassisElevated
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TitaniumBorder
import com.example.ui.theme.XboxEmerald
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WallpaperSkinBackdrop(
    skinSettings: WallpaperSkinSettings,
    modifier: Modifier = Modifier,
    skinOverride: WallpaperSkin? = null,
    isThumbnail: Boolean = false
) {
    val activeSkin = skinOverride ?: WallpaperSkinCatalog.findById(skinSettings.skinId)
    val dimAlpha = if (isThumbnail) {
        (skinSettings.wallpaperDim * 0.45f).coerceIn(0.08f, 0.35f)
    } else {
        skinSettings.wallpaperDim.coerceIn(0.10f, 0.80f)
    }

    Box(modifier = modifier.background(ObsidianBg)) {
        when (activeSkin.type) {
            WallpaperSkinType.GRADIENT -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(ObsidianBg, ObsidianSurface, ObsidianBg)
                            )
                        )
                )
            }

            WallpaperSkinType.DRAWABLE -> {
                val resId = drawableResForSkin(activeSkin.id)
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = "${activeSkin.name} wallpaper skin",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            WallpaperSkinType.LIVE_RING_OF_LIGHT -> {
                LiveRingOfLightWallpaper(
                    isThumbnail = isThumbnail,
                    modifier = Modifier.fillMaxSize()
                )
            }

            WallpaperSkinType.CUSTOM_PHOTO -> {
                val customBitmap by produceState<ImageBitmap?>(
                    initialValue = null,
                    skinSettings.customPhotoPath,
                    skinSettings.customPhotoUpdatedAtMs,
                    isThumbnail
                ) {
                    val path = skinSettings.customPhotoPath
                    value = if (path.isNullOrBlank()) {
                        null
                    } else {
                        withContext(Dispatchers.IO) {
                            decodeBitmapSafely(path, targetMaxPx = if (isThumbnail) 320 else 1600)
                        }
                    }
                }
                if (customBitmap != null) {
                    Image(
                        bitmap = customBitmap!!,
                        contentDescription = "Custom gallery wallpaper skin",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF0A1D29),
                                        ObsidianSurface,
                                        Color(0xFF102516)
                                    )
                                )
                            )
                    )
                }
            }
        }

        // Protective contrast scrim for buttons & telemetry readability
        if (activeSkin.type != WallpaperSkinType.GRADIENT) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }
    }
}

@Composable
private fun LiveRingOfLightWallpaper(
    isThumbnail: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ring_skin")
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
        label = "ring_pulse"
    )

    Canvas(modifier = modifier.background(ObsidianBg)) {
        val center = Offset(size.width / 2f, size.height * 0.48f)
        val maxR = size.maxDimension * 0.65f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    XboxEmerald.copy(alpha = 0.34f * pulse),
                    AcidLime.copy(alpha = 0.14f * pulse),
                    BluetoothCyan.copy(alpha = 0.06f),
                    ObsidianBg
                ),
                center = center,
                radius = maxR
            ),
            radius = maxR,
            center = center
        )

        val ringR = size.minDimension * if (isThumbnail) 0.34f else 0.38f
        val strokeW = if (isThumbnail) 2.dp.toPx() else 4.dp.toPx()
        val gapTopLeft = Offset(center.x - ringR, center.y - ringR)
        val arcSize = androidx.compose.ui.geometry.Size(ringR * 2f, ringR * 2f)

        listOf(192f, 282f, 12f, 102f).forEachIndexed { idx, startAngle ->
            drawArc(
                color = (if (idx == 0) AcidLime else XboxEmerald).copy(alpha = 0.45f * pulse),
                startAngle = startAngle,
                sweepAngle = 66f,
                useCenter = false,
                topLeft = gapTopLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun WallpaperSkinsSectionCard(
    skinSettings: WallpaperSkinSettings,
    onSelectSkin: (String) -> Unit,
    onPickCustomPhotoUri: (Uri) -> Unit,
    onClearCustomPhoto: () -> Unit,
    onUpdateWallpaperDim: (Float) -> Unit,
    onUpdateChassisOpacity: (Float) -> Unit,
    onSetWallpaperAppWide: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickCustomPhotoUri(uri)
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, TitaniumBorder),
        colors = CardDefaults.cardColors(containerColor = ChassisDark),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = ChassisElevated,
                        shape = CircleShape,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                tint = AcidLime,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.wallpaper_skins_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.wallpaper_skins_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(WallpaperSkinCatalog.BuiltInSkins, key = { it.id }) { skin ->
                    WallpaperSkinThumbnailTile(
                        skin = skin,
                        skinSettings = skinSettings,
                        selected = skinSettings.skinId == skin.id,
                        onClick = {
                            if (skin.type == WallpaperSkinType.CUSTOM_PHOTO && skinSettings.customPhotoPath.isNullOrBlank()) {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } else {
                                onSelectSkin(skin.id)
                            }
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("wallpaper_pick_gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = BluetoothCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.wallpaper_pick_photo), color = BluetoothCyan)
                }

                if (!skinSettings.customPhotoPath.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onClearCustomPhoto,
                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("wallpaper_clear_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.wallpaper_clear_photo),
                            tint = CrimsonAlert,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Chassis Glass Opacity Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Controller Chassis Glass Opacity",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${(skinSettings.chassisOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = AcidLime
                    )
                }
                Slider(
                    value = skinSettings.chassisOpacity,
                    onValueChange = onUpdateChassisOpacity,
                    valueRange = 0.35f..0.94f,
                    colors = SliderDefaults.colors(
                        thumbColor = AcidLime,
                        activeTrackColor = AcidLime
                    ),
                    modifier = Modifier.testTag("slider_chassis_opacity")
                )
            }

            // Background Dim Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Wallpaper Contrast Dim",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${(skinSettings.wallpaperDim * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = BluetoothCyan
                    )
                }
                Slider(
                    value = skinSettings.wallpaperDim,
                    onValueChange = onUpdateWallpaperDim,
                    valueRange = 0.10f..0.80f,
                    colors = SliderDefaults.colors(
                        thumbColor = BluetoothCyan,
                        activeTrackColor = BluetoothCyan
                    ),
                    modifier = Modifier.testTag("slider_wallpaper_dim")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Apply Skin Across All Tabs",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Show active wallpaper behind Profiles, BT & USB, Monitor, and Online screens",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Switch(
                    checked = skinSettings.applyAppWide,
                    onCheckedChange = onSetWallpaperAppWide,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = AcidLime
                    ),
                    modifier = Modifier.testTag("switch_wallpaper_app_wide")
                )
            }
        }
    }
}

@Composable
fun WallpaperSkinPickerDialog(
    skinSettings: WallpaperSkinSettings,
    onDismiss: () -> Unit,
    onSelectSkin: (String) -> Unit,
    onPickCustomPhotoUri: (Uri) -> Unit,
    onClearCustomPhoto: () -> Unit,
    onUpdateWallpaperDim: (Float) -> Unit,
    onUpdateChassisOpacity: (Float) -> Unit,
    onSetWallpaperAppWide: (Boolean) -> Unit
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickCustomPhotoUri(uri)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ChassisDark,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wallpaper,
                    contentDescription = null,
                    tint = AcidLime
                )
                Text(stringResource(R.string.wallpaper_skins_title))
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Tap a skin for live preview behind the Xbox 360 deck or import your own photo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(WallpaperSkinCatalog.BuiltInSkins, key = { it.id }) { skin ->
                        WallpaperSkinThumbnailTile(
                            skin = skin,
                            skinSettings = skinSettings,
                            selected = skinSettings.skinId == skin.id,
                            onClick = {
                                if (skin.type == WallpaperSkinType.CUSTOM_PHOTO && skinSettings.customPhotoPath.isNullOrBlank()) {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                } else {
                                    onSelectSkin(skin.id)
                                }
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, BluetoothCyan.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dialog_wallpaper_pick_gallery")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            tint = BluetoothCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery Photo", color = BluetoothCyan)
                    }
                    if (!skinSettings.customPhotoPath.isNullOrBlank()) {
                        TextButton(
                            onClick = onClearCustomPhoto,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dialog_wallpaper_clear_photo")
                        ) {
                            Text("Reset", color = CrimsonAlert)
                        }
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Deck Opacity", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        Text("${(skinSettings.chassisOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = AcidLime)
                    }
                    Slider(
                        value = skinSettings.chassisOpacity,
                        onValueChange = onUpdateChassisOpacity,
                        valueRange = 0.35f..0.94f,
                        colors = SliderDefaults.colors(thumbColor = AcidLime, activeTrackColor = AcidLime)
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Contrast Dim", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        Text("${(skinSettings.wallpaperDim * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = BluetoothCyan)
                    }
                    Slider(
                        value = skinSettings.wallpaperDim,
                        onValueChange = onUpdateWallpaperDim,
                        valueRange = 0.10f..0.80f,
                        colors = SliderDefaults.colors(thumbColor = BluetoothCyan, activeTrackColor = BluetoothCyan)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Apply Across All Tabs", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Switch(
                        checked = skinSettings.applyAppWide,
                        onCheckedChange = onSetWallpaperAppWide,
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = AcidLime)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = AcidLime, contentColor = ObsidianBg),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dialog_wallpaper_done_button")
            ) {
                Text("Done", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun WallpaperSkinThumbnailTile(
    skin: WallpaperSkin,
    skinSettings: WallpaperSkinSettings,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = Color(skin.accentHex)
    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) AcidLime else TitaniumBorder
        ),
        color = ObsidianSurface,
        modifier = Modifier
            .width(106.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("wallpaper_skin_tile_${skin.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
            ) {
                WallpaperSkinBackdrop(
                    skinSettings = skinSettings,
                    skinOverride = skin,
                    isThumbnail = true,
                    modifier = Modifier.fillMaxSize()
                )
                if (skin.type == WallpaperSkinType.CUSTOM_PHOTO && skinSettings.customPhotoPath.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = BluetoothCyan,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(26.dp)
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected skin",
                        tint = AcidLime,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ChassisElevated)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = skin.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) AcidLime else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = skin.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun drawableResForSkin(skinId: String): Int {
    return when (skinId) {
        "emerald_nexus" -> R.drawable.img_skin_emerald_matrix
        "cyber_telemetry" -> R.drawable.img_skin_cyber_telemetry
        "forged_carbon" -> R.drawable.img_skin_forged_carbon
        else -> R.drawable.img_skin_emerald_matrix
    }
}

private fun decodeBitmapSafely(path: String, targetMaxPx: Int): ImageBitmap? {
    val file = File(path)
    if (!file.exists()) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxSide / sample > targetMaxPx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
    }.getOrNull()
}
