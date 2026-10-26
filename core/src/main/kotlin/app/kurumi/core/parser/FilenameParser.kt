package app.kurumi.core.parser

import app.kurumi.core.model.MediaType

data class ParsedMedia(
    val title: String,
    val year: Int? = null,
    val isEpisodic: Boolean = false,
    val season: Int? = null,
    val episode: Int? = null,
    val endEpisode: Int? = null,
    val absoluteEpisode: Int? = null,
    val episodeTitle: String? = null,
    val resolution: String? = null,
    val releaseGroup: String? = null,
) {
    /** Normalized key for grouping episodes of the same show together. */
    val seriesKey: String
        get() = buildString {
            append(title.lowercase().replace(NON_ALNUM_REGEX, ""))
            if (year != null) append(':').append(year)
        }

    companion object {
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
    }
}

/**
 * Parses scene, P2P, anime fansub, and folder-organized media filenames into structured [ParsedMedia].
 *
 * Pure Kotlin (no Android dependencies) so it runs identically on Android and Desktop.
 */
object FilenameParser {

    private val VIDEO_EXTENSIONS = setOf(
        "mkv", "mp4", "m4v", "avi", "mov", "webm", "ts", "m2ts", "wmv", "flv",
    )

    // Leading fansub group: [SubsPlease], [Erai-raws], [Coalgirls], etc.
    private val LEADING_GROUP_REGEX = Regex("""^\s*\[([^\[\]]{1,32})][\s._-]*""")

    // Trailing CRC32 hex in brackets: [A1B2C3D4]
    private val CRC_REGEX = Regex("""\[[0-9A-Fa-f]{8}]""")

    // Resolution tokens: 2160p, 1080p, 720p, 480p, 1920x1080, 3840x2160, 4K (allowing _ as delimiter)
    private val RESOLUTION_REGEX = Regex(
        """(?i)(?<![a-z0-9])(2160p|1080p|720p|576p|480p|4k|uhd|1920x1080|3840x2160|1280x720)(?![a-z0-9])""",
    )

    // S02E05, S01E01E02, S01E01-E02, S09E203-E204-E205, S01E01-02, S01.E05
    private val SXXEXX_REGEX = Regex(
        """(?i)(?:^|[\s._\-\[(])S(\d{1,2})[\s._-]*E(\d{1,4})(?:(?:[\s._-]*(?:E|-E?|~)\d{1,4})*[\s._-]*(?:E|-E?|~)(\d{1,4}))?(?:v\d+)?(?=$|[\s._\])\-])""",
    )

    // 1x05, 02x12 (avoiding 1920x1080 by restricting season <= 99 and episode <= 999)
    private val X_EPISODE_REGEX = Regex(
        """(?i)(?:^|[\s._\-\[(])(\d{1,2})x(\d{1,3})(?:-(\d{1,3}))?(?=$|[\s._\])\-])""",
    )

    // "Season 2 Episode 5" / "Season 02 - Episode 05"
    private val SEASON_EPISODE_WORDS_REGEX = Regex(
        """(?i)\bSeason[\s._-]*(\d{1,2})[\s._,-]*Episode[\s._-]*(\d{1,4})\b""",
    )

    // Inline season markers inside anime titles: "2nd Season", "Season 3", "(Season 3)", "S2"
    private val INLINE_SEASON_REGEX = Regex(
        """(?i)(?:[\s._\-(]+)(?:(\d{1,2})(?:st|nd|rd|th)[\s._-]+Season|Season[\s._-]+(\d{1,2})|S(\d{1,2}))[\s._\-)]*""",
    )

    // Anime dash episode: "Title - 05", "Title - 05v2", "Title - 1089", "Title - 01-02"
    // Must follow " - " or "_-_" so hyphenated words like "Spider-Man" or "86 - Eighty Six" aren't confused.
    private val ANIME_DASH_EP_REGEX = Regex(
        """(?i)^(.+?)\s+-\s+(?:Ep(?:isode)?[\s._-]*)?(\d{1,4})(?:v\d+)?(?:-(\d{1,4}))?(?=$|\s|\[|\(|-\s)""",
    )

