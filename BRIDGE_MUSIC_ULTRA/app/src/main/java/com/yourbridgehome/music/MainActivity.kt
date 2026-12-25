package com.yourbridgehome.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val Navy = Color(0xFF070B14)
private val Panel = Color(0xFF111B2B)
private val Panel2 = Color(0xFF1A2940)
private val Gold = Color(0xFFD9B66F)
private val Muted = Color(0xFF9AA8BC)
private data class Track(val uri: Uri, val title: String, val artist: String)

class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        setContent { BridgeMusic(player) }
    }
    override fun onDestroy() { player.release(); super.onDestroy() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BridgeMusic(player: ExoPlayer) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("bridge_music_library", 0) }
    val tracks = remember {
        mutableStateListOf<Track>().apply {
            prefs.getStringSet("uris", emptySet())?.forEach { raw ->
                val uri = Uri.parse(raw)
                add(Track(uri, uri.lastPathSegment?.substringAfterLast('/') ?: "Audio local", "Archivo guardado"))
            }
        }
    }
    var tab by remember { mutableStateOf("MÚSICA") }
    var current by remember { mutableStateOf("Selecciona una canción") }
    var playing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Tu biblioteca se conserva al cerrar la aplicación.") }
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) }

    fun save() { prefs.edit().putStringSet("uris", tracks.map { it.uri.toString() }.toSet()).apply() }
    fun add(uri: Uri, title: String, artist: String = "Archivo local") {
        if (tracks.none { it.uri == uri }) { tracks.add(Track(uri, title, artist)); save() }
    }
    fun play(index: Int) {
        if (tracks.isNotEmpty()) {
            val i = index.coerceIn(0, tracks.lastIndex)
            player.setMediaItems(tracks.map { MediaItem.fromUri(it.uri) }, i, 0L)
            player.prepare(); player.play(); current = tracks[i].title; tab = "MÚSICA"
        }
    }
    fun addToPlayer(index: Int) {
        if (index !in tracks.indices) return
        val track = tracks[index]
        val item = MediaItem.fromUri(track.uri)
        if (player.mediaItemCount == 0) {
            player.setMediaItem(item)
            player.prepare()
        } else {
            player.addMediaItem(item)
        }
        current = track.title
        status = "${track.title} añadida a la cola del reproductor."
    }
    fun scan() {
        if (!allowed) { status = "Autoriza el acceso a archivos de audio para escanear."; return }
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val found = mutableListOf<Track>()
        runCatching {
            context.contentResolver.query(collection,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST),
                "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                while (c.moveToNext()) {
                    val uri = Uri.withAppendedPath(collection, c.getLong(idCol).toString())
                    found.add(Track(uri, c.getString(titleCol) ?: "Canción local",
                        c.getString(artistCol)?.takeUnless { it == "<unknown>" } ?: "Artista desconocido"))
                }
            }
        }.onFailure { status = "Error al escanear: ${it.localizedMessage}" }
        val before = tracks.size
        found.forEach { add(it.uri, it.title, it.artist) }
        status = "${found.size} archivos encontrados · ${tracks.size - before} nuevos añadidos. Biblioteca guardada."
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        if (granted) scan() else status = "Permiso no concedido. Puedes añadir archivos manualmente."
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            add(uri, uri.lastPathSegment?.substringAfterLast('/') ?: "Archivo local")
        }
        if (uris.isNotEmpty()) status = "${uris.size} archivos añadidos y guardados en la biblioteca."
    }
    LaunchedEffect(player) { while (true) { playing = player.isPlaying; kotlinx.coroutines.delay(350) } }

    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Navy, surface = Panel)) {
        Scaffold(
            containerColor = Navy,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            Box(
                                Modifier.size(42.dp).background(Panel2, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.MusicNote, contentDescription = "YOUR BRIDGE HOME", tint = Gold, modifier = Modifier.size(25.dp))
                            }
                            Column {
                                Text("YOUR BRIDGE HOME", color = Gold, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.5.sp)
                                Text("BRIDGE MUSIC ULTRA", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp, letterSpacing = .5.sp)
                                Text("TU PUENTE AL SONIDO · REPRODUCTOR LOCAL", color = Muted, fontSize = 8.sp, letterSpacing = .35.sp)
                                Text("CREADO POR DAYNEL CAMINERO", color = Gold, fontSize = 8.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .45.sp)
                            }
                        }
                    },
                    actions = { IconButton(onClick = { if (allowed) scan() else permissionRequest.launch(permission) }) {
                        Icon(Icons.Default.Refresh, "Escanear biblioteca", tint = Gold)
                    } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    listOf("MÚSICA", "VÍDEO", "BIBLIOTECA", "PREMIUM").forEachIndexed { i, label ->
                        NavigationBarItem(selected = tab == label, onClick = { tab = label },
                            icon = { Icon(listOf(Icons.Default.MusicNote, Icons.Default.Movie, Icons.Default.LibraryMusic, Icons.Default.Star)[i], null) },
                            label = { Text(label.lowercase().replaceFirstChar { it.uppercase() }) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Gold, selectedTextColor = Gold, indicatorColor = Panel2))
                    }
                }
            }
        ) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).padding(18.dp)) {
                when (tab) {
                    "BIBLIOTECA" -> {
                        Text("MI BIBLIOTECA", color = Gold, fontSize = 21.sp, fontWeight = FontWeight.Black)
                        Text("${tracks.size} canciones y archivos guardados", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { if (allowed) scan() else permissionRequest.launch(permission) },
                                modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)) {
                                Icon(Icons.Default.Search, null); Spacer(Modifier.width(6.dp)); Text("Buscar local")
                            }
                            OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }, modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)) {
                                Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(6.dp)); Text("Añadir")
                            }
                        }
                        Text(status, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 10.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            itemsIndexed(tracks) { index, track ->
                                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp))
                                    .clickable { play(index) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(44.dp).background(Panel2, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Album, null, tint = Gold, modifier = Modifier.size(28.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                        Text(track.artist, color = Muted, fontSize = 11.sp)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        IconButton(onClick = { play(index) }) { Icon(Icons.Default.PlayCircle, null, tint = Gold) }
                                        TextButton(onClick = { addToPlayer(index) }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                                            Text("Añadir al reproductor", color = Gold, fontSize = 9.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "PREMIUM" -> {
                        Text("YOUR BRIDGE HOME", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text("BRIDGE PREMIUM", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.height(10.dp))
                        Text("Funciones online opcionales. No hay pagos ni suscripciones activados.", color = Muted)
                        listOf("Carátulas y datos ampliados", "Letras y búsqueda online", "Radio y fuentes musicales legales", "Sincronización opcional").forEach {
                            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, null, tint = Gold); Spacer(Modifier.width(12.dp)); Text(it, color = Color.White)
                            }
                        }
                        Text("Tu música local sigue siendo gratuita y funciona sin conexión.", color = Gold)
                    }
                    else -> {
                        Text(if (tab == "VÍDEO") "VIDEO PLAYER" else "MUSIC PLAYER", color = Gold, fontWeight = FontWeight.Black, fontSize = 21.sp)
                        Spacer(Modifier.height(16.dp))
                        if (tab == "VÍDEO") AndroidView(factory = { PlayerView(it).also { view -> view.setPlayer(player); view.useController = true } },
                            modifier = Modifier.fillMaxWidth().height(220.dp).background(Color.Black, RoundedCornerShape(18.dp)))
                        else Box(Modifier.fillMaxWidth().height(220.dp).background(Panel, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(150.dp).background(Panel2, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Album, null, tint = Gold, modifier = Modifier.size(105.dp))
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(current, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Reproducción local · biblioteca persistente", color = Muted, fontSize = 11.sp)
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { player.seekToPreviousMediaItem() }) { Icon(Icons.Default.SkipPrevious, null, tint = Gold, modifier = Modifier.size(30.dp)) }
                            IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() },
                                modifier = Modifier.size(66.dp).background(Gold, CircleShape)) {
                                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Navy, modifier = Modifier.size(38.dp))
                            }
                            IconButton(onClick = { player.seekToNextMediaItem() }) { Icon(Icons.Default.SkipNext, null, tint = Gold, modifier = Modifier.size(30.dp)) }
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { picker.launch(if (tab == "VÍDEO") arrayOf("video/*") else arrayOf("audio/*")) },
                            modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)) {
                            Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(8.dp))
                            Text(if (tab == "VÍDEO") "Elegir vídeos" else "Elegir música")
                        }
                        OutlinedButton(onClick = { tab = "BIBLIOTECA"; if (allowed) scan() else permissionRequest.launch(permission) },
                            modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold)) {
                            Icon(Icons.Default.LibraryMusic, null); Spacer(Modifier.width(8.dp)); Text("Escanear música del teléfono")
                        }
                    }
                }
            }
        }
    }
}