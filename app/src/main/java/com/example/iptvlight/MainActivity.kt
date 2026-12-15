@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.iptvlight

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage

private val Bg = Color(0xFF0E0F14)
private val Card = Color(0xFF171923)
private val Accent = Color(0xFF7C5CFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Card, onSurface = Color.White)
            ) { App() }
        }
    }
}

@Composable
fun App(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.setSource(it.toString())
        }
    }
    Surface(Modifier.fillMaxSize(), color = Bg) {
        if (vm.source.isBlank()) {
            SetupScreen(onUrl = { vm.setSource(it) }, onPick = { picker.launch(arrayOf("*/*")) })
        } else {
            ChannelsScreen(vm)
        }
    }
}

@Composable
fun SetupScreen(onUrl: (String) -> Unit, onPick: () -> Unit) {
    var url by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("IPTV Light", style = MaterialTheme.typography.headlineLarge, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Text("Adicione sua lista M3U por link ou arquivo.", color = Color(0xFFB0B3C0))
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = url, onValueChange = { url = it }, singleLine = true,
            label = { Text("Link da lista M3U") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { if (url.isNotBlank()) onUrl(url) },
            modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)
        ) { Text("Carregar lista") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onPick,
            modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)
        ) { Text("Escolher arquivo .m3u") }
    }
}

@Composable
fun ChannelsScreen(vm: MainViewModel) {
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Channel?>(null) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val groups = remember(vm.channels) { vm.channels.map { it.group }.distinct().sorted() }
    val filtered = remember(vm.channels, query, group) {
        vm.channels.filter {
            (group == null || it.group == group) && (query.isBlank() || it.name.contains(query, ignoreCase = true))
        }
    }

    BackHandler(enabled = playing != null) { playing = null }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        playing?.let { ch ->
            PlayerBox(
                ch,
                if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16 / 9f),
                onClose = { playing = null }
            )
        }
        if (playing != null && landscape) return@Column

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Canais (${filtered.size})", Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge, color = Color.White
            )
            TextButton(onClick = { vm.refresh() }) { Text("Atualizar") }
            TextButton(onClick = { vm.clear() }) { Text("Trocar") }
        }
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        vm.error?.let { Text(it, Modifier.padding(16.dp), color = Color(0xFFFF6B6B)) }

        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("Buscar canal") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(14.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { FilterChip(selected = group == null, onClick = { group = null }, label = { Text("Todos") }) }
            items(groups) { g ->
                FilterChip(selected = group == g, onClick = { group = g }, label = { Text(g, maxLines = 1) })
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered) { ch ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card)
                        .clickable { playing = ch }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF22242F))) {
                        if (ch.logo != null) {
                            AsyncImage(ch.logo, null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(ch.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(ch.group, color = Color(0xFF8E91A3), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerBox(ch: Channel, modifier: Modifier, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var err by remember(ch.url) { mutableStateOf<String?>(null) }
    val player = remember {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Mozilla/5.0 (Android) IPTVLight/1.0")
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(http)).build().apply { playWhenReady = true }
    }
    LaunchedEffect(ch.url) {
        player.setMediaItem(MediaItem.fromUri(ch.url))
        player.prepare()
    }
    DisposableEffect(Unit) {
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { err = "Não foi possível reproduzir este canal" }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { PlayerView(it).apply { this.player = player; keepScreenOn = true } },
            modifier = Modifier.fillMaxSize()
        )
        err?.let { Text(it, Modifier.align(Alignment.Center).padding(16.dp), color = Color.White) }
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd)) { Text("✕ Fechar", color = Color.White) }
    }
}