    // Underscore-separated fansub: "Toradora!_05_(...)"
    private val UNDERSCORE_ANIME_EP_REGEX = Regex(
        """^([A-Za-z0-9!;',.\s_-]+?)_(\d{2,3})(?:v\d+)?_(?=\(|\[|$)""",
    )

    // Standalone episode file inside a show/season folder:
    // "Episode 5", "Episode 05 - Title", "E05 - Title", "05 - Title", "05"
    private val STANDALONE_EP_WORD_REGEX = Regex(
        """(?i)^(?:Ep(?:isode)?|E)[\s._-]*(\d{1,4})(?:[\s._-]+(.+))?$""",
    )
    private val STANDALONE_EP_NUM_REGEX = Regex(
        """^(\d{1,3})(?:v\d+)?(?:[\s._-]+(.+))?$""",
    )

    // Folder season name: "Season 2", "Season 02", "S02", "Book 2 Earth", "Specials"
    private val FOLDER_SEASON_REGEX = Regex(
        """(?i)^(?:Season|Series|Book|Part|S)[\s._-]*(\d{1,2})\b""",
    )

    // Year in parentheses "(2019)" or standalone "1920..2039"
    private val PAREN_YEAR_REGEX = Regex("""\((\b(?:19\d{2}|20[0-3]\d)\b)\)""")
    private val YEAR_TOKEN_REGEX = Regex("""\b(19\d{2}|20[0-3]\d)\b""")

    // Known technical/quality/source/codec/audio/edition tags where the title definitely ends.
    private val TECH_STOP_TAGS = setOf(
        // Resolutions
        "2160p", "1080p", "1080i", "720p", "576p", "480p", "4k", "uhd", "fhd", "hd",
        "1920x1080", "3840x2160", "1280x720",
        // Sources
        "bluray", "blu-ray", "bdrip", "brrip", "bdremux", "remux", "bd",
        "web-dl", "webdl", "webrip", "web", "hdtv", "pdtv", "dvdrip", "dvd", "hdrip", "cam", "ts",
        "amzn", "nf", "atvp", "dsnp", "hmax", "max", "pcok", "hulu", "cr", "crunchyroll", "bglobal",
        // Video codecs / HDR
        "x264", "x265", "h264", "h265", "hevc", "avc", "av1", "xvid", "divx", "mpeg2", "vc1",
        "10bit", "10-bit", "8bit", "hdr", "hdr10", "hdr10+", "dv", "dovi", "dolby",
        // Audio
        "aac", "ac3", "eac3", "ddp5", "dd5", "ddp2", "dd2", "ddp", "dd", "dts", "dts-hd", "dtshd",
        "truehd", "atmos", "flac", "mp3", "opus", "pcm", "lpcm",
        "dual", "dual-audio", "multi", "multi-audio", " multi-subs", "multisub", "dubbed", "subbed",
        // Editions / flags
        "proper", "repack", "rerip", "extended", "unrated", "remastered", "directors", "director's",
        "theatrical", "imax", "open", "matte", "criterion", "internal", "limited", "complete",
        "yify", "yts",
        // Languages
        "japanese", "english", "eng", "jpn", "jap", "ita", "ger", "fre", "spa", "rus", "kor", "chi",
    )

    // Bracket content that is purely technical metadata (not part of title)
    private val BRACKET_BLOCK_REGEX = Regex("""\[([^\[\]]*)]|\(([^()]*)\)""")

