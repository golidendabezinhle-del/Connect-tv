package tv.plum.mediaextractor

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException

private val Black = Color(0xFF080808)
private val Panel = Color(0xFF171717)
private val White = Color(0xFFF7F7F7)
private val Muted = Color(0xFFAAAAAA)

data class VideoItem(val uri: Uri, val name: String)

class MainActivity : ComponentActivity() {
    private val videos = mutableStateListOf<VideoItem>()
    private var destination: Uri? = null
    private var status by mutableStateOf("Choose videos you are allowed to export.")
    private var movieBoxInstalled by mutableStateOf(false)

    private val pickVideos = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = displayName(uri) ?: "Selected video"
            if (videos.none { it.uri == uri }) videos.add(VideoItem(uri, name))
        }
        status = if (uris.isEmpty()) "No videos selected." else "${uris.size} item(s) added."
    }

    private val pickFolder = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            destination = uri
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            status = "Destination folder selected. Choose Copy selected."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        checkMovieBox()
        acceptIncoming(intent)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Black, surface = Panel, primary = White,
                onPrimary = Black, onBackground = White, onSurface = White
            )) {
                Screen(
                    items = videos,
                    status = status,
                    movieBoxInstalled = movieBoxInstalled,
                    onAdd = { pickVideos.launch(arrayOf("video/*")) },
                    onFolder = { pickFolder.launch(null) },
                    onCopy = { copySelected() },
                    onRemove = { videos.remove(it) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptIncoming(intent)
    }

    @Suppress("DEPRECATION")
    private fun checkMovieBox() {
        movieBoxInstalled = runCatching {
            packageManager.getInstalledApplications(0).any { app ->
                val label = packageManager.getApplicationLabel(app).toString()
                label.contains("moviebox", ignoreCase = true) ||
                    app.packageName.equals("com.community.oneroom", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun acceptIncoming(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        if (uri != null && videos.none { it.uri == uri }) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            videos.add(VideoItem(uri, displayName(uri) ?: "Shared video"))
            status = "Shared video received. Select a destination folder to copy it."
        }
    }

    private fun displayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    private fun copySelected() {
        val tree = destination
        if (tree == null) {
            status = "Choose a destination folder first."
            return
        }
        if (videos.isEmpty()) {
            status = "Add at least one video first."
            return
        }
        Thread {
            var copied = 0
            var failed = 0
            val root = androidx.documentfile.provider.DocumentFile.fromTreeUri(this, tree)
            if (root == null || !root.canWrite()) {
                runOnUiThread { status = "The selected folder is not writable. Choose another folder." }
                return@Thread
            }
            videos.toList().forEach { item ->
                try {
                    val safeName = item.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    val out = root.createFile("video/*", safeName)
                    if (out == null) throw IOException("Cannot create destination file")
                    contentResolver.openInputStream(item.uri).use { input ->
                        if (input == null) throw IOException("Source is unavailable")
                        contentResolver.openOutputStream(out.uri, "w").use { output ->
                            if (output == null) throw IOException("Destination is unavailable")
                            input.copyTo(output)
                        }
                    }
                    copied++
                } catch (_: Exception) { failed++ }
            }
            runOnUiThread { status = "Copy finished: $copied copied, $failed failed." }
        }.start()
    }
}

@Composable
private fun Screen(
    items: List<VideoItem>,
    status: String,
    movieBoxInstalled: Boolean,
    onAdd: () -> Unit,
    onFolder: () -> Unit,
    onCopy: () -> Unit,
    onRemove: (VideoItem) -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(Black).padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Text("P", fontSize = 48.sp, fontWeight = FontWeight.Black, color = White)
        Text("PLUM MEDIA EXTRACTOR", fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(22.dp))
        Text("YOUR MEDIA. YOUR STORAGE.", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(12.dp))
        Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("MOVIEBOX CONNECTION", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (movieBoxInstalled) "MovieBox detected on this device." else "MovieBox was not detected. You can still import shared videos.",
                    color = Muted, fontSize = 13.sp
                )
                Spacer(Modifier.height(6.dp))
                Text("Private or protected downloads may only be copied if MovieBox shares or exports them.", color = Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onAdd, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Black)) {
                Text("ADD VIDEOS")
            }
            OutlinedButton(onClick = onFolder, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = White)) {
                Text("CHOOSE FOLDER")
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SELECTED FILES", fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text("${items.size}", color = Muted)
        }
        Spacer(Modifier.height(8.dp))
        if (items.isEmpty()) {
            Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text("No videos added yet.\nUse Add Videos or share a video to PLUM Media Extractor.", color = Muted, modifier = Modifier.padding(16.dp), fontSize = 13.sp)
            }
        } else {
            LazyColumn(Modifier.weight(1f, fill = true), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.uri.toString() }) { item ->
                    Surface(color = Panel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.name, modifier = Modifier.weight(1f), fontSize = 13.sp, maxLines = 2)
                            Text("REMOVE", color = Muted, fontSize = 10.sp, modifier = Modifier.clickable { onRemove(item) }.padding(8.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onCopy, modifier = Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Black)) {
            Text("COPY SELECTED VIDEOS", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(status, color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Text("Only copy media you own or are authorised to export.", color = Muted, fontSize = 10.sp)
    }
}
