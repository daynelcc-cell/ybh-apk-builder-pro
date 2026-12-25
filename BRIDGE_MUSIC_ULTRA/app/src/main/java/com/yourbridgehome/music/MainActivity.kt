package com.yourbridgehome.music

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val Navy = Color(0xFF080D18)
private val Panel = Color(0xFF121C2C)
private val Gold = Color(0xFFD7B56D)
private val Muted = Color(0xFF9AA8BC)

class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        setContent { BridgeMusic(player) }
    }
    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BridgeMusic(player: ExoPlayer) {
    var tab by remember { mutableStateOf("MÚSICA") }
    var name by remember { mutableStateOf("Selecciona archivos locales") }
    var playing by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach {
                try {
                    context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) { }
            }
            player.setMediaItems(uris.map { MediaItem.fromUri(it) })
            player.prepare()
            player.play()
            name = uris.first().lastPathSegment?.substringAfterLast('/') ?: "Archivo local"
            playing = true
        }
    }
    LaunchedEffect(player) {
        while (true) {
            playing = player.isPlaying
            kotlinx.coroutines.delay(400)
        }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Navy, surface = Panel)) {
        Scaffold(
            containerColor = Navy,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("BRIDGE MUSIC", color = Gold, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text("ULTRA  •  LOCAL MEDIA PLAYER", color = Muted, fontSize = 10.sp)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy),
                    actions = { Icon(Icons.Default.GraphicEq, null, tint = Gold, modifier = Modifier.padding(end = 16.dp)) }
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    listOf("MÚSICA", "VÍDEO", "BIBLIOTECA", "PREMIUM").forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = tab == label,
                            onClick = { tab = label },
                            icon = {
                                Icon(
                                    listOf(Icons.Default.MusicNote, Icons.Default.Movie, Icons.Default.LibraryMusic, Icons.Default.Star)[index],
                                    null
                                )
                            },
                            label = { Text(label.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(18.dp)) {
                Spacer(Modifier.height(10.dp))
                when (tab) {
                    "PREMIUM" -> {
                        Text("BRIDGE PREMIUM", color = Gold, fontSize = 21.sp, fontWeight = FontWeight.Black)
                        Spacer(Modifier.height(10.dp))
                        Text("Funciones en línea reservadas para Premium. No hay pagos ni suscripciones activados.", color = Muted)
                        Spacer(Modifier.height(20.dp))
                        listOf("Búsqueda online de carátulas", "Letras y datos ampliados de artistas", "Radio y fuentes musicales legales", "Sincronización online opcional").forEach {
                            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, null, tint = Gold)
                                Spacer(Modifier.width(12.dp))
                                Text(it, color = Color.White)
                            }
                        }
                        Text("La reproducción local seguirá siendo gratuita y funcionará sin conexión.", color = Gold)
                    }
                    "BIBLIOTECA" -> {
                        Text("TU BIBLIOTECA", color = Gold, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                        Spacer(Modifier.height(12.dp))
                        Text("Elige archivos de tu teléfono o tarjeta SD. Los archivos no se suben a servidores.", color = Muted)
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = { picker.launch(arrayOf("audio/*", "video/*")) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
                        ) {
                            Icon(Icons.Default.FolderOpen, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Añadir archivos")
                        }
                    }
                    else -> {
                        Text(
                            if (tab == "VÍDEO") "REPRODUCTOR DE VÍDEO" else "REPRODUCTOR DE MÚSICA",
                            color = Gold, fontWeight = FontWeight.Bold, fontSize = 19.sp
                        )
                        Spacer(Modifier.height(16.dp))
                        if (tab == "VÍDEO") {
                            AndroidView(
                                factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
                                modifier = Modifier.fillMaxWidth().height(220.dp).background(Color.Black, RoundedCornerShape(16.dp))
                            )
                        } else {
                            Box(
                                Modifier.fillMaxWidth().height(220.dp).background(Panel, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Album, null, tint = Gold, modifier = Modifier.size(108.dp))
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1)
                        Text("Reproducción local desde el dispositivo", color = Muted, fontSize = 12.sp)
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { player.seekToPreviousMediaItem() }) {
                                Icon(Icons.Default.SkipPrevious, null, tint = Color.White)
                            }
                            IconButton(
                                onClick = { if (player.isPlaying) player.pause() else player.play() },
                                modifier = Modifier.size(64.dp).background(Gold, RoundedCornerShape(50))
                            ) {
                                Icon(
                                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    null, tint = Navy, modifier = Modifier.size(34.dp)
                                )
                            }
                            IconButton(onClick = { player.seekToNextMediaItem() }) {
                                Icon(Icons.Default.SkipNext, null, tint = Color.White)
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = { picker.launch(if (tab == "VÍDEO") arrayOf("video/*") else arrayOf("audio/*")) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
                        ) {
                            Icon(Icons.Default.FolderOpen, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (tab == "VÍDEO") "Elegir vídeos del dispositivo" else "Elegir música del dispositivo")
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Formatos disponibles según los códecs del dispositivo Android.", color = Muted, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