    fun parse(
        fileName: String,
        folderPath: List<String> = emptyList(),
        sectionType: MediaType? = null,
    ): ParsedMedia {
        val rawStem = stripVideoExtension(fileName).trim()
        var working = rawStem

        // 1. Extract leading fansub group: [SubsPlease], [Erai-raws], etc.
        var releaseGroup: String? = null
        val leadingGroupMatch = LEADING_GROUP_REGEX.find(working)
        if (leadingGroupMatch != null) {
            val candidate = leadingGroupMatch.groupValues[1].trim()
            if (!isTechBracket(candidate)) {
                releaseGroup = candidate
                working = working.substring(leadingGroupMatch.range.last + 1).trim()
            }
        }

        // 2. Remove CRC32 hashes like [A1B2C3D4]
        working = CRC_REGEX.replace(working, " ").trim()

        // 3. Detect resolution anywhere in original stem
        val resolution = normalizeResolution(RESOLUTION_REGEX.find(rawStem)?.groupValues?.get(1))

        // 4. Detect folder context (Show folder / Season folder)
        val folderContext = parseFolderContext(folderPath)

        // 5. Try explicit SxxExx / 1x05 / Season X Episode Y patterns first
        val sxxexx = SXXEXX_REGEX.find(working)
            ?: X_EPISODE_REGEX.find(working)
            ?: SEASON_EPISODE_WORDS_REGEX.find(working)

        if (sxxexx != null) {
            val season = sxxexx.groupValues[1].toInt()
            val episode = sxxexx.groupValues[2].toInt()
            val endEp = sxxexx.groupValues.getOrNull(3)?.takeIf { it.isNotEmpty() }?.toIntOrNull()
            val before = working.substring(0, sxxexx.range.first)
            val after = working.substring(sxxexx.range.last + 1)

            val (rawTitle, titleYear) = extractTitleAndYear(before, isEpisodic = true)
            val finalTitle = rawTitle.ifBlank { folderContext.showTitle ?: cleanTitleText(rawStem) }
            val finalYear = titleYear ?: folderContext.showYear
            val epTitle = extractEpisodeTitle(after, finalTitle)
            val group = releaseGroup ?: extractTrailingGroup(after)

            return ParsedMedia(
                title = finalTitle,
                year = finalYear,
                isEpisodic = true,
                season = season,
                episode = episode,
                endEpisode = endEp,
                episodeTitle = epTitle,
                resolution = resolution,
                releaseGroup = group,
            )
        }

        // 6. Try Anime / Fansub dash episode pattern: "Title - 05 (1080p)" or "Title 2nd Season - 05"
        val animeDash = matchAnimeDashEpisode(working)
        if (animeDash != null) {
            val (rawBeforeDash, epNum, endEpNum, afterDash) = animeDash
            val (strippedSeasonTitle, inlineSeason) = extractInlineSeason(rawBeforeDash)
            val (cleanShowTitle, showYear) = extractTitleAndYear(strippedSeasonTitle, isEpisodic = true)
            val finalTitle = cleanShowTitle.ifBlank { folderContext.showTitle ?: strippedSeasonTitle.trim() }
            val season = inlineSeason ?: folderContext.season ?: 1
            val epTitle = extractEpisodeTitle(afterDash, finalTitle)
            return ParsedMedia(
                title = finalTitle,
                year = showYear ?: folderContext.showYear,
                isEpisodic = true,
                season = season,
                episode = epNum,
                endEpisode = endEpNum,
                absoluteEpisode = if (inlineSeason == null && folderContext.season == null) epNum else null,
                episodeTitle = epTitle,
                resolution = resolution,
                releaseGroup = releaseGroup ?: extractTrailingGroup(afterDash),
            )
        }

        // 7. Try underscore-separated fansub: "Toradora!_05_(1920x1080...)"
        val underscoreMatch = UNDERSCORE_ANIME_EP_REGEX.find(working)
        if (underscoreMatch != null) {
            val titlePart = underscoreMatch.groupValues[1].replace('_', ' ').trim()
            val epNum = underscoreMatch.groupValues[2].toInt()
            val (strippedSeasonTitle, inlineSeason) = extractInlineSeason(titlePart)
            return ParsedMedia(
                title = cleanTitleText(strippedSeasonTitle),
                year = folderContext.showYear,
                isEpisodic = true,
                season = inlineSeason ?: folderContext.season ?: 1,
                episode = epNum,
                absoluteEpisode = epNum,
                resolution = resolution,
                releaseGroup = releaseGroup,
            )
        }

        // 8. Standalone episode filename inside a Show/Season folder:
        //    e.g. "Season 2/Episode 5.mkv", "Show/Season 1/07 - Review.mkv", "Show/05.mkv"
        val hasEpisodicFolder = folderContext.season != null ||
            (folderContext.showTitle != null && sectionType?.defaultEpisodic != false)
        if (hasEpisodicFolder) {
            val standalone = parseStandaloneEpisode(working)
            if (standalone != null) {
                val (epNum, rawEpTitle) = standalone
                val showTitle = folderContext.showTitle ?: "Unknown Show"
                val epTitle = rawEpTitle?.let { extractEpisodeTitle(it, showTitle) }
                return ParsedMedia(
                    title = showTitle,
                    year = folderContext.showYear,
                    isEpisodic = true,
                    season = folderContext.season ?: 1,
                    episode = epNum,
                    episodeTitle = epTitle,
                    resolution = resolution,
                    releaseGroup = releaseGroup,
                )
            }
        }

        // 9. Otherwise: Movie (or standalone single file)
        val (movieTitle, movieYear) = extractTitleAndYear(working, isEpisodic = false)
        val finalTitle = movieTitle.ifBlank { folderContext.showTitle ?: cleanTitleText(working) }
        val finalYear = movieYear ?: folderContext.showYear
        val group = releaseGroup ?: extractTrailingGroup(working)

        return ParsedMedia(
            title = finalTitle,
            year = finalYear,
            isEpisodic = false,
            resolution = resolution,
            releaseGroup = group,
        )
    }

