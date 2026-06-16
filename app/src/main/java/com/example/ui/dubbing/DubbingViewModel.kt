package com.example.ui.dubbing

import android.app.Application
import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.api.GeminiClient
import com.example.data.Movie
import com.example.data.MovieDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class SubtitleSegment(
    val index: Int,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val text: String,
    val translatedText: String? = null,
    val isTranslating: Boolean = false,
    val isSpoken: Boolean = false
)

class DubbingViewModel(application: Application) : AndroidViewModel(application) {
    private val database = MovieDatabase.getDatabase(application)
    private val movieDao = database.movieDao

    // Movies from database
    val moviesState: StateFlow<List<Movie>> = movieDao.getAllMoviesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI Input / Settings states
    private val _selectedMovie = MutableStateFlow<Movie?>(null)
    val selectedMovie: StateFlow<Movie?> = _selectedMovie.asStateFlow()

    private val _targetLanguage = MutableStateFlow("Spanish")
    val targetLanguage: StateFlow<String> = _targetLanguage.asStateFlow()

    private val _speedRate = MutableStateFlow(1.0f)
    val speedRate: StateFlow<Float> = _speedRate.asStateFlow()

    private val _pitch = MutableStateFlow(1.0f)
    val pitch: StateFlow<Float> = _pitch.asStateFlow()

    private val _duckingFactor = MutableStateFlow(0.15f) // Movie player volume multiplier during TTS
    val duckingFactor: StateFlow<Float> = _duckingFactor.asStateFlow()

    private val _isTtsDuckingActive = MutableStateFlow(false)
    val isTtsDuckingActive: StateFlow<Boolean> = _isTtsDuckingActive.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    // Subtitle rendering States
    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _originalSubtitles = MutableStateFlow<List<SubtitleSegment>>(emptyList())
    val originalSubtitles: StateFlow<List<SubtitleSegment>> = _originalSubtitles.asStateFlow()

    // Main status text log
    private val _statusLog = MutableStateFlow("Select a movie to begin AI Real-time Dubbing.")
    val statusLog: StateFlow<String> = _statusLog.asStateFlow()

    // Cache to prevent duplicate Gemini API requests
    // Format of key: "${movie_id}_${segment_index}_${language_name}" -> "Translated Dialog String"
    private val translationCache = mutableMapOf<String, String>()
    
    // Status trackers for translations in progress
    private val _translatingSegments = MutableStateFlow<Set<Int>>(emptySet())
    val translatingSegments: StateFlow<Set<Int>> = _translatingSegments.asStateFlow()

    private var tts: TextToSpeech? = null
    private var isTtsInitialized = false
    private var lastSpokenSegmentIndex = -1

    init {
        // Prepopulate database with default open-source movies if empty
        viewModelScope.launch {
            moviesState.collectLatest { movies ->
                if (movies.isEmpty()) {
                    prepopulateDefaultMovies()
                } else if (_selectedMovie.value == null) {
                    // Default to selecting first movie
                    selectMovie(movies.first())
                }
            }
        }

        // Setup native TextToSpeech engine
        setupTts(application)
    }

