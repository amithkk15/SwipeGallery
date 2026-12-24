package com.swipegallery

import android.Manifest
import android.content.Intent
import android.content.ContentValues
import android.net.Uri
import android.provider.Settings
import androidx.media3.common.MediaItem as PlayerMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.DisposableEffect
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val Ink = Color(0xFF080B0A)
private val Panel = Color(0xFF151B18)
private val Panel2 = Color(0xFF202923)
private val Mint = Color(0xFF9BE7B0)
private val Red = Color(0xFFFF6470)
private val Yellow = Color(0xFFFFD166)
private val Green = Color(0xFF65D69A)

class MainActivity : ComponentActivity() {
    private lateinit var repository: MediaRepository
    private lateinit var reviewStore: ReviewStore
    private lateinit var mediaLoader: ImageLoader

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = MediaRepository(this)
        reviewStore = ReviewStore(this)
        mediaLoader = ImageLoader.Builder(this).components {
            if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory())
            else add(GifDecoder.Factory())
            add(VideoFrameDecoder.Factory())
        }.build()

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Mint, background = Ink, surface = Panel,
                    onBackground = Color.White, onSurface = Color.White
                )
            ) { SwipeGalleryApp() }
        }
    }

    @Composable
    private fun SwipeGalleryApp() {
        var allMedia by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
        var trashMedia by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
        var tab by remember { mutableStateOf("Review") }
        var album by remember { mutableStateOf("All albums") }
        var status by remember { mutableStateOf("Your originals stay in Samsung Gallery.") }
        var lastKept by remember { mutableStateOf<String?>(null) }
        var currentIndex by remember { mutableIntStateOf(0) }
        var permissionReady by remember { mutableStateOf(false) }
        var albumMenu by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current

        val permissions = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        suspend fun refresh() {
            val pair = withContext(Dispatchers.IO) {
                repository.loadAllMedia(false) to repository.loadAllMedia(true)
            }
            allMedia = pair.first
            trashMedia = pair.second
            currentIndex = 0
        }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            permissionReady = result.values.any { it }
            if (permissionReady) scope.launch { refresh() }
            else status = "Media permission is needed to show your gallery."
        }

        val mediaActionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            status = if (result.resultCode == RESULT_OK) {
                "Gallery updated."
            } else {
                "No changes made. Your media is still safe."
            }
            scope.launch { refresh() }
        }

        LaunchedEffect(Unit) {
            val hasAnyRead = permissions.any {
                ContextCompat.checkSelfPermission(this@MainActivity, it) == PackageManager.PERMISSION_GRANTED
            }
            if (hasAnyRead) {
                permissionReady = true
                refresh()
            } else permissionLauncher.launch(permissions)
        }

        val albums = remember(allMedia) {
            listOf("All albums") + allMedia.map { it.album }.distinct().sorted()
        }
        val filtered = remember(allMedia, album) {
            if (album == "All albums") allMedia else allMedia.filter { it.album == album }
        }
        val pending = filtered.filterNot { reviewStore.isReviewed(it.key) }
        val item = pending.getOrNull(currentIndex)

        fun keep(target: MediaItem) {
            reviewStore.markReviewed(target.key)
            lastKept = target.key
            currentIndex = 0
            status = "Kept — original remains exactly where it was."
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }

        fun share(target: MediaItem) {
            runCatching {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = target.mimeType ?: if (target.isVideo) "video/*" else "image/*"
                    putExtra(Intent.EXTRA_STREAM, target.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(send, "Share media"))
                status = "Choose an app to share this original file."
            }.onFailure { status = "Couldn't open sharing: ${it.message}" }
        }

        fun trash(target: MediaItem) {
            if (Build.VERSION.SDK_INT >= 31 && MediaStore.canManageMedia(this@MainActivity)) {
                runCatching {
                    val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }
                    contentResolver.update(target.uri, values, null, null)
                    status = "Moved to your shared Gallery Recycle Bin."
                    scope.launch { refresh() }
                }.onFailure { status = "Couldn't move item to Gallery trash: ${it.message}" }
            } else if (Build.VERSION.SDK_INT >= 31) {
                status = "Enable Manage media once in Android settings to avoid repeated trash confirmations."
                runCatching {
                    startActivity(Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA).setData(Uri.parse("package:$packageName")))
                }.onFailure { status = "Open Settings → Apps → Special app access → Manage media for SwipeGallery." }
            } else if (Build.VERSION.SDK_INT >= 30) {
                runCatching {
                    val request = MediaStore.createTrashRequest(contentResolver, listOf(target.uri), true)
                    mediaActionLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                }.onFailure { status = "Couldn't move item to Gallery trash: ${it.message}" }
            } else status = "Shared Gallery Recycle Bin requires Android 11 or newer. No file was deleted."
        }

        fun restore(target: MediaItem) {
            if (Build.VERSION.SDK_INT >= 31 && MediaStore.canManageMedia(this@MainActivity)) {
                runCatching {
                    val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 0) }
                    contentResolver.update(target.uri, values, null, null)
                    status = "Restored to its original Gallery location."
                    scope.launch { refresh() }
                }.onFailure { status = "Couldn't restore item: ${it.message}" }
            } else if (Build.VERSION.SDK_INT >= 31) {
                status = "Enable Manage media in Android settings, then tap Restore again."
                runCatching { startActivity(Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA).setData(Uri.parse("package:$packageName"))) }
            } else if (Build.VERSION.SDK_INT >= 30) {
                runCatching {
                    val request = MediaStore.createTrashRequest(contentResolver, listOf(target.uri), false)
                    mediaActionLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                }.onFailure { status = "Couldn't restore item: ${it.message}" }
            } else status = "Restore from shared trash is not supported on this Android version."
        }

        Column(
            Modifier.fillMaxSize().background(Ink).padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SWIPEGALLERY", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text(
                        when (tab) { "Albums" -> "Your albums"; "Recycle Bin" -> "Recently deleted"; else -> "One swipe at a time." },
                        fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White
                    )
                }
                IconButton(onClick = { scope.launch { refresh() } }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Mint)
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NavPill("Review", tab == "Review", Modifier.weight(1f)) { tab = "Review"; currentIndex = 0 }
                NavPill("Albums", tab == "Albums", Modifier.weight(1f)) { tab = "Albums" }
                NavPill("Recycle Bin", tab == "Recycle Bin", Modifier.weight(1f)) { tab = "Recycle Bin" }
            }
            Spacer(Modifier.height(14.dp))

            when (tab) {
                "Review" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${pending.size} to review", color = Mint, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Box {
                            OutlinedButton(onClick = { albumMenu = true }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)) {
                                Icon(Icons.Default.FolderOpen, null, tint = Mint)
                                Spacer(Modifier.width(6.dp))
                                Text(album, maxLines = 1)
                                Icon(Icons.Default.ExpandMore, null)
                            }
                            DropdownMenu(expanded = albumMenu, onDismissRequest = { albumMenu = false }) {
                                albums.forEach { name ->
                                    DropdownMenuItem(text = { Text(name) }, onClick = {
                                        album = name; currentIndex = 0; albumMenu = false
                                    })
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (item != null) {
                        val dragX = remember(item.key) { Animatable(0f) }
                        val dragY = remember(item.key) { Animatable(0f) }
                        val rotation = (dragX.value / 28f).coerceIn(-16f, 16f)
                        val dominant = if (abs(dragX.value) > abs(dragY.value)) dragX.value else -dragY.value
                        val horizontalGesture = abs(dragX.value) >= abs(dragY.value) * 1.35f
                        val verticalGesture = abs(dragY.value) >= abs(dragX.value) * 1.35f
                        val overlayColor = when {
                            dragX.value < -65f && horizontalGesture -> Red
                            dragX.value > 65f && horizontalGesture -> Green
                            dragY.value < -65f && verticalGesture -> Yellow
                            else -> Color.Transparent
                        }
                        val stamp = when {
                            dragX.value < -65f && horizontalGesture -> "DELETE"
                            dragX.value > 65f && horizontalGesture -> "KEEP"
                            dragY.value < -65f && verticalGesture -> "SHARE"
                            else -> ""
                        }

                        Card(
                            Modifier.fillMaxWidth().weight(1f)
                                .graphicsLayer {
                                    translationX = dragX.value
                                    translationY = dragY.value
                                    rotationZ = rotation
                                    val intensity = (abs(dominant) / 900f).coerceIn(0f, 0.07f)
                                    scaleX = 1f - intensity
                                    scaleY = 1f - intensity
                                }
                                .pointerInput(item.key) {
                                    var x = 0f
                                    var y = 0f
                                    var activeZone: String? = null
                                    fun zoneFor(dx: Float, dy: Float, threshold: Float): String? = when {
                                        dx <= -threshold && abs(dx) >= abs(dy) * 1.35f -> "DELETE"
                                        dx >= threshold && abs(dx) >= abs(dy) * 1.35f -> "KEEP"
                                        dy <= -threshold && abs(dy) >= abs(dx) * 1.35f -> "SHARE"
                                        else -> null
                                    }
                                    detectDragGestures(
                                        onDrag = { change, amount ->
                                            change.consume()
                                            x += amount.x; y += amount.y
                                            scope.launch { dragX.snapTo(x) }
                                            scope.launch { dragY.snapTo(y) }
                                            val nextZone = zoneFor(x, y, size.width * 0.18f)
                                            if (nextZone != activeZone && nextZone != null) {
                                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                            }
                                            if (nextZone == null && activeZone != null) {
                                                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdDeactivate)
                                            }
                                            activeZone = nextZone
                                        },
                                        onDragEnd = {
                                            val dx = x; val dy = y
                                            scope.launch {
                                                when (zoneFor(dx, dy, size.width * 0.22f)) {
                                                    "DELETE" -> trash(item)
                                                    "KEEP" -> keep(item)
                                                    "SHARE" -> share(item)
                                                }
                                                dragX.animateTo(0f, spring()); dragY.animateTo(0f, spring())
                                            }
                                        },
                                        onDragCancel = {
                                            scope.launch { dragX.animateTo(0f); dragY.animateTo(0f) }
                                        }
                                    )
                                },
                            shape = RoundedCornerShape(30.dp),
                            colors = CardDefaults.cardColors(containerColor = Panel)
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                if (item.isVideo) {
                                    VideoPreview(item.uri)
                                } else {
                                    AsyncImage(
                                        model = ImageRequest.Builder(this@MainActivity).data(item.uri).crossfade(true).build(),
                                        imageLoader = mediaLoader,
                                        contentDescription = item.name,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                                Box(Modifier.align(Alignment.TopStart).padding(14.dp).clip(CircleShape).background(Panel2).padding(horizontal = 13.dp, vertical = 7.dp)) {
                                    Text(item.kindLabel, color = Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                if (stamp.isNotEmpty()) {
                                    Surface(
                                        modifier = Modifier.align(Alignment.Center),
                                        color = overlayColor.copy(alpha = 0.94f),
                                        shape = RoundedCornerShape(18.dp),
                                        shadowElevation = 12.dp
                                    ) {
                                        Row(Modifier.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = when (stamp) { "DELETE" -> Icons.Default.Delete; "KEEP" -> Icons.Default.CheckCircle; else -> Icons.Default.Share },
                                                contentDescription = null, tint = Ink, modifier = Modifier.size(30.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(stamp, color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                                        }
                                    }
                                }
                                Column(
                                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                        .background(Color(0xDD080B0A)).padding(16.dp)
                                ) {
                                    Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(item.relativePath.ifBlank { item.album }, color = Color.LightGray, fontSize = 12.sp)
                                }
                                if (overlayColor != Color.Transparent) {
                                    Box(Modifier.fillMaxSize().background(overlayColor.copy(alpha = 0.10f)))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ActionButton("Delete", Red, Icons.Default.Delete) { trash(item) }
                            ActionButton("Keep", Green, Icons.Default.Check) { keep(item) }
                            ActionButton("Share", Yellow, Icons.Default.Share) { share(item) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("← Delete     → Keep     ↑ Share", Modifier.fillMaxWidth(), color = Color.LightGray, fontSize = 12.sp)
                    } else {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.CheckCircle, null, tint = Mint, modifier = Modifier.size(54.dp))
                                Spacer(Modifier.height(12.dp))
                                Text(if (allMedia.isEmpty()) "No media found" else "You're all caught up!", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text(status, color = Color.LightGray)
                                Spacer(Modifier.height(14.dp))
                                OutlinedButton(onClick = { scope.launch { refresh() } }) { Text("Refresh") }
                            }
                        }
                    }
                }
                "Albums" -> {
                    if (albums.size <= 1) EmptyPanel("No albums found yet.")
                    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        albums.drop(1).forEach { name ->
                            Surface(
                                onClick = { album = name; tab = "Review"; currentIndex = 0 },
                                color = Panel, shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Folder, null, tint = Mint)
                                    Spacer(Modifier.width(12.dp))
                                    Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    Text("${allMedia.count { it.album == name }}", color = Mint)
                                    Icon(Icons.Default.ChevronRight, null, tint = Color.Gray)
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (Build.VERSION.SDK_INT < 30) {
                        EmptyPanel("Android 11 or newer is required to view the shared Gallery Recycle Bin.")
                    } else if (trashMedia.isEmpty()) {
                        EmptyPanel("Nothing in your shared Recycle Bin.")
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            trashMedia.forEach { deleted ->
                                Surface(color = Panel, shape = RoundedCornerShape(18.dp)) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(
                                            model = deleted.uri, imageLoader = mediaLoader,
                                            contentDescription = deleted.name,
                                            modifier = Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(deleted.name, maxLines = 1, fontWeight = FontWeight.SemiBold)
                                            Text(deleted.album, color = Color.Gray, fontSize = 11.sp)
                                        }
                                        TextButton(onClick = { restore(deleted) }) { Text("Restore", color = Mint) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(status, color = Color.Gray, fontSize = 11.sp, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            Text("Your originals stay in shared phone storage. Keep never moves or copies files.", color = Mint, fontSize = 10.sp)
        }
    }


    @Composable
    private fun VideoPreview(uri: Uri) {
        val context = this@MainActivity
        val player = remember(uri) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(PlayerMediaItem.fromUri(uri))
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                prepare()
                playWhenReady = true
            }
        }
        DisposableEffect(player) { onDispose { player.release() } }
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply {
                useController = false
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                this.player = player
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            } },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
    }

    @Composable
    private fun NavPill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
        Surface(onClick = onClick, modifier = modifier, color = if (selected) Panel2 else Panel, shape = RoundedCornerShape(14.dp)) {
            Text(label, Modifier.padding(vertical = 12.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = if (selected) Mint else Color.LightGray, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    @Composable
    private fun ActionButton(label: String, tint: Color, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
        FilledTonalButton(onClick = onClick, colors = ButtonDefaults.filledTonalButtonColors(containerColor = tint.copy(alpha = 0.16f), contentColor = tint)) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(5.dp))
            Text(label)
        }
    }

    @Composable
    private fun EmptyPanel(message: String) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
            Text(message, color = Color.LightGray)
        }
    }
}