    private data class AnimeDashMatch(
        val beforeDash: String,
        val episode: Int,
        val endEpisode: Int?,
        val afterDash: String,
    )

    /**
     * Matches `Title - 05 ...` while avoiding titles that naturally contain ` - Number` like
     * `86 - Eighty Six`.
     */
    private fun matchAnimeDashEpisode(working: String): AnimeDashMatch? {
        // Strip bracketed/parenthesized tech tails from a copy to find the last " - NN" before tech tags
        val match = ANIME_DASH_EP_REGEX.find(working) ?: return null
        val before = match.groupValues[1].trim()
        val epStr = match.groupValues[2]
        val endEpStr = match.groupValues[3].takeIf { it.isNotEmpty() }
        val after = working.substring(match.range.last + 1).trim()

        val ep = epStr.toIntOrNull() ?: return null
        // Reject years (e.g. "Movie - 2019") unless explicitly preceded by Ep
        if (ep in 1900..2099 && !working.contains(Regex("(?i)-\\s*Ep"))) return null

        // Check if there is ANOTHER " - DD" later in the string (e.g., "Shingeki no Kyojin - The Final Season - 12"
        // or "Kaguya-sama - Love is War (Season 3) - 04")
        val RestDashRegex = Regex("""^-\s*(.+?)\s+-\s+(\d{1,4})(?:v\d+)?(?:-(\d{1,4}))?(?=$|\s|\[|\(|-\s)""")
        val restWithLeading = working.substring(before.length).trim()
        val nested = RestDashRegex.find(restWithLeading)
        if (nested != null) {
            val midPart = nested.groupValues[1].trim()
            val nestedEp = nested.groupValues[2].toIntOrNull()
            val nestedEnd = nested.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull()
            if (nestedEp != null && nestedEp !in 1900..2099) {
                val combinedBefore = "$before - $midPart"
                val nestedAfter = restWithLeading.substring(nested.range.last + 1).trim()
                return AnimeDashMatch(combinedBefore, nestedEp, nestedEnd, nestedAfter)
            }
        }

        return AnimeDashMatch(before, ep, endEpStr?.toIntOrNull(), after)
    }

    private fun extractInlineSeason(rawTitle: String): Pair<String, Int?> {
        val m = INLINE_SEASON_REGEX.find(rawTitle) ?: return rawTitle to null
        val season = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toIntOrNull() ?: return rawTitle to null
        val cleaned = (rawTitle.substring(0, m.range.first) + " " + rawTitle.substring(m.range.last + 1)).trim()
        return cleaned to season
    }

    private data class FolderContext(
        val showTitle: String? = null,
        val showYear: Int? = null,
        val season: Int? = null,
    )

    private fun parseFolderContext(folderPath: List<String>): FolderContext {
        if (folderPath.isEmpty()) return FolderContext()
        var season: Int? = null
        var showFolder: String? = null

        for (segment in folderPath.asReversed()) {
            val trimmed = segment.trim()
            if (trimmed.equals("Specials", ignoreCase = true) || trimmed.equals("OVA", ignoreCase = true)) {
                if (season == null) season = 0
                continue
            }
            val seasonMatch = FOLDER_SEASON_REGEX.find(trimmed)
            if (seasonMatch != null && trimmed.length <= 24) {
                if (season == null) season = seasonMatch.groupValues[1].toIntOrNull()
                continue
            }
            if (showFolder == null) {
                showFolder = trimmed
            }
        }

        if (showFolder == null) return FolderContext(season = season)
        val (title, year) = extractTitleAndYear(showFolder, isEpisodic = true)
        return FolderContext(
            showTitle = title.ifBlank { cleanTitleText(showFolder) },
            showYear = year,
            season = season,
        )
    }

