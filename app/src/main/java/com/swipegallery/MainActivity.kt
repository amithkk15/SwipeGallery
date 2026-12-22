package com.swipegallery

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import coil.decode.VideoFrameDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
                    primary = Color(0xFF9BE7B0),
                    background = Color(0xFF101410),
                    surface = Color(0xFF1A211C)
                )
            ) { SwipeGalleryScreen() }
        }
    }

    @Composable
    private fun SwipeGalleryScreen() {
        var media by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
        var currentIndex by remember { mutableIntStateOf(0) }
        var albumFilter by remember { mutableStateOf("All media") }
        var status by remember { mutableStateOf("Allow access to your photos and videos to begin.") }
        var lastReviewed by remember { mutableStateOf<String?>(null) }
        var dragX by remember { mutableFloatStateOf(0f) }
        var dragY by remember { mutableFloatStateOf(0f) }
        val scope = rememberCoroutineScope()

        val permissions = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

        suspend fun refresh() {
            media = withContext(Dispatchers.IO) { repository.loadAllMedia() }
            currentIndex = 0
        }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { grants ->
            if (grants.values.any { it }) {
                status = "Media access granted."
                scope.launch { refresh() }
            } else status = "Allow photo/video access in Android settings to review your media."
        }

        val deleteLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            if (result.resultCode == RESULT_OK) {
                status = "Item deleted from shared phone storage."
                lastReviewed = null
                scope.launch { refresh() }
            } else status = "Delete cancelled — your file was kept."
        }

        val filtered = remember(media, albumFilter) {
            if (albumFilter == "All media") media else media.filter { it.album == albumFilter }
        }
        val visible = filtered.filterNot { reviewStore.isReviewed(it.key) }
        val item = visible.getOrNull(currentIndex)

        LaunchedEffect(Unit) {
            val imageGranted = ContextCompat.checkSelfPermission(
                this@MainActivity, Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
            val videoGranted = ContextCompat.checkSelfPermission(
                this@MainActivity, Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            val selectedGranted = Build.VERSION.SDK_INT >= 34 &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED
            val legacyReadGranted = Build.VERSION.SDK_INT < 33 &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity, Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            val legacyWriteGranted = Build.VERSION.SDK_INT > 28 ||
                ContextCompat.checkSelfPermission(
                    this@MainActivity, Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            val legacyGranted = legacyReadGranted && legacyWriteGranted
            if (imageGranted || videoGranted || selectedGranted || legacyGranted) refresh()
            else permissionLauncher.launch(permissions)
        }

        fun markAndAdvance(target: MediaItem) {
            reviewStore.markReviewed(target.key)
            lastReviewed = target.key
            status = "Kept safely — original file remains in your gallery."
            currentIndex = 0
        }

        fun share(target: MediaItem) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = target.mimeType ?: if (target.isVideo) "video/*" else "image/*"
                putExtra(Intent.EXTRA_STREAM, target.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share media"))
        }

        fun delete(target: MediaItem) {
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    val request = MediaStore.createDeleteRequest(contentResolver, listOf(target.uri))
                    deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } else {
                    val deleted = contentResolver.delete(target.uri, null, null)
                    status = if (deleted > 0) "Item deleted." else "Item was not deleted."
                    scope.launch { refresh() }
                }
            } catch (e: RecoverableSecurityException) {
                deleteLauncher.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
            } catch (e: Exception) {
                status = "Couldn't delete item: ${e.message ?: "permission required"}"
            }
        }

        Column(
            Modifier.fillMaxSize().background(Color(0xFF101410)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SwipeGallery", style = MaterialTheme.typography.headlineMedium)
                    Text("Your gallery companion", color = Color.LightGray)
                }
                IconButton(onClick = {
                    lastReviewed?.let { key ->
                        reviewStore.unmarkReviewed(key)
                        lastReviewed = null
                        currentIndex = 0
                        status = "Last keep action undone."
                    }
                }, enabled = lastReviewed != null) {
                    Icon(Icons.Default.Undo, contentDescription = "Undo keep")
                }
                IconButton(onClick = { scope.launch { refresh() } }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh gallery")
                }
            }

            Spacer(Modifier.height(12.dp))
            val albums = listOf("All media") + media.map { it.album }.distinct().sorted()
            var expanded by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { expanded = true }) {
                    Icon(Icons.Default.Folder, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(albumFilter)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    albums.forEach { album ->
                        DropdownMenuItem(text = { Text(album) }, onClick = {
                            albumFilter = album
                            currentIndex = 0
                            expanded = false
                        })
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("${visible.size} items left to review", color = Color(0xFF9BE7B0))
            Spacer(Modifier.height(12.dp))

            if (item != null) {
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f).pointerInput(item.key) {
                        detectDragGestures(
                            onDragEnd = {
                                when {
                                    dragX < -100f -> delete(item)
                                    dragX > 100f -> markAndAdvance(item)
                                    dragY < -100f -> share(item)
                                }
                                dragX = 0f
                                dragY = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragX += amount.x
                                dragY += amount.y
                            }
                        )
                    },
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Box(Modifier.fillMaxSize()) {
                        val request = remember(item.key) {
                            ImageRequest.Builder(this@MainActivity)
                                .data(item.uri)
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            imageLoader = mediaLoader,
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        Surface(
                            Modifier.align(Alignment.TopStart).padding(12.dp),
                            color = Color(0xCC101410), shape = RoundedCornerShape(50)
                        ) {
                            Text(item.kindLabel, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = Color(0xFF9BE7B0), style = MaterialTheme.typography.labelMedium)
                        }
                        Surface(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                            color = Color(0xCC101410)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(item.name, maxLines = 1)
                                Text(item.relativePath, color = Color.LightGray,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    FilledTonalButton(onClick = { delete(item) }) {
                        Icon(Icons.Default.Delete, contentDescription = null); Text(" Delete")
                    }
                    FilledTonalButton(onClick = { markAndAdvance(item) }) {
                        Icon(Icons.Default.Folder, contentDescription = null); Text(" Keep")
                    }
                    FilledTonalButton(onClick = { share(item) }) {
                        Icon(Icons.Default.Share, contentDescription = null); Text(" Share")
                    }
                }
                Text("Swipe left: delete  •  Right: keep  •  Up: share",
                    color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            } else {
                Spacer(Modifier.weight(1f))
                Text(if (media.isEmpty()) "No media found" else "You're all caught up! 🎉",
                    style = MaterialTheme.typography.headlineSmall)
                Text(status, color = Color.LightGray)
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = { scope.launch { refresh() } }) { Text("Refresh gallery") }
            }

            Spacer(Modifier.height(8.dp))
            Text(status, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            Text("Keep never moves or deletes your originals. Samsung Gallery stays your main app.",
                color = Color(0xFF9BE7B0), style = MaterialTheme.typography.labelSmall)
        }
    }
}
