package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.Movie
import com.example.ui.components.VideoPlayerView
import com.example.ui.dubbing.DubbingViewModel
import com.example.ui.dubbing.SubtitleSegment
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("main_scaffold"),
                    containerColor = Color(0xFF1A1C1E) // Sophisticated Dark Canvas Background
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        CinemaDubberScreen()
                    }
                }
            }
        }
    }
}

@Composable
fun CinemaDubberScreen() {
    val viewModel: DubbingViewModel = viewModel()
    val scope = rememberCoroutineScope()

    // State bindings
    val movies by viewModel.moviesState.collectAsState()
    val selectedMovie by viewModel.selectedMovie.collectAsState()
    val targetLanguage by viewModel.targetLanguage.collectAsState()
    val speedRate by viewModel.speedRate.collectAsState()
    val pitch by viewModel.pitch.collectAsState()
    val duckingFactor by viewModel.duckingFactor.collectAsState()
    val isTtsDuckingActive by viewModel.isTtsDuckingActive.collectAsState()
    val isMuted by viewModel.isMuted.collectAsState()
    val currentPositionMs by viewModel.currentPositionMs.collectAsState()
    val subtitles by viewModel.originalSubtitles.collectAsState()
    val statusLog by viewModel.statusLog.collectAsState()
    val translatingSegments by viewModel.translatingSegments.collectAsState()

    var seekToMs by remember { mutableStateOf<Long?>(null) }
    var showCustomMovieDialog by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

    // Sophisticated Dark Color Tokens
    val SophisticatedBg = Color(0xFF1A1C1E)
    val SophisticatedCard = Color(0xFF2E3033)
    val SophisticatedNavbar = Color(0xFF1C1B1F)
    val SophisticatedAccent = Color(0xFFD0BCFF)
    val SophisticatedBorder = Color(0xFF44474E)
    val SophisticatedTextPrimary = Color(0xFFE2E2E6)
    val SophisticatedTextSecondary = Color(0xFFC2C6CF)

    // Scroll automatically to active subtitle segment-line
    val listState = rememberLazyListState()
    val activeIdx = subtitles.indexOfFirst { currentPositionMs in it.startTimeMs..it.endTimeMs }

    LaunchedEffect(activeIdx) {
        if (activeIdx != -1) {
            scope.launch {
                listState.animateScrollToItem(Integer.max(0, activeIdx - 1))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // --- 1. SOPHISTICATED CINEMATIC HEADER ---
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Return Back Frame Button with subtle background click response
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF2E3033))
                        .clickable {
                            // Can select previous movie or action feedback
                        }
                        .border(0.5.dp, SophisticatedBorder, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = SophisticatedTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column {
                    Text(
                        text = selectedMovie?.title ?: "The Quantum Echo",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = SophisticatedTextPrimary,
                        modifier = Modifier.testTag("app_title_text")
                    )
                    Text(
                        text = selectedMovie?.let { "Run: ${it.duration} • ${it.genre} • Real-time" }
                            ?: "2026 • Sci-Fi • 4K HDR",
                        fontSize = 12.sp,
                        color = SophisticatedTextSecondary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            // Chromecast / Screen Broadcast Active Button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { }
                    .background(Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Share, // Broadcast symbol representation
                    contentDescription = "Cast Screen",
                    tint = SophisticatedTextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // --- 2. THEATRIC VIDEO PLAYER WITH LAVENDER CAPTIONS ---
        selectedMovie?.let { movie ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .border(1.dp, SophisticatedBorder, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Black)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    VideoPlayerView(
                        videoUrl = movie.videoUrl,
                        isDuckingActive = isTtsDuckingActive,
                        duckingFactor = duckingFactor,
                        isMuted = isMuted,
                        seekToMs = seekToMs,
                        onSeekProcessed = { seekToMs = null },
                        onPositionChanged = { pos -> viewModel.updatePlaybackPosition(pos) },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Sophisticated Subtitles semi-translucent overlay in movie bounds
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f), Color.Black)
                                )
                            )
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val activeSegment = subtitles.find { currentPositionMs in it.startTimeMs..it.endTimeMs }

                        activeSegment?.let { segment ->
                            // Original dialog captions in clear silver text
                            Text(
                                text = "Original: ${segment.text}",
                                color = SophisticatedTextSecondary,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            // Translated overlay text in vibrant sophisticated lavender (#D0BCFF)
                            if (translatingSegments.contains(segment.index)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = SophisticatedAccent
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "AI translating into $targetLanguage...",
                                        color = SophisticatedAccent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            } else {
                                Text(
                                    text = segment.translatedText ?: "[Translating Dialogue...]",
                                    color = SophisticatedAccent,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        } ?: run {
                            Text(
                                text = "[Waiting for active dialogue dialog...]",
                                color = Color.Gray,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        } ?: run {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .background(SophisticatedCard, RoundedCornerShape(24.dp))
                    .border(1.dp, SophisticatedBorder, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Movie placeholder",
                        tint = SophisticatedBorder,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Select a movie from collection list below", color = SophisticatedTextSecondary, fontSize = 13.sp)
                }
            }
        }

        // --- 3. THEMATIC DUAL CONFIGURATION GRID BOXES ---
        // Matches exactly the HTML grid class: `.grid-cols-2 bg-[#2E3033] rounded-3xl` layouts
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Box 1: AI Dubbing Active State
            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(SophisticatedCard, RoundedCornerShape(24.dp))
                    .border(0.5.dp, SophisticatedBorder, RoundedCornerShape(24.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = "Voice",
                    tint = SophisticatedAccent,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "AI DUBBING",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = SophisticatedTextSecondary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "$targetLanguage (TTS)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = SophisticatedTextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "Voice: AI Synth (${if (isMuted) "Muted" else "Active"})",
                        fontSize = 10.sp,
                        color = SophisticatedAccent
                    )
                }
            }

            // Box 2: Smart Subtitle Translation State
            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(SophisticatedCard, RoundedCornerShape(24.dp))
                    .border(0.5.dp, SophisticatedBorder, RoundedCornerShape(24.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Subtitles",
                    tint = SophisticatedAccent,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "SMART SUBTITLES",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = SophisticatedTextSecondary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "$targetLanguage (SRT)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = SophisticatedTextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "Dynamic Translation",
                        fontSize = 10.sp,
                        color = SophisticatedAccent
                    )
                }
            }
        }

        // --- 4. REAL-TIME AI SYSTEM FEED STATUS ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SophisticatedNavbar),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(0.5.dp, SophisticatedBorder)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pulseAlpha by rememberInfiniteTransition(label = "").animateFloat(
                    initialValue = 0.5f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1000, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ), label = ""
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(50))
                        .alpha(pulseAlpha)
                        .background(SophisticatedAccent)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = statusLog,
                    fontSize = 11.sp,
                    color = SophisticatedTextSecondary,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.testTag("status_log_text")
                )
            }
        }

        // --- 5. SOPHISTICATED STREAM CONTROL INTERFACE ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SophisticatedCard),
            shape = RoundedCornerShape(24.dp), // rounded-3xl
            border = BorderStroke(1.dp, SophisticatedBorder)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "AI VOICE CONTROL INTERFACE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = SophisticatedAccent,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(14.dp))

                Text("Select Translation Target Language:", fontSize = 11.sp, color = SophisticatedTextSecondary)
                Spacer(modifier = Modifier.height(6.dp))

                val targetLanguages = listOf("Spanish", "French", "German", "Japanese", "Hindi", "Chinese", "Russian", "Italian", "Arabic", "Portuguese")

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lang_selector_btn"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SophisticatedTextPrimary),
                        border = BorderStroke(1.dp, SophisticatedBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Edit, "Lang icon", tint = SophisticatedAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(targetLanguage, fontWeight = FontWeight.Bold)
                            }
                            Icon(Icons.Default.ArrowDropDown, "Dropdown arrow", tint = SophisticatedTextSecondary)
                        }
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier
                            .background(SophisticatedNavbar)
                            .fillMaxWidth(0.9f)
                            .border(1.dp, SophisticatedBorder)
                    ) {
                        targetLanguages.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang, color = SophisticatedTextPrimary, fontSize = 14.sp) },
                                onClick = {
                                    viewModel.updateTargetLanguage(lang)
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Custom Sophisticated Sliders
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Voice Speed: ${"%.1f".format(speedRate)}x", fontSize = 11.sp, color = SophisticatedTextSecondary)
                        Slider(
                            value = speedRate,
                            onValueChange = { viewModel.updateSpeedRate(it) },
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = SophisticatedAccent,
                                activeTrackColor = SophisticatedAccent,
                                inactiveTrackColor = SophisticatedBorder
                            ),
                            modifier = Modifier.testTag("speed_slider")
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text("Voice Pitch: ${"%.1f".format(pitch)}", fontSize = 11.sp, color = SophisticatedTextSecondary)
                        Slider(
                            value = pitch,
                            onValueChange = { viewModel.updatePitch(it) },
                            valueRange = 0.5f..2.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = SophisticatedAccent,
                                activeTrackColor = SophisticatedAccent,
                                inactiveTrackColor = SophisticatedBorder
                            ),
                            modifier = Modifier.testTag("pitch_slider")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Audio Ducking Balance & Mute Slider Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(modifier = Modifier.weight(1.3f)) {
                        Text(
                            text = "Soundtrack Ducking Level: ${(100 - (duckingFactor * 100).toInt())}%",
                            fontSize = 11.sp,
                            color = SophisticatedTextSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Reduces music player track during live synthesis",
                            fontSize = 9.sp,
                            color = SophisticatedTextSecondary.copy(alpha = 0.7f)
                        )
                        Slider(
                            value = duckingFactor,
                            onValueChange = { viewModel.updateDuckingFactor(it) },
                            valueRange = 0.0f..0.5f,
                            colors = SliderDefaults.colors(
                                thumbColor = SophisticatedAccent,
                                activeTrackColor = SophisticatedAccent,
                                inactiveTrackColor = SophisticatedBorder
                            )
                        )
                    }

                    Column(
                        modifier = Modifier.weight(0.7f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Button(
                            onClick = { viewModel.toggleMute() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isMuted) Color(0xFFC62828) else SophisticatedBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mute_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Default.Warning else Icons.Default.Notifications,
                                    contentDescription = "Mute Toggle",
                                    tint = if (isMuted) Color.White else SophisticatedAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isMuted) "MUTED" else "VOICE",
                                    fontSize = 11.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- 6. TIMED DIALOG FLOW CAPTIONING SCRIPTS ---
        Text(
            text = "TIMED DIALOGUE FLOW SCRIPT (TAP SEGMENT TO SEEK VIDEO)",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedTextSecondary,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.8.sp
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            colors = CardDefaults.cardColors(containerColor = SophisticatedNavbar),
            shape = RoundedCornerShape(24.dp), // Beautiful modern rounded-3xl
            border = BorderStroke(1.dp, SophisticatedBorder)
        ) {
            if (subtitles.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Script will load when video begins playback.",
                        color = SophisticatedTextSecondary,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(subtitles) { segment ->
                        val isActive = currentPositionMs in segment.startTimeMs..segment.endTimeMs
                        val startSec = segment.startTimeMs / 1000f

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isActive) SophisticatedBorder.copy(alpha = 0.5f) else Color.Transparent
                                )
                                .border(
                                    1.dp,
                                    if (isActive) SophisticatedAccent else Color.Transparent,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    seekToMs = segment.startTimeMs
                                    viewModel.updatePlaybackPosition(segment.startTimeMs)
                                }
                                .padding(12.dp)
                                .testTag("subtitle_item_${segment.index}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Dial Frame metadata tag
                            Column(
                                modifier = Modifier.width(60.dp),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(
                                    text = "[#${segment.index}]",
                                    fontSize = 10.sp,
                                    color = SophisticatedAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${"%.1f".format(startSec)}s",
                                    fontSize = 11.sp,
                                    color = SophisticatedTextSecondary,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            // Script original content alongside active translations
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = segment.text,
                                    color = SophisticatedTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = segment.translatedText ?: "[Dynamic translation pending...]",
                                    color = SophisticatedAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = if (segment.translatedText == null) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal
                                )
                            }

                            if (isActive) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Is Speaking",
                                    tint = SophisticatedAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- 7. MOVIES COMPILATION CAROUSEL ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CINEMATIC MOVIE COLLECTION",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = SophisticatedTextSecondary,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.8.sp
            )

            TextButton(
                onClick = { showCustomMovieDialog = true },
                colors = ButtonDefaults.textButtonColors(contentColor = SophisticatedAccent),
                modifier = Modifier.testTag("add_movie_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add custom movie", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("ADD VIDEOS", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(movies) { movie ->
                val isSelected = selectedMovie?.id == movie.id
                Card(
                    modifier = Modifier
                        .width(220.dp)
                        .clickable { viewModel.selectMovie(movie) }
                        .border(
                            1.dp,
                            if (isSelected) SophisticatedAccent else SophisticatedBorder.copy(alpha = 0.4f),
                            RoundedCornerShape(16.dp)
                        ),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SophisticatedCard)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                color = SophisticatedAccent.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = movie.genre,
                                    color = SophisticatedAccent,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (movie.isCustom) {
                                IconButton(
                                    onClick = { viewModel.deleteMovie(movie) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Movie",
                                        tint = Color(0xFFE53935),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = movie.title,
                            color = SophisticatedTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = movie.description,
                            color = SophisticatedTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            lineHeight = 14.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Run: ${movie.duration}",
                                color = SophisticatedTextSecondary.copy(alpha = 0.6f),
                                fontSize = 10.sp
                            )

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Active Playing",
                                    tint = SophisticatedAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("PLAY", fontSize = 10.sp, color = SophisticatedAccent, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play",
                                        tint = SophisticatedAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 8. BOTTOM COMPACT TAB PLATFORM NAV BAR ---
        // Styled directly matching exactly the HTML tab buttons: Cinema, Languages, Library, Settings with borders & colors
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            colors = CardDefaults.cardColors(containerColor = SophisticatedNavbar),
            shape = RoundedCornerShape(24.dp), // Elegant pill shape
            border = BorderStroke(1.dp, SophisticatedBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp, horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tab 1: Cinema (Active)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { }.padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Cinema Tab",
                        tint = SophisticatedAccent,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Cinema", color = SophisticatedAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // Tab 2: Languages
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { expanded = true }.alpha(0.6f).padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Languages Tab",
                        tint = SophisticatedTextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Languages", color = SophisticatedTextPrimary, fontSize = 11.sp)
                }

                // Tab 3: Library
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { showCustomMovieDialog = true }.alpha(0.6f).padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.List,
                        contentDescription = "Library Tab",
                        tint = SophisticatedTextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Library", color = SophisticatedTextPrimary, fontSize = 11.sp)
                }

                // Tab 4: Settings
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { }.alpha(0.6f).padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings Tab",
                        tint = SophisticatedTextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Settings", color = SophisticatedTextPrimary, fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    // --- ADD CUSTOM MOVIE SOURCE DIALOG ---
    if (showCustomMovieDialog) {
        Dialog(onDismissRequest = { showCustomMovieDialog = false }) {
            var customTxtTitle by remember { mutableStateOf("") }
            var customTxtDesc by remember { mutableStateOf("") }
            var customTxtUrl by remember { mutableStateOf("") }
            var customTxtSrt by remember { mutableStateOf("") }
            var errorMessage by remember { mutableStateOf("") }

            Card(
                colors = CardDefaults.cardColors(containerColor = SophisticatedCard),
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(8.dp),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, SophisticatedBorder)
            ) {
                Column(
                    modifier = Modifier
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ADD CUSTOM VIDEO SOURCE",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = SophisticatedAccent,
                        fontFamily = FontFamily.Monospace
                    )

                    OutlinedTextField(
                        value = customTxtTitle,
                        onValueChange = { customTxtTitle = it },
                        label = { Text("Movie Title") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SophisticatedAccent,
                            unfocusedBorderColor = SophisticatedBorder,
                            focusedTextColor = SophisticatedTextPrimary,
                            unfocusedTextColor = SophisticatedTextPrimary,
                            focusedLabelColor = SophisticatedAccent,
                            unfocusedLabelColor = SophisticatedTextSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_title_input"),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = customTxtDesc,
                        onValueChange = { customTxtDesc = it },
                        label = { Text("Short Description") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SophisticatedAccent,
                            unfocusedBorderColor = SophisticatedBorder,
                            focusedTextColor = SophisticatedTextPrimary,
                            unfocusedTextColor = SophisticatedTextPrimary,
                            focusedLabelColor = SophisticatedAccent,
                            unfocusedLabelColor = SophisticatedTextSecondary
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = customTxtUrl,
                        onValueChange = { customTxtUrl = it },
                        label = { Text("Video Stream Link (.mp4)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SophisticatedAccent,
                            unfocusedBorderColor = SophisticatedBorder,
                            focusedTextColor = SophisticatedTextPrimary,
                            unfocusedTextColor = SophisticatedTextPrimary,
                            focusedLabelColor = SophisticatedAccent,
                            unfocusedLabelColor = SophisticatedTextSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_url_input"),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = customTxtSrt,
                        onValueChange = { customTxtSrt = it },
                        label = { Text("SRT Timed Dialogue Subtitles (Optional)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SophisticatedAccent,
                            unfocusedBorderColor = SophisticatedBorder,
                            focusedTextColor = SophisticatedTextPrimary,
                            unfocusedTextColor = SophisticatedTextPrimary,
                            focusedLabelColor = SophisticatedAccent,
                            unfocusedLabelColor = SophisticatedTextSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .testTag("custom_srt_input"),
                        placeholder = {
                            Text(
                                "1\n00:00:01,000 --> 00:00:05,000\nHello dynamic speaker!\n\n2\n00:00:06,000 --> 00:00:10,000\nThis is a cinema segment.",
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }
                    )

                    if (errorMessage.isNotEmpty()) {
                        Text(errorMessage, color = Color.Red, fontSize = 12.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showCustomMovieDialog = false },
                            colors = ButtonDefaults.textButtonColors(contentColor = SophisticatedTextSecondary)
                        ) {
                            Text("CANCEL")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (customTxtTitle.isBlank() || customTxtUrl.isBlank()) {
                                    errorMessage = "Please enter both a Title and video stream link."
                                } else {
                                    viewModel.addCustomMovie(
                                        title = customTxtTitle,
                                        description = customTxtDesc,
                                        videoUrl = customTxtUrl,
                                        srtContent = customTxtSrt
                                    )
                                    showCustomMovieDialog = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent),
                            modifier = Modifier.testTag("save_movie_btn")
                        ) {
                            Text("SAVE MOVIE", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