    private fun parseStandaloneEpisode(working: String): Pair<Int, String?>? {
        val stripped = stripBracketBlocks(working).trim()
        STANDALONE_EP_WORD_REGEX.matchEntire(stripped)?.let { m ->
            val ep = m.groupValues[1].toIntOrNull() ?: return@let
            val title = m.groupValues[2].takeIf { it.isNotBlank() }
            return ep to title
        }
        STANDALONE_EP_NUM_REGEX.matchEntire(stripped)?.let { m ->
            val ep = m.groupValues[1].toIntOrNull() ?: return@let
            // Don't treat a 4-digit year movie like "1917" as episode 1917
            if (ep >= 1900) return null
            val title = m.groupValues[2].takeIf { it.isNotBlank() }
            return ep to title
        }
        return null
    }

    /**
     * Extracts `(cleanTitle, releaseYear)` from the prefix of a filename before episode/tech tags.
     *
     * Handles movies whose title IS a year/number (`1917`, `2001 A Space Odyssey`, `Blade Runner 2049`)
     * by never consuming the first token as a release year if another year or title follows.
     */
    private fun extractTitleAndYear(raw: String, isEpisodic: Boolean): Pair<String, Int?> {
        var text = raw.trim()

        // 1. Check for explicit parenthesized year like "(2016)" or "(1988)"
        val parenYears = PAREN_YEAR_REGEX.findAll(text).toList()
        if (parenYears.isNotEmpty()) {
            val lastParen = parenYears.last()
            val year = lastParen.groupValues[1].toInt()
            val beforeParen = text.substring(0, lastParen.range.first)
            val cleaned = cleanTitleText(stripBracketBlocks(beforeParen))
            if (cleaned.isNotBlank()) {
                return cleaned to year
            }
        }

        // 2. Remove bracketed/parenthesized blocks that contain tech info
        text = stripBracketBlocks(text)

        // 3. Tokenize by '.', '_', or whitespace (preserving internal hyphens like "Spider-Man" or "H.264")
        val normalized = normalizeH264Tokens(text)
        val rawTokens = normalized.split(Regex("""[\s._]+""")).filter { it.isNotBlank() }
        if (rawTokens.isEmpty()) return "" to null

        // Find where technical tags begin
        var techStartIndex = rawTokens.size
        for (i in rawTokens.indices) {
            val tokenClean = rawTokens[i].lowercase().trim('(', ')', '[', ']', '-', ',')
            // Also check before `-GRP` suffix, e.g. `x265-GRP`
            val tokenPrefix = tokenClean.substringBefore('-')
            if (i > 0 && (tokenClean in TECH_STOP_TAGS || tokenPrefix in TECH_STOP_TAGS)) {
                techStartIndex = i
                break
            }
        }

        val candidateTokens = rawTokens.subList(0, techStartIndex).toMutableList()
        if (candidateTokens.isEmpty()) {
            return cleanTitleText(rawTokens.first()) to null
        }

        // Look for a 4-digit release year at the end of candidateTokens (or right before techStartIndex).
        // Never consume index 0 as the release year! (Protects "1917.2019", "2001.A.Space.Odyssey.1968")
        var year: Int? = null
        for (i in candidateTokens.lastIndex downTo 1) {
            val tok = candidateTokens[i].trim('(', ')', '[', ']')
            val y = tok.toIntOrNull()
            if (y != null && y in 1920..2039) {
                // In movie filenames, the release year is normally the last token before tech tags
                // (or the very last token). For TV shows ("Doctor.Who.2005"), it's also at the end of the show name.
                if (i == candidateTokens.lastIndex || !isEpisodic) {
                    year = y
                    candidateTokens.subList(i, candidateTokens.size).clear()
                    break
                }
            }
        }

        val title = cleanTitleText(candidateTokens.joinToString(" "))
        return title to year
    }