    private fun setupTts(context: Context) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsInitialized = true
                applyTtsLanguage(_targetLanguage.value)
                _statusLog.value = "AI Speech synthesis platform initialized and ready."
            } else {
                _statusLog.value = "Speech synthesis initialization failed. Relying on captioning."
            }
        }

        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isTtsDuckingActive.value = true
                _statusLog.value = "AI Dubbing active: Speaking dialogue segment..."
            }

            override fun onDone(utteranceId: String?) {
                _isTtsDuckingActive.value = false
                _statusLog.value = "Ducking release: Restoring player ambient soundtrack."
            }

            @Deprecated("Deprecated")
            override fun onError(utteranceId: String?) {
                _isTtsDuckingActive.value = false
                _statusLog.value = "Engine error: Dubbing playback interrupt reset."
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _isTtsDuckingActive.value = false
                _statusLog.value = "Engine error (Code $errorCode): Voice synthesiser interrupted."
            }
        })
    }

    fun selectMovie(movie: Movie) {
        _selectedMovie.value = movie
        lastSpokenSegmentIndex = -1
        stopDubbingVoice()
        
        // Parse SRT subtitles
        val parsed = parseSrt(movie.srtContent)
        _originalSubtitles.value = parsed
        _currentPositionMs.value = 0L
        _statusLog.value = "Loaded Movie: ${movie.title}. ${parsed.size} dialogue segments mapped."
    }

    fun updatePlaybackPosition(positionMs: Long) {
        _currentPositionMs.value = positionMs
        
        val segments = _originalSubtitles.value
        val movie = _selectedMovie.value ?: return
        
        // Find if we are currently inside any subtitle segment
        val activeSegmentIdx = segments.indexOfFirst { positionMs in it.startTimeMs..it.endTimeMs }
        
        if (activeSegmentIdx != -1) {
            val segment = segments[activeSegmentIdx]
            
            // Check if this segment is already dubbed or we currently process it
            if (segment.index != lastSpokenSegmentIndex) {
                lastSpokenSegmentIndex = segment.index
                speakAndTranslateSegment(movie, segment)
            }
        } else {
            // No segment active, check if we need to release TTS if user seeked away
            if (positionMs % 1000 == 0L && !_isTtsDuckingActive.value) {
                // Periodically sync
            }
        }
    }

    private fun speakAndTranslateSegment(movie: Movie, segment: SubtitleSegment) {
        val currentLang = _targetLanguage.value
        val cacheKey = "${movie.id}_${segment.index}_${currentLang}"
        
        val cachedTranslation = translationCache[cacheKey]
        if (cachedTranslation != null) {
            // Already translated, immediately speak it
            speakText(cachedTranslation)
            return
        }

        // Call Gemini translate in background
        viewModelScope.launch {
            _translatingSegments.update { it + segment.index }
            _statusLog.value = "Real-time AI Translating segment #${segment.index} to $currentLang..."
            
            val translated = withContext(Dispatchers.IO) {
                GeminiClient.translate(segment.text, currentLang)
            }
            
            // Cache subtitle result.
            translationCache[cacheKey] = translated
            _translatingSegments.update { it - segment.index }
            
            // Overwrite original subtitles with translated counterparts for display
            _originalSubtitles.update { currentList ->
                currentList.map { 
                    if (it.index == segment.index) {
                        it.copy(translatedText = translated)
                    } else {
                        it
                    }
                }
            }
            
            // Speak if player is still in vicinity or just completed translation
            val latestPos = _currentPositionMs.value
            val currentSegments = _originalSubtitles.value
            val stillActive = currentSegments.any { it.index == segment.index && latestPos in it.startTimeMs..it.endTimeMs }
            if (stillActive) {
                speakText(translated)
            }
        }
    }

    private fun speakText(text: String) {
        if (!isTtsInitialized || _isMuted.value) return
        
        tts?.setSpeechRate(_speedRate.value)
        tts?.setPitch(_pitch.value)
        applyTtsLanguage(_targetLanguage.value)
        
        val params = android.os.Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "seg_${lastSpokenSegmentIndex}")
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "seg_${lastSpokenSegmentIndex}")
    }

    fun updateTargetLanguage(lang: String) {
        _targetLanguage.value = lang
        applyTtsLanguage(lang)
        lastSpokenSegmentIndex = -1 // Reset voice frame to re-dub in new language
        
        // Reset previously parsed subtitle translations on screen to prompt new translations
        _originalSubtitles.update { currentList ->
            currentList.map { it.copy(translatedText = null) }
        }
        
        _statusLog.value = "Switched AI Translation profile to $lang. Voice synthetic locale remapped."
    }

    fun updateSpeedRate(rate: Float) {
        _speedRate.value = rate
    }

    fun updatePitch(p: Float) {
        _pitch.value = p
    }

    fun updateDuckingFactor(factor: Float) {
        _duckingFactor.value = factor
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        if (_isMuted.value) {
            stopDubbingVoice()
            _statusLog.value = "AI Speech synthesis muted. Only translations displaying."
        } else {
            _statusLog.value = "AI Voice synthesis enabled."
        }
    }

    fun stopDubbingVoice() {
        tts?.stop()
        _isTtsDuckingActive.value = false
    }

    private fun applyTtsLanguage(lang: String) {
        if (!isTtsInitialized) return
        val locale = when (lang.lowercase()) {
            "spanish" -> Locale("es", "ES")
            "french" -> Locale.FRENCH
            "german" -> Locale.GERMAN
            "japanese" -> Locale.JAPAN
            "hindi" -> Locale("hi", "IN")
            "chinese" -> Locale.CHINESE
            "russian" -> Locale("ru", "RU")
            "italian" -> Locale.ITALIAN
            "arabic" -> Locale("ar")
            "portuguese" -> Locale("pt", "PT")
            else -> Locale.US
        }
        val result = tts?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Log.e("DubbingViewModel", "Language data missing or not supported for locale $locale")
        }
    }

    // Custom Movie additions
    fun addCustomMovie(title: String, description: String, videoUrl: String, srtContent: String) {
        viewModelScope.launch {
            val customMovie = Movie(
                title = title,
                description = description,
                videoUrl = videoUrl,
                imageUrl = "https://images.unsplash.com/photo-1536440136628-849c177e76a1?w=500&auto=format&fit=crop",
                genre = "Custom Link",
                duration = "Variable",
                srtContent = srtContent.ifBlank { DEFAULT_CUSTOM_SRT },
                isCustom = true
            )
            val insertId = movieDao.insertMovie(customMovie)
            val addedMovie = customMovie.copy(id = insertId.toInt())
            selectMovie(addedMovie)
        }
    }

    fun deleteMovie(movie: Movie) {
        viewModelScope.launch {
            movieDao.deleteMovie(movie)
            _statusLog.value = "Deleted Custom Movie: ${movie.title}."
        }
    }

    private suspend fun prepopulateDefaultMovies() {
        val sintelSrt = """
1
00:00:01,000 --> 00:00:06,000
My name is Sintel. I am searching for my lost dragon companion.

2
00:00:07,000 --> 00:00:11,500
The blizzard is howling, but I will not rest until I find him.

3
00:00:12,000 --> 00:00:15,000
Wait, what is that shape in the distance?

4
00:00:16,500 --> 00:00:21,000
Could it be the ancient temple of the dragon riders?

5
00:00:22,000 --> 00:00:26,000
I must continue forward. My journey is far from over.
        """.trimIndent()

        val tearsSrt = """
1
00:00:01,500 --> 00:00:06,000
In the year 2026, robotics and AI have changed our entire society.

2
00:00:06,800 --> 00:00:11,500
Our defense grids are controlled by real-time spatial neural networks.

3
00:00:12,000 --> 00:00:16,000
Commander, we have detected an anomaly in the secondary reactor matrix!

4
00:00:17,200 --> 00:00:22,000
Alert all pilots: initialize the holographic defensive barricade immediately.

5
00:00:23,000 --> 00:00:27,500
Keep the stream synchronized. Let prompt intelligence handle the rest.
        """.trimIndent()

        val bunnySrt = """
1
00:00:01,000 --> 00:00:05,000
Deep in the heart of the magical forest, the giant rabbit wakes up.

2
00:00:06,000 --> 00:00:09,000
A beautiful spring morning with birds chirping and flowers in bloom.

3
00:00:10,000 --> 00:00:13,500
But wait, three mischievous squirrels are plotting trouble!

4
00:00:14,200 --> 00:00:18,500
They throw acorns at his favorite pink butterflies. Oh no!

5
00:00:19,200 --> 00:00:24,000
Now, Bunny must prepare a hilarious, technical master plan for his defense!
        """.trimIndent()

        val defaults = listOf(
            Movie(
                title = "Sintel (Sci-Fi Fantasy)",
                description = "An independent open-source CG fantasy movie about a lone ranger looking for a dragon.",
                videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                imageUrl = "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=500&auto=format&fit=crop",
                genre = "Animation / Fantasy",
                duration = "14 min",
                srtContent = sintelSrt
            ),
            Movie(
                title = "Tears of Steel (VFX Sci-Fi)",
                description = "Classic futuristic tech demo featuring outstanding robot rendering and sci-fi action.",
                videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                imageUrl = "https://images.unsplash.com/photo-1485827404703-89b55fcc595e?w=500&auto=format&fit=crop",
                genre = "Sci-Fi / VFX",
                duration = "12 min",
                srtContent = tearsSrt
            ),
            Movie(
                title = "Big Buck Bunny (Animation Comedy)",
                description = "The classic open movies comedy about a fuzzy giant bunny counter-attacking annoying rodents.",
                videoUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                imageUrl = "https://images.unsplash.com/photo-1543002588-bfa74002ed7e?w=500&auto=format&fit=crop",
                genre = "Comedy / Slapstick",
                duration = "9 min",
                srtContent = bunnySrt
            )
        )

        for (m in defaults) {
            movieDao.insertMovie(m)
        }
    }

    private fun parseSrtTime(timeStr: String): Long {
        return try {
            val cleanStr = timeStr.trim().replace(',', '.')
            val parts = cleanStr.split(":")
            if (parts.size < 3) return 0L
            val hours = parts[0].toLongOrNull() ?: 0L
            val minutes = parts[1].toLongOrNull() ?: 0L

            val secondsParts = parts[2].split(".")
            val seconds = secondsParts.getOrNull(0)?.toLongOrNull() ?: 0L
            val millis = secondsParts.getOrNull(1)?.toLongOrNull() ?: 0L

            hours * 3600000L + minutes * 60000L + seconds * 1000L + millis
        } catch (e: Exception) {
            0L
        }
    }

    private fun parseSrt(srtContent: String): List<SubtitleSegment> {
        val segments = mutableListOf<SubtitleSegment>()
        try {
            val lines = srtContent.lines().map { it.trim() }
            var i = 0
            while (i < lines.size) {
                if (lines[i].isEmpty()) {
                    i++
                    continue
                }

                val index = lines[i].toIntOrNull()
                if (index == null) {
                    i++
                    continue
                }

                i++
                if (i >= lines.size) break

                val timeLine = lines[i]
                if (!timeLine.contains("-->")) {
                    i++
                    continue
                }

                val timeParts = timeLine.split("-->")
                if (timeParts.size < 2) {
                    i++
                    continue
                }
                val startTimeMs = parseSrtTime(timeParts[0])
                val endTimeMs = parseSrtTime(timeParts[1])

                i++
                val textLines = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotEmpty() && lines[i].toIntOrNull() == null) {
                    textLines.add(lines[i])
                    i++
                }

                val text = textLines.joinToString("\n")
                segments.add(SubtitleSegment(index, startTimeMs, endTimeMs, text))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return segments
    }

    override fun onCleared() {
        super.onCleared()
        tts?.shutdown()
    }

    companion object {
        const val DEFAULT_CUSTOM_SRT = """
1
00:00:01,000 --> 00:00:06,000
Welcome to this custom loaded video stream!

2
00:00:07,000 --> 00:00:12,000
Our Real-time translator is working actively.

3
00:00:13,000 --> 00:00:18,000
Enjoy watching dubbed content at zero latency.
        """
    }
}
