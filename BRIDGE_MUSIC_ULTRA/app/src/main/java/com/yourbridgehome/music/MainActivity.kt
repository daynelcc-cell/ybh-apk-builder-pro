package com.yourbridgehome.music

import android.Manifest
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.content.pm.PackageManager
import android.media.audiofx.Equalizer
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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private val Navy = Color(0xFF10131D)
private val Panel = Color(0xFF1B2130)
private val Panel2 = Color(0xFF283247)
private val Aqua = Color(0xFF00D9C0)
private val Muted = Color(0xFF9BA8BA)
private val Pink = Color(0xFFFF6B9D)
private data class Track(val uri: Uri, val title: String, val artist: String)

class MainActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val attachPlayer = object : Runnable {
        override fun run() {
            val sharedPlayer = BridgePlaybackService.instance?.player
            if (sharedPlayer != null) setContent { BridgeMusic(sharedPlayer) }
            else mainHandler.postDelayed(this, 100)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startService(Intent(this, BridgePlaybackService::class.java))
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Aqua, background = Navy)) {
            Box(Modifier.fillMaxSize().background(Navy), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Aqua)
            }
        } }
        mainHandler.post(attachPlayer)
    }
    override fun onDestroy() {
        mainHandler.removeCallbacks(attachPlayer)
        super.onDestroy()
    }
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
    val favorites = remember { mutableStateListOf<String>().apply { addAll(prefs.getStringSet("favorites", emptySet()) ?: emptySet()) } }
    val recents = remember {
        mutableStateListOf<String>().apply {
            runCatching { val a = JSONArray(prefs.getString("recents", "[]")); for (i in 0 until a.length()) add(a.getString(i)) }
        }
    }
    val playlists = remember {
        mutableStateMapOf<String, List<String>>().apply {
            runCatching {
                val o = JSONObject(prefs.getString("playlists", "{}"))
                o.keys().forEach { name -> val a = o.getJSONArray(name); put(name, (0 until a.length()).map { a.getString(it) }) }
            }
        }
    }
    var section by remember { mutableStateOf("Todas") }
    var selectedPlaylist by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var currentTitle by remember { mutableStateOf("Elige una canción") }
    var currentArtist by remember { mutableStateOf("YOUR BRIDGE HOME") }
    var status by remember { mutableStateOf("Tu música local permanece en el teléfono.") }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var volume by remember { mutableFloatStateOf(player.volume.coerceIn(0f, 1f)) }
    var showQueue by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }
    var timerMinutes by remember { mutableIntStateOf(15) }
    var timerDeadline by remember { mutableLongStateOf(0L) }
    var timerRemaining by remember { mutableLongStateOf(0L) }
    var shuffle by remember { mutableStateOf(false) }
    var repeatOne by remember { mutableStateOf(false) }
    var equalizer by remember { mutableStateOf<Equalizer?>(null) }
    var eqBandValues by remember { mutableStateOf<List<Float>>(emptyList()) }
    var tab by remember { mutableStateOf("MÚSICA") }
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) }

    fun saveLibrary() { prefs.edit().putStringSet("uris", tracks.map { it.uri.toString() }.toSet()).apply() }
    fun saveFavorites() { prefs.edit().putStringSet("favorites", favorites.toSet()).apply() }
    fun saveRecents() { val a = JSONArray(); recents.take(100).forEach { a.put(it) }; prefs.edit().putString("recents", a.toString()).apply() }
    fun savePlaylists() {
        val o = JSONObject()
        playlists.forEach { (name, uris) -> val a = JSONArray(); uris.forEach { a.put(it) }; o.put(name, a) }
        prefs.edit().putString("playlists", o.toString()).apply()
    }
    fun addTrack(uri: Uri, title: String, artist: String = "Archivo local") {
        if (tracks.none { it.uri == uri }) { tracks.add(Track(uri, title, artist)); saveLibrary() }
    }
    fun recent(uri: Uri) {
        val key = uri.toString()
        recents.remove(key); recents.add(0, key)
        while (recents.size > 100) recents.removeAt(recents.lastIndex)
        saveRecents()
    }
    fun playTrack(index: Int) {
        if (index !in tracks.indices) return
        val t = tracks[index]
        player.setMediaItems(tracks.map { item ->
            MediaItem.Builder().setUri(item.uri).setMediaMetadata(
                MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist).build()
            ).build()
        }, index, 0L)
        player.shuffleModeEnabled = shuffle
        player.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.prepare(); player.play()
        currentTitle = t.title; currentArtist = t.artist; recent(t.uri); tab = "MÚSICA"
    }
    fun enqueue(index: Int) {
        if (index !in tracks.indices) return
        val t = tracks[index]
        if (player.mediaItemCount == 0) { player.setMediaItem(MediaItem.Builder().setUri(t.uri).setMediaMetadata(
            MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist).build()
        ).build()); player.prepare() }
        else player.addMediaItem(MediaItem.Builder().setUri(t.uri).setMediaMetadata(
            MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist).build()
        ).build())
        currentTitle = t.title; currentArtist = t.artist; status = "Añadida a la cola: " + t.title
    }
    fun scanLibrary() {
        if (!allowed) { status = "Autoriza el acceso a audio para escanear."; return }
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        var count = 0
        runCatching {
            context.contentResolver.query(collection, arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST), null, null,
                MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                while (c.moveToNext()) {
                    val uri = Uri.withAppendedPath(collection, c.getLong(idCol).toString())
                    val title = c.getString(titleCol) ?: "Audio local"
                    val artist = c.getString(artistCol)?.takeUnless { it == "<unknown>" } ?: "Artista desconocido"
                    if (tracks.none { it.uri == uri }) { tracks.add(Track(uri, title, artist)); count++ }
                }
            }
            saveLibrary(); status = "Escaneo terminado: " + count + " archivos nuevos · " + tracks.size + " en biblioteca."
        }.onFailure { status = "Error al escanear: " + it.localizedMessage }
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        if (granted) scanLibrary() else status = "Permiso denegado. Puedes importar archivos manualmente."
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            addTrack(uri, uri.lastPathSegment?.substringAfterLast('/') ?: "Audio local")
        }
        if (uris.isNotEmpty()) status = uris.size.toString() + " archivos añadidos."
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val videoTitle = uri.lastPathSegment ?: "Vídeo local"
            player.setMediaItem(MediaItem.Builder().setUri(uri).setMediaMetadata(
                MediaMetadata.Builder().setTitle(videoTitle).build()
            ).build()); player.prepare(); player.play()
            currentTitle = videoTitle; tab = "VÍDEO"
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val uri = mediaItem?.localConfiguration?.uri ?: return
                tracks.firstOrNull { it.uri == uri }?.let { currentTitle = it.title; currentArtist = it.artist; recent(it.uri) }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); equalizer?.release(); equalizer = null }
    }
    LaunchedEffect(player) {
        while (true) { playing = player.isPlaying; position = player.currentPosition.coerceAtLeast(0L); duration = player.duration.takeIf { it > 0L } ?: 0L; volume = player.volume.coerceIn(0f, 1f); delay(400) }
    }
    LaunchedEffect(timerDeadline) {
        if (timerDeadline > 0L) {
            while (System.currentTimeMillis() < timerDeadline) { timerRemaining = (timerDeadline - System.currentTimeMillis()).coerceAtLeast(0L); delay(500) }
            player.pause(); timerDeadline = 0L; timerRemaining = 0L; status = "Temporizador: reproducción detenida."
        }
    }
    val filteredTracks = tracks.filter { t ->
        val key = t.uri.toString()
        val matchSearch = search.isBlank() || t.title.contains(search, true) || t.artist.contains(search, true)
        val matchSection = when (section) {
            "Favoritos" -> favorites.contains(key)
            "Recientes" -> recents.contains(key)
            "Listas" -> selectedPlaylist.isNotBlank() && playlists[selectedPlaylist]?.contains(key) == true
            else -> true
        }
        matchSearch && matchSection
    }
    val visibleTracks = if (section == "Recientes") {
        filteredTracks.sortedBy { recents.indexOf(it.uri.toString()).let { n -> if (n < 0) Int.MAX_VALUE else n } }
    } else {
        filteredTracks.sortedBy { it.title.lowercase() }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Aqua, background = Navy, surface = Panel, secondary = Pink)) {
        Scaffold(containerColor = Navy,
            topBar = {
                TopAppBar(title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(painter = painterResource(id = R.drawable.bridge_music_icon), contentDescription = "BRIDGE MUSIC ULTRA", modifier = Modifier.size(44.dp))
                        Column {
                            Text("YOUR BRIDGE HOME", color = Aqua, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.4.sp)
                            Text("BRIDGE MUSIC ULTRA", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                            Text("CREADO POR DAYNEL CAMINERO", color = Pink, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }, actions = { IconButton(onClick = { if (allowed) scanLibrary() else permissionRequest.launch(permission) }) { Icon(Icons.Default.Sync, "Escanear", tint = Aqua) } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF171D2A)))
            },
            bottomBar = {
                Column(Modifier.background(Panel)) {
                    if (player.mediaItemCount > 0) {
                        Row(Modifier.fillMaxWidth().clickable { tab = "MÚSICA" }.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(36.dp).background(Panel2, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Album, null, tint = Aqua) }
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(currentTitle, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                                Text(currentArtist, color = Muted, fontSize = 9.sp, maxLines = 1)
                            }
                            IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Aqua) }
                            IconButton(onClick = { player.seekToNextMediaItem() }) { Icon(Icons.Default.SkipNext, null, tint = Color.White) }
                        }
                        if (duration > 0L) Slider(value = position.toFloat().coerceIn(0f, duration.toFloat()), onValueChange = { player.seekTo(it.toLong()) },
                            valueRange = 0f..duration.toFloat(), modifier = Modifier.fillMaxWidth().height(14.dp).padding(horizontal = 8.dp),
                            colors = SliderDefaults.colors(thumbColor = Aqua, activeTrackColor = Aqua, inactiveTrackColor = Panel2))
                    }
                    NavigationBar(containerColor = Panel) {
                        listOf("MÚSICA", "VÍDEO", "BIBLIOTECA", "HERRAMIENTAS").forEachIndexed { i, label ->
                            NavigationBarItem(selected = tab == label, onClick = { tab = label },
                                icon = { Icon(listOf(Icons.Default.MusicNote, Icons.Default.Movie, Icons.Default.LibraryMusic, Icons.Default.Tune)[i], null) },
                                label = { Text(label.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 9.sp) },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = Aqua, selectedTextColor = Aqua, indicatorColor = Panel2))
                        }
                    }
                }
            }) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (tab == "BIBLIOTECA" || tab == "MÚSICA" || tab == "HERRAMIENTAS") {
                    Column(Modifier.width(108.dp).fillMaxHeight().background(Color(0xFF151B28)).padding(7.dp)) {
                        Text("TU MÚSICA", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        listOf("Todas", "Recientes", "Favoritos", "Listas").forEach { label ->
                            val icon = when (label) { "Todas" -> Icons.Default.LibraryMusic; "Recientes" -> Icons.Default.History; "Favoritos" -> Icons.Default.Favorite; else -> Icons.Default.QueueMusic }
                            Row(Modifier.fillMaxWidth().background(if (section == label) Panel2 else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { section = label }.padding(vertical = 9.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, null, tint = if (section == label) Aqua else Muted, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp)); Text(label, color = if (section == label) Color.White else Muted, fontSize = 9.sp, maxLines = 1)
                            }
                        }
                        Divider(color = Panel2, modifier = Modifier.padding(vertical = 6.dp))
                        Text("PLAYLISTS", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        playlists.keys.forEach { name ->
                            Text(name, color = if (selectedPlaylist == name && section == "Listas") Aqua else Muted, fontSize = 9.sp,
                                modifier = Modifier.fillMaxWidth().clickable { section = "Listas"; selectedPlaylist = name }.padding(vertical = 6.dp),
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { showCreatePlaylist = true }, contentPadding = PaddingValues(0.dp)) {
                            Icon(Icons.Default.Add, null, tint = Pink, modifier = Modifier.size(13.dp)); Text("Nueva lista", color = Pink, fontSize = 8.sp)
                        }
                        Spacer(Modifier.weight(1f)); Text("LOCAL · GRATIS", color = Aqua, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp, vertical = 9.dp)) {
                    when (tab) {
                        "HERRAMIENTAS" -> {
                            Text("HERRAMIENTAS DE AUDIO", color = Aqua, fontSize = 17.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.height(10.dp))
                            ToolCard("Ecualizador", "Preajustes y bandas de frecuencia", Icons.Default.Equalizer) { showEqualizer = true }
                            ToolCard("Temporizador", if (timerDeadline > 0L) "Activo · " + (timerRemaining / 60000L) + " min restantes" else "Apagado automático", Icons.Default.Bedtime) { showTimer = true }
                            ToolCard("Cola de reproducción", player.mediaItemCount.toString() + " elementos", Icons.Default.QueueMusic) { showQueue = true }
                            ToolCard("Reproducción aleatoria", if (shuffle) "Activada" else "Desactivada", Icons.Default.Shuffle) { shuffle = !shuffle; player.shuffleModeEnabled = shuffle }
                            ToolCard("Repetir canción", if (repeatOne) "Activado" else "Desactivado", Icons.Default.Repeat) { repeatOne = !repeatOne; player.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }
                            Text("Volumen del reproductor", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VolumeDown, null, tint = Aqua)
                                Slider(value = volume, onValueChange = { volume = it; player.volume = it }, valueRange = 0f..1f, modifier = Modifier.weight(1f))
                                Icon(Icons.Default.VolumeUp, null, tint = Aqua)
                            }
                            Text("El temporizador cuenta mientras la aplicación permanece activa. La disponibilidad del ecualizador depende del dispositivo.", color = Muted, fontSize = 9.sp, modifier = Modifier.padding(top = 10.dp))
                        }
                        "VÍDEO" -> {
                            Text("VIDEO PLAYER", color = Aqua, fontWeight = FontWeight.Black, fontSize = 20.sp)
                            Spacer(Modifier.height(10.dp))
                            AndroidView(factory = { PlayerView(it).also { v -> v.player = player; v.useController = true } },
                                modifier = Modifier.fillMaxWidth().height(220.dp).background(Color.Black, RoundedCornerShape(14.dp)))
                            Button(onClick = { videoPicker.launch(arrayOf("video/*")) }, modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Aqua, contentColor = Navy)) {
                                Icon(Icons.Default.VideoLibrary, null); Spacer(Modifier.width(6.dp)); Text("Elegir vídeo del teléfono")
                            }
                        }
                        else -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (section == "Listas") selectedPlaylist.ifBlank { "MIS LISTAS" } else section.uppercase(), color = Aqua, fontSize = 18.sp, fontWeight = FontWeight.Black)
                                    Text(visibleTracks.size.toString() + " canciones", color = Muted, fontSize = 9.sp)
                                }
                                IconButton(onClick = { showQueue = true }) { Icon(Icons.Default.QueueMusic, null, tint = Aqua) }
                                IconButton(onClick = { if (allowed) scanLibrary() else permissionRequest.launch(permission) }) { Icon(Icons.Default.Refresh, null, tint = Aqua) }
                            }
                            OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Buscar canción o artista…", fontSize = 11.sp) }, leadingIcon = { Icon(Icons.Default.Search, null) },
                                singleLine = true, shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Aqua, unfocusedBorderColor = Panel2, focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 7.dp)) {
                                Button(onClick = { audioPicker.launch(arrayOf("audio/*")) }, colors = ButtonDefaults.buttonColors(containerColor = Aqua, contentColor = Navy),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(14.dp)); Text("Importar", fontSize = 9.sp)
                                }
                                OutlinedButton(onClick = { if (allowed) scanLibrary() else permissionRequest.launch(permission) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Aqua)) {
                                    Icon(Icons.Default.Search, null, modifier = Modifier.size(14.dp)); Text("Escanear", fontSize = 9.sp)
                                }
                            }
                            Text(status, color = Muted, fontSize = 8.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            if (visibleTracks.isEmpty()) {
                                Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.LibraryMusic, null, tint = Panel2, modifier = Modifier.size(52.dp))
                                    Text("Tu biblioteca está vacía", color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("Importa canciones o escanea el teléfono.", color = Muted, fontSize = 9.sp)
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    itemsIndexed(visibleTracks, key = { _, t -> t.uri.toString() }) { _, track ->
                                        val originalIndex = tracks.indexOfFirst { it.uri == track.uri }
                                        Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(38.dp).background(Panel2, RoundedCornerShape(9.dp)).clickable { playTrack(originalIndex) }, contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.MusicNote, null, tint = Aqua, modifier = Modifier.size(23.dp))
                                            }
                                            Spacer(Modifier.width(7.dp))
                                            Column(Modifier.weight(1f).clickable { playTrack(originalIndex) }) {
                                                Text(track.title, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(track.artist, color = Muted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            IconButton(onClick = {
                                                val key = track.uri.toString()
                                                if (favorites.contains(key)) favorites.remove(key) else favorites.add(key)
                                                saveFavorites()
                                            }, modifier = Modifier.size(29.dp)) {
                                                Icon(if (favorites.contains(track.uri.toString())) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null,
                                                    tint = if (favorites.contains(track.uri.toString())) Pink else Muted, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(onClick = { enqueue(originalIndex) }, modifier = Modifier.size(29.dp)) {
                                                Icon(Icons.Default.PlaylistAdd, null, tint = Aqua, modifier = Modifier.size(18.dp))
                                            }
                                            var menu by remember { mutableStateOf(false) }
                                            Box {
                                                IconButton(onClick = { menu = true }, modifier = Modifier.size(27.dp)) { Icon(Icons.Default.MoreVert, null, tint = Muted, modifier = Modifier.size(17.dp)) }
                                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                                    DropdownMenuItem(text = { Text("Añadir a lista") }, onClick = {
                                                        menu = false
                                                        if (selectedPlaylist.isNotBlank()) {
                                                            playlists[selectedPlaylist] = (playlists[selectedPlaylist].orEmpty() + track.uri.toString()).distinct()
                                                            savePlaylists(); status = "Añadida a " + selectedPlaylist
                                                        } else { playlistName = ""; showCreatePlaylist = true }
                                                    })
                                                    DropdownMenuItem(text = { Text("Reproducir ahora") }, onClick = { menu = false; playTrack(originalIndex) })
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQueue) {
        AlertDialog(onDismissRequest = { showQueue = false }, containerColor = Panel,
            title = { Text("Cola de reproducción", color = Color.White) },
            text = {
                Column(Modifier.heightIn(max = 360.dp)) {
                    if (player.mediaItemCount == 0) Text("La cola está vacía.", color = Muted)
                    else LazyColumn {
                        items(player.mediaItemCount) { i ->
                            val uri = player.getMediaItemAt(i).localConfiguration?.uri
                            val track = tracks.firstOrNull { it.uri == uri }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text((i + 1).toString() + ". " + (track?.title ?: uri?.lastPathSegment ?: "Archivo"), color = Color.White,
                                    modifier = Modifier.weight(1f).clickable { player.seekTo(i, 0L); player.play() }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp)
                                IconButton(onClick = { if (i > 0) player.moveMediaItem(i, i - 1) }) { Icon(Icons.Default.KeyboardArrowUp, null, tint = Aqua) }
                                IconButton(onClick = { if (i < player.mediaItemCount - 1) player.moveMediaItem(i, i + 1) }) { Icon(Icons.Default.KeyboardArrowDown, null, tint = Aqua) }
                                IconButton(onClick = { player.removeMediaItem(i) }) { Icon(Icons.Default.Close, null, tint = Pink) }
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { showQueue = false }) { Text("Cerrar", color = Aqua) } })
    }
    if (showCreatePlaylist) {
        AlertDialog(onDismissRequest = { showCreatePlaylist = false }, containerColor = Panel,
            title = { Text("Crear lista de reproducción", color = Color.White) },
            text = { OutlinedTextField(value = playlistName, onValueChange = { playlistName = it }, label = { Text("Nombre de la lista") }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                val name = playlistName.trim()
                if (name.isNotBlank()) { playlists[name] = playlists[name].orEmpty(); selectedPlaylist = name; section = "Listas"; savePlaylists(); status = "Lista creada. Añade canciones desde el menú de cada pista." }
                showCreatePlaylist = false
            }) { Text("Crear", color = Aqua) } },
            dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancelar", color = Muted) } })
    }
    if (showTimer) {
        AlertDialog(onDismissRequest = { showTimer = false }, containerColor = Panel,
            title = { Text("Temporizador de apagado", color = Color.White) },
            text = {
                Column {
                    Text("Detener la música después de:", color = Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 10.dp)) {
                        listOf(5, 10, 15, 30, 45, 60).forEach { n -> FilterChip(selected = timerMinutes == n, onClick = { timerMinutes = n }, label = { Text(n.toString(), fontSize = 9.sp) }) }
                    }
                    if (timerDeadline > 0L) Text("Temporizador activo", color = Aqua)
                }
            },
            confirmButton = { TextButton(onClick = { timerDeadline = System.currentTimeMillis() + timerMinutes * 60000L; showTimer = false; status = "Temporizador activado: " + timerMinutes + " minutos." }) { Text("Iniciar", color = Aqua) } },
            dismissButton = { TextButton(onClick = { timerDeadline = 0L; timerRemaining = 0L; showTimer = false }) { Text("Cancelar temporizador", color = Pink) } })
    }
    if (showEqualizer) {
        val eq = equalizer
        AlertDialog(onDismissRequest = { showEqualizer = false }, containerColor = Panel,
            title = { Text("Ecualizador", color = Color.White) },
            text = {
                Column(Modifier.heightIn(max = 430.dp)) {
                    if (eq == null) {
                        Text("Inicia una reproducción para activar el motor de audio.", color = Muted, fontSize = 11.sp)
                        Button(onClick = {
                            runCatching {
                                val created = Equalizer(0, player.audioSessionId)
                                created.enabled = true
                                equalizer = created
                                eqBandValues = (0 until created.numberOfBands.toInt()).map { created.getBandLevel(it.toShort()).toFloat() }
                            }.onFailure { status = "Ecualizador no disponible en este dispositivo." }
                        }, colors = ButtonDefaults.buttonColors(containerColor = Aqua, contentColor = Navy)) { Text("Activar ecualizador") }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            (0 until eq.numberOfPresets.toInt()).forEach { i ->
                                val name = runCatching { eq.getPresetName(i.toShort()).toString() }.getOrDefault("Preset " + i)
                                FilterChip(selected = eq.currentPreset.toInt() == i, onClick = {
                                    runCatching { eq.usePreset(i.toShort()); eqBandValues = (0 until eq.numberOfBands.toInt()).map { eq.getBandLevel(it.toShort()).toFloat() } }
                                }, label = { Text(name.take(6), fontSize = 8.sp) })
                            }
                        }
                        Text("Bandas de frecuencia", color = Muted, fontSize = 9.sp)
                        (0 until eq.numberOfBands.toInt()).forEach { band ->
                            val range = eq.bandLevelRange
                            val low = range[0].toFloat(); val high = range[1].toFloat()
                            val v = eqBandValues.getOrNull(band) ?: 0f
                            Column {
                                Text((eq.getCenterFreq(band.toShort()) / 1000).toString() + " Hz", color = Color.White, fontSize = 9.sp)
                                Slider(value = v.coerceIn(low, high), onValueChange = { value ->
                                    runCatching { eq.setBandLevel(band.toShort(), value.toInt().toShort()) }
                                    eqBandValues = eqBandValues.toMutableList().also { if (band < it.size) it[band] = value }
                                }, valueRange = low..high)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showEqualizer = false }) { Text("Cerrar", color = Aqua) } },
            dismissButton = { TextButton(onClick = { equalizer?.release(); equalizer = null; showEqualizer = false }) { Text("Desactivar", color = Pink) } })
    }
}

@Composable
private fun ToolCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Panel, RoundedCornerShape(13.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(Panel2, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Aqua) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            Text(subtitle, color = Muted, fontSize = 9.sp)
        }
        Icon(Icons.Default.ChevronRight, null, tint = Muted)
    }
}