    private fun extractEpisodeTitle(afterEpisodeMarker: String, showTitle: String): String? {
        val stripped = stripBracketBlocks(afterEpisodeMarker)
        val normalized = normalizeH264Tokens(stripped)
        val tokens = normalized.split(Regex("""[\s._]+""")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null

        val epTokens = mutableListOf<String>()
        for (token in tokens) {
            val clean = token.lowercase().trim('-', '(', ')', '[', ']', ':')
            if (clean.isEmpty()) continue
            val prefix = clean.substringBefore('-')
            if (clean in TECH_STOP_TAGS || prefix in TECH_STOP_TAGS || RESOLUTION_REGEX.matches(clean)) {
                break
            }
            epTokens += token
        }

        val candidate = epTokens.joinToString(" ").trim('-', ' ', ':', '.')
        if (candidate.isBlank() || candidate.equals(showTitle, ignoreCase = true)) return null
        return candidate
    }

    private fun extractTrailingGroup(text: String): String? {
        val withoutCrc = CRC_REGEX.replace(text, "").trim()
        val withoutBrackets = stripBracketBlocks(withoutCrc).trim()
        val lastDash = withoutBrackets.lastIndexOf('-')
        if (lastDash <= 0 || lastDash == withoutBrackets.lastIndex) return null
        val group = withoutBrackets.substring(lastDash + 1).trim()
        // Avoid matching audio/codec suffixes like "DTS-HD", "WEB-DL", "10-bit", "x264", "5.1"
        if (group.length !in 2..18) return null
        if (group.lowercase() in setOf("dl", "hd", "ma", "bit", "rip", "audio", "subs", "sub")) return null
        if (!group.all { it.isLetterOrDigit() }) return null
        return group
    }

    private fun stripBracketBlocks(input: String): String =
        BRACKET_BLOCK_REGEX.replace(input) { m ->
            val content = (m.groupValues[1].ifEmpty { m.groupValues[2] }).trim()
            // Keep parenthesized years out of tech stripping if needed; already handled before calling this
            if (isTechBracket(content) || PAREN_YEAR_REGEX.matches(m.value)) " " else " "
        }

    private fun isTechBracket(content: String): Boolean {
        val tokens = content.lowercase().split(Regex("""[\s._,\-/]+""")).filter { it.isNotBlank() }
        return tokens.any { it in TECH_STOP_TAGS || RESOLUTION_REGEX.matches(it) }
    }

    private fun normalizeH264Tokens(input: String): String =
        input
            .replace(Regex("(?i)\\b(?:\\d{1,2}(?:st|nd|rd|th)[\\s._-]+)?anniversary(?:[\\s._-]+edition)?\\b"), " ")
            .replace(Regex("(?i)\\b(?:special|collector'?s|ultimate|deluxe)[\\s._-]+edition\\b"), " ")
            .replace(Regex("(?i)\\bdirector'?s[\\s._-]+cut\\b"), " ")
            .replace(Regex("(?i)\\bH\\.264\\b"), "H264")
            .replace(Regex("(?i)\\bH\\.265\\b"), "H265")
            .replace(Regex("(?i)\\bDDP?\\.?5\\.1\\b"), "DDP5")
            .replace(Regex("(?i)\\bAAC\\.?2\\.0\\b"), "AAC")
            .replace(Regex("(?i)\\b5\\.1\\b"), " ")
            .replace(Regex("(?i)\\b7\\.1\\b"), " ")
            .replace(Regex("(?i)\\b2\\.0\\b"), " ")

    private fun normalizeResolution(raw: String?): String? = when (raw?.lowercase()) {
        null -> null
        "3840x2160", "4k", "uhd" -> "2160p"
        "1920x1080" -> "1080p"
        "1280x720" -> "720p"
        else -> raw.lowercase()
    }

    private fun cleanTitleText(raw: String): String =
        raw.replace('_', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.', '-', ':')

    fun stripVideoExtension(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        if (dot <= 0) return fileName
        val ext = fileName.substring(dot + 1).lowercase()
        return if (ext in VIDEO_EXTENSIONS) fileName.substring(0, dot) else fileName
    }
}
