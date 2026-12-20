package app.inkpdf.ui

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.inkpdf.pdf.decodeUpright
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Photo(val id: Long, val uri: Uri, val album: String)

private fun canReadPhotos(context: Context): Boolean = when {
    Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager() -> true
    Build.VERSION.SDK_INT >= 33 ->
        context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
    else -> context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
}

/** Every JPEG, PNG and WebP picture on the phone, newest first. */
private fun loadPhotos(context: Context): List<Photo> {
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val found = ArrayList<Photo>()
    context.contentResolver.query(
        collection,
        arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.BUCKET_DISPLAY_NAME),
        "${MediaStore.Images.Media.MIME_TYPE} IN (?, ?, ?)",
        arrayOf("image/jpeg", "image/png", "image/webp"),
        "${MediaStore.Images.Media.DATE_ADDED} DESC",
    )?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        while (cursor.moveToNext()) {
            val id = cursor.getLong(idColumn)
            val album = cursor.getString(albumColumn)?.takeIf { it.isNotBlank() } ?: "Other"
            found.add(Photo(id, ContentUris.withAppendedId(collection, id), album))
        }
    }
    return found
}

/** Small pictures already made for the grid, so that scrolling back up is instant. */
private val thumbnails = object : LruCache<Long, ImageBitmap>(48 * 1024) {
    override fun sizeOf(key: Long, value: ImageBitmap): Int = value.width * value.height * 4 / 1024
}

@Composable
private fun rememberThumbnail(photo: Photo): State<ImageBitmap?> {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(thumbnails.get(photo.id), photo.id) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = if (Build.VERSION.SDK_INT >= 29) {
                        context.contentResolver.loadThumbnail(photo.uri, Size(360, 360), null)
                    } else {
                        decodeUpright({ context.contentResolver.openInputStream(photo.uri) }, 360)
                    }
                    bitmap?.asImageBitmap()?.also { thumbnails.put(photo.id, it) }
                }.getOrNull()
            }
        }
    }
}

/**
 * A grid of the phone's photos. Tap to tick them; the numbers show the order they will become pages.
 * [choose] gets the pictures in that order.
 */
@Composable
fun PhotoPicker(back: () -> Unit, elsewhere: () -> Unit, choose: (List<Uri>) -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(canReadPhotos(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it || canReadPhotos(context)
    }
    val loaded by produceState<List<Photo>?>(null, granted) {
        value = if (granted) withContext(Dispatchers.IO) { runCatching { loadPhotos(context) }.getOrDefault(emptyList()) } else null
    }
    val picked = remember { mutableStateListOf<Long>() }
    var album by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    BackHandler(onBack = back)

    val all = loaded.orEmpty()
    val shown = if (album == null) all else all.filter { it.album == album }
    val albums = remember(all) { all.map { it.album }.distinct().sorted() }
    val byId = remember(all) { all.associateBy { it.id } }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(InkIcons.Back, tr("Back", "رجوع")) }
            Text(
                tr("Select photos", "تحديد الصور"), Modifier.weight(1f),
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = elsewhere) { Text(tr("Other places", "أماكن أخرى")) }
            if (granted && shown.isNotEmpty()) {
                IconButton(onClick = {
                    if (shown.all { it.id in picked }) {
                        picked.removeAll(shown.map { it.id }.toSet())
                    } else {
                        shown.forEach { if (it.id !in picked) picked.add(it.id) }
                    }
                }) { Icon(InkIcons.Select, tr("Select all", "تحديد الكل")) }
            }
        }

        if (!granted) {
            Column(
                Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                Text(
                    tr(
                        "To show your photos here, JoyfulNotes needs permission to read them. It never uploads them; the only thing it ever asks the internet for is the newest app version, when you tap Check for updates.",
                        "لعرض صورك هنا يحتاج JoyfulNotes إلى إذن قراءتها. التطبيق لا يرفعها أبداً؛ وكل ما يطلبه من الإنترنت هو أحدث إصدار عند الضغط على البحث عن تحديث.",
                    ),
                    textAlign = TextAlign.Center,
                )
                Button(onClick = {
                    permission.launch(
                        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
                        else Manifest.permission.READ_EXTERNAL_STORAGE,
                    )
                }) { Text(tr("Allow", "سماح")) }
                TextButton(onClick = elsewhere) { Text(tr("Pick photos myself", "اختيار الصور يدوياً")) }
            }
            return@Column
        }

        if (loaded == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (shown.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    tr("No photos found here.", "لا توجد صور هنا."), textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                // About 110 dp a photo: three across on a phone, many more on a tablet.
                GridCells.Adaptive(110.dp), Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                items(shown, key = { it.id }) { photo ->
                    val order = picked.indexOf(photo.id)
                    val thumb by rememberThumbnail(photo)
                    Box(
                        Modifier.aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant).clickable {
                            if (order >= 0) picked.remove(photo.id) else picked.add(photo.id)
                        },
                    ) {
                        thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        if (order >= 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape).then(
                                if (order >= 0) Modifier.background(MaterialTheme.colorScheme.primary)
                                else Modifier.border(2.dp, Color.White, CircleShape),
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (order >= 0) {
                                Text("${order + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                TextButton(onClick = { menu = true }) {
                    Text(album ?: tr("All photos", "كل الصور"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(InkIcons.Down, null, Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("All photos", "كل الصور")) },
                        onClick = { album = null; menu = false },
                    )
                    albums.forEach { name ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = { album = name; menu = false },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { choose(picked.mapNotNull { byId[it]?.uri }) },
                enabled = picked.isNotEmpty(),
            ) { Text(tr("Import", "استيراد") + " (${picked.size})") }
        }
    }
}
