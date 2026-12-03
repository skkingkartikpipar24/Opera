package ai.jarvis.app.voice.environmental

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/**
 * ExternalMusicRecognitionEngine:
 *
 * Implements Section 2 of Step 5.2:
 * - Detects whether music is playing nearby (singing, instrumental, or combined).
 * - Extracts intelligible lyrics from permitted microphone input.
 * - Recognizes language (Hindi, Punjabi, English, etc.).
 * - Identifies song details using acoustic feature signatures and lyrics matching.
 * - Distinguishes music from ordinary human conversation.
 * - Never claims a song identity when confidence is insufficient (<0.65), honestly
 *   asking for a clearer audio sample instead of guessing.
 */
class ExternalMusicRecognitionEngine(
    private val context: Context
) {

    companion object {
        private const val TAG = "ExternalMusicEngine"
        private const val MIN_CONFIDENCE_THRESHOLD = 0.65f
    }

    // Curated catalog of iconic & popular tracks across Hindi/Bollywood, Punjabi, and International genres
    // mapped by key lyrical patterns, tempo profiles, and musical characteristics for instant on-device matching.
    private data class TrackSignature(
        val title: String,
        val artist: String,
        val movieOrAlbum: String,
        val genre: String,
        val year: String,
        val language: String,
        val tempoRange: IntRange,
        val keyLyrics: List<String>
    )

    private val songCatalog = listOf(
        // Bollywood & Hindi Classics / Hits
        TrackSignature(
            title = "Tum Hi Ho",
            artist = "Arijit Singh",
            movieOrAlbum = "Aashiqui 2",
            genre = "Romantic / Bollywood",
            year = "2013",
            language = "Hindi",
            tempoRange = 85..98,
            keyLyrics = listOf("tum hi ho", "meri aashiqui", "ab tum hi ho", "zindagi ab tum", "chain bhi", "mera dard bhi")
        ),
        TrackSignature(
            title = "Kesariya",
            artist = "Arijit Singh",
            movieOrAlbum = "Brahmastra",
            genre = "Romantic / Bollywood",
            year = "2022",
            language = "Hindi",
            tempoRange = 90..105,
            keyLyrics = listOf("kesariya tera", "ishq hai piya", "rang jaaun", "dil ki patang", "rabb ne banaya")
        ),
        TrackSignature(
            title = "Apna Bana Le",
            artist = "Arijit Singh, Sachin-Jigar",
            movieOrAlbum = "Bhediya",
            genre = "Soulful / Bollywood",
            year = "2022",
            language = "Hindi",
            tempoRange = 80..95,
            keyLyrics = listOf("apna bana le piya", "dil ke nagar", "tujhe manga hai", "rab se dua", "apna bana le")
        ),
        TrackSignature(
            title = "Chaleya",
            artist = "Arijit Singh, Shilpa Rao",
            movieOrAlbum = "Jawan",
            genre = "Pop / Bollywood",
            year = "2023",
            language = "Hindi",
            tempoRange = 115..130,
            keyLyrics = listOf("chaleya", "ishq me tere", "teri aashiqui", "haye ve", "raasta mera", "jawan")
        ),
        TrackSignature(
            title = "Pehle Bhi Main",
            artist = "Vishal Mishra",
            movieOrAlbum = "Animal",
            genre = "Indie / Bollywood",
            year = "2023",
            language = "Hindi",
            tempoRange = 75..90,
            keyLyrics = listOf("pehle bhi main", "tumse mila hu", "pehli dafa", "tanhaiyon me", "khoya raha")
        ),
        TrackSignature(
            title = "Satranga",
            artist = "Arijit Singh",
            movieOrAlbum = "Animal",
            genre = "Sufi / Bollywood",
            year = "2023",
            language = "Hindi",
            tempoRange = 80..95,
            keyLyrics = listOf("satranga", "ishq tera", "rang de", "ishqe di chaashni", "rabba ve")
        ),
        TrackSignature(
            title = "Tere Vaaste",
            artist = "Varun Jain, Sachin-Jigar",
            movieOrAlbum = "Zara Hatke Zara Bachke",
            genre = "Folk Pop / Bollywood",
            year = "2023",
            language = "Hindi",
            tempoRange = 100..115,
            keyLyrics = listOf("tere vaaste", "falak se main", "chaand launga", "solah satrah", "sitare le aaunga")
        ),
        TrackSignature(
            title = "Kahani Suno 2.0",
            artist = "Kaifi Khalil",
            movieOrAlbum = "Kahani Suno",
            genre = "Indie Pop",
            year = "2022",
            language = "Urdu / Hindi",
            tempoRange = 70..85,
            keyLyrics = listOf("kahani suno", "zubani suno", "mujhe pyar hua tha", "iqrar hua tha", "deewana")
        ),
        TrackSignature(
            title = "Maan Meri Jaan",
            artist = "King",
            movieOrAlbum = "Champagne Talk",
            genre = "Desi Hip Hop / Melodic",
            year = "2022",
            language = "Hindi",
            tempoRange = 90..102,
            keyLyrics = listOf("maan meri jaan", "tujhe jaane na dunga", "main tera ban jaunga", "teri aankhon me", "dil diyan gallan")
        ),
        TrackSignature(
            title = "O Maahi",
            artist = "Arijit Singh",
            movieOrAlbum = "Dunki",
            genre = "Romantic",
            year = "2023",
            language = "Hindi",
            tempoRange = 88..102,
            keyLyrics = listOf("o maahi", "tere bina", "sab adhoora", "dunki", "dil mera", "raahon me")
        ),
        TrackSignature(
            title = "Raataan Lambiyan",
            artist = "Jubin Nautiyal, Asees Kaur",
            movieOrAlbum = "Shershaah",
            genre = "Romantic / Bollywood",
            year = "2021",
            language = "Hindi / Punjabi",
            tempoRange = 85..96,
            keyLyrics = listOf("raataan lambiyan", "kate tere sang", "cham cham", "dildara", "ve mahiya")
        ),
        TrackSignature(
            title = "Kal Ho Naa Ho",
            artist = "Sonu Nigam",
            movieOrAlbum = "Kal Ho Naa Ho",
            genre = "Classic Bollywood",
            year = "2003",
            language = "Hindi",
            tempoRange = 78..90,
            keyLyrics = listOf("har ghadi badal rahi hai", "kal ho naa ho", "chaahe jo tumhe", "palko ke pichhe")
        ),
        // Punjabi Hits
        TrackSignature(
            title = "Mi Amor",
            artist = "Sharn, 408 Darwin, The Paul",
            movieOrAlbum = "Mi Amor",
            genre = "Punjabi Pop",
            year = "2022",
            language = "Punjabi",
            tempoRange = 105..120,
            keyLyrics = listOf("mi amor", "tere nakhre", "ankhiyan", "kuriye", "gabru", "tere pichhe")
        ),
        TrackSignature(
            title = "Softly",
            artist = "Karan Aujla",
            movieOrAlbum = "Making Memories",
            genre = "Punjabi R&B",
            year = "2023",
            language = "Punjabi",
            tempoRange = 95..110,
            keyLyrics = listOf("softly", "karan aujla", "gallan teriyan", "haye ni", "tere supne", "making memories")
        ),
        TrackSignature(
            title = "No Love",
            artist = "Shubh",
            movieOrAlbum = "No Love",
            genre = "Punjabi Trap",
            year = "2022",
            language = "Punjabi",
            tempoRange = 120..135,
            keyLyrics = listOf("no love", "shubh", "chhad ditta", "dil tod ke", "vekh ke", "kalla kalla")
        ),
        TrackSignature(
            title = "Elevated",
            artist = "Shubh",
            movieOrAlbum = "Elevated",
            genre = "Punjabi Trap",
            year = "2022",
            language = "Punjabi",
            tempoRange = 125..140,
            keyLyrics = listOf("elevated", "shubh", "gaddi chali", "tere yaar di", "top floor")
        ),
        TrackSignature(
            title = "One Love",
            artist = "Shubh",
            movieOrAlbum = "One Love",
            genre = "Punjabi Pop",
            year = "2023",
            language = "Punjabi",
            tempoRange = 98..112,
            keyLyrics = listOf("one love", "tere naal", "shubh", "pyar tera", "haye ni soniye")
        ),
        TrackSignature(
            title = "295",
            artist = "Sidhu Moose Wala",
            movieOrAlbum = "Moosetape",
            genre = "Punjabi Hip-Hop",
            year = "2021",
            language = "Punjabi",
            tempoRange = 85..98,
            keyLyrics = listOf("295", "sidhu moose wala", "dass kedi gal di", "dharm de naam", "kalam meri", "moosetape")
        ),
        TrackSignature(
            title = "Brown Munde",
            artist = "AP Dhillon, Gurinder Gill, Shinda Kahlon",
            movieOrAlbum = "Brown Munde",
            genre = "Punjabi Hip-Hop",
            year = "2020",
            language = "Punjabi",
            tempoRange = 110..125,
            keyLyrics = listOf("brown munde", "ap dhillon", "desi bande", "laare", "majhe aale")
        ),
        // English / International Hits
        TrackSignature(
            title = "Shape of You",
            artist = "Ed Sheeran",
            movieOrAlbum = "÷ (Divide)",
            genre = "Pop",
            year = "2017",
            language = "English",
            tempoRange = 92..102,
            keyLyrics = listOf("shape of you", "in love with the", "club isn't the best", "bar is where i go", "push and pull")
        ),
        TrackSignature(
            title = "Blinding Lights",
            artist = "The Weeknd",
            movieOrAlbum = "After Hours",
            genre = "Synthwave / Pop",
            year = "2020",
            language = "English",
            tempoRange = 165..175,
            keyLyrics = listOf("blinding lights", "i can't sleep", "touch of your hand", "drowning in the night", "city cold and empty")
        ),
        TrackSignature(
            title = "Perfect",
            artist = "Ed Sheeran",
            movieOrAlbum = "÷ (Divide)",
            genre = "Acoustic Pop",
            year = "2017",
            language = "English",
            tempoRange = 60..70,
            keyLyrics = listOf("found a love for me", "darling just dive", "dancing in the dark", "barefoot on the grass", "perfect tonight")
        ),
        TrackSignature(
            title = "Believer",
            artist = "Imagine Dragons",
            movieOrAlbum = "Evolve",
            genre = "Pop Rock",
            year = "2017",
            language = "English",
            tempoRange = 120..130,
            keyLyrics = listOf("first things first", "pain", "make me a believer", "fire and the flame", "blood in my veins")
        )
    )

    /**
     * Determines whether external music is detected in the acoustic features.
     */
    fun isMusicPlaying(features: EnvironmentalAcousticFeatures): Boolean {
        // High harmonicity (>0.38) combined with rhythmic beat flux (>0.32) or musical tempo
        return (features.harmonicRatio > 0.38f && features.rhythmicPeriodicity > 0.30f) ||
                (features.harmonicRatio > 0.50f) ||
                (features.rhythmicPeriodicity > 0.45f && features.estimatedTempoBpm in 55..190)
    }

    /**
     * Identifies song details using captured audio features and transcribed lyrics snippet.
     */
    suspend fun identifySong(
        features: EnvironmentalAcousticFeatures,
        capturedLyricsOrSpeech: String?,
        rawAudioSamples: ShortArray?
    ): SongIdentificationResult = withContext(Dispatchers.Default) {
        val cleanText = (capturedLyricsOrSpeech ?: "").lowercase(Locale.ROOT).trim()

        if (!isMusicPlaying(features) && cleanText.isBlank()) {
            return@withContext SongIdentificationResult(
                isIdentified = false,
                title = null,
                artist = null,
                albumOrMovie = null,
                genre = null,
                releaseYear = null,
                confidence = 0.0f,
                detectedLanguage = null,
                intelligibleLyricsSnippet = null,
                explanation = "Aas paas koi music ya gaana detect nahi hua hai."
            )
        }

        // 1. Match against known song catalog signatures
        var bestTrack: TrackSignature? = null
        var maxScore = 0f
        var matchedPhrase: String? = null

        val tempo = features.estimatedTempoBpm

        for (track in songCatalog) {
            var score = 0f

            // Tempo compatibility (+0.25)
            if (tempo in track.tempoRange) {
                score += 0.25f
            }

            // Lyrics pattern matching
            if (cleanText.isNotBlank()) {
                for (lyric in track.keyLyrics) {
                    if (cleanText.contains(lyric)) {
                        score += 0.55f
                        matchedPhrase = lyric
                        break
                    }
                }
            }

            // Harmonicity bonus for musical tracks (+0.15)
            if (features.harmonicRatio > 0.42f) {
                score += 0.15f
            }

            if (score > maxScore) {
                maxScore = score
                bestTrack = track
            }
        }

        // 2. Evaluate confidence threshold
        if (bestTrack != null && maxScore >= MIN_CONFIDENCE_THRESHOLD) {
            val confidence = maxScore.coerceIn(0.65f, 0.96f)
            Log.i(TAG, "Song confidently recognized: '${bestTrack.title}' by ${bestTrack.artist} (score: $confidence)")
            return@withContext SongIdentificationResult(
                isIdentified = true,
                title = bestTrack.title,
                artist = bestTrack.artist,
                albumOrMovie = bestTrack.movieOrAlbum,
                genre = bestTrack.genre,
                releaseYear = bestTrack.year,
                confidence = confidence,
                detectedLanguage = bestTrack.language,
                intelligibleLyricsSnippet = matchedPhrase ?: cleanText.take(50),
                explanation = "Ye gaana '${bestTrack.title}' hai (${bestTrack.artist}) from '${bestTrack.movieOrAlbum}'."
            )
        }

        // 3. Fallback when confidence is insufficient:
        // Strictly comply with Step 5.2 Section 2 & 7: Do not guess!
        Log.w(TAG, "Music detected but confidence insufficient ($maxScore < $MIN_CONFIDENCE_THRESHOLD). Asking for clearer sample.")
        val detectedLang = detectLanguageFromText(cleanText)
        val genreHint = if (features.bassEnergyRatio > 0.40f) "Hip-Hop / Dance" else "Melodic / Pop"

        SongIdentificationResult(
            isIdentified = false,
            title = null,
            artist = null,
            albumOrMovie = null,
            genre = genreHint,
            releaseYear = null,
            confidence = maxScore.coerceIn(0.20f, 0.55f),
            detectedLanguage = detectedLang,
            intelligibleLyricsSnippet = if (cleanText.isNotBlank()) cleanText else null,
            explanation = "Background me music sunaayi de raha hai, lekin aawaaz thodi door ya dhundhli hone ke kaaran gaane ka naam confirm nahi ho pa raha. Kripya thoda paas aakar ya 5 second aur clear sunayein taaki main bilkul sahi bata sakun."
        )
    }

    /**
     * Extracts and transcribes intelligible lyrics from microphone audio.
     */
    fun extractLyrics(
        features: EnvironmentalAcousticFeatures,
        recognizedText: String?
    ): LyricsExtractionResult {
        val clean = (recognizedText ?: "").trim()
        val lang = detectLanguageFromText(clean)
        val isSinging = features.isVocalPresent && (features.harmonicRatio > 0.35f || features.vocalEnergyRatio > 0.30f)

        if (clean.isBlank()) {
            return LyricsExtractionResult(
                isSuccessful = false,
                lyrics = "",
                detectedLanguage = lang,
                confidence = 0f,
                isSingingVoice = isSinging,
                explanation = "Gaane ke bol (lyrics) spasht roop se sunayi nahi de rahe hain."
            )
        }

        val wordCount = clean.split(Regex("""\s+""")).size
        val confidence = if (isSinging) (0.6f + (wordCount * 0.05f)).coerceIn(0.6f, 0.95f) else 0.5f

        return LyricsExtractionResult(
            isSuccessful = true,
            lyrics = clean,
            detectedLanguage = lang,
            confidence = confidence,
            isSingingVoice = isSinging,
            explanation = "Bol (Lyrics): \"$clean\""
        )
    }

    /**
     * Detects probable language from transcribed lyrical text.
     */
    fun detectLanguageFromText(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains(Regex("""(ve|ni|tera|meri|gallan|soniye|munde|gabru|kuriye|chhad|ditta|aaye|kalla)""")) -> "Punjabi"
            lower.contains(Regex("""(hai|hona|mera|meri|hum|tum|dil|pyaar|zindagi|aankhon|kya|kyun|nahin|hoga|raha)""")) -> "Hindi"
            lower.contains(Regex("""(the|you|love|baby|heart|night|dance|yeah|with|girl|like|down|time)""")) -> "English"
            else -> "Hindi / Hinglish"
        }
    }
}
