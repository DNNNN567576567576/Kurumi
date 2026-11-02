package app.kurumi.core.parser

import app.kurumi.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FilenameParserTest {

    // =========================================================================
    // 1. Movies (15 realistic scene / P2P / remux / anime film filenames)
    // =========================================================================

    @Test
    fun `01 standard scene movie with x265 and group`() {
        val p = FilenameParser.parse("Movie.Name.2019.1080p.BluRay.x265-GRP.mkv")
        assertFalse(p.isEpisodic)
        assertEquals("Movie Name", p.title)
        assertEquals(2019, p.year)
        assertEquals("1080p", p.resolution)
        assertEquals("GRP", p.releaseGroup)
    }

    @Test
    fun `02 4K UHD movie with HDR and DTS-HD`() {
        val p = FilenameParser.parse("The.Dark.Knight.2008.2160p.UHD.BluRay.x265.10bit.HDR.DTS-HD.MA.5.1-SWTYBLZ.mkv")
        assertFalse(p.isEpisodic)
        assertEquals("The Dark Knight", p.title)
        assertEquals(2008, p.year)
        assertEquals("2160p", p.resolution)
        assertEquals("SWTYBLZ", p.releaseGroup)
    }

    @Test
    fun `03 movie with parenthesized year and bracketed tech block`() {
        val p = FilenameParser.parse("Inception (2010) [1080p BluRay x265 HEVC 10bit AAC 5.1 Tigole].mkv")
        assertFalse(p.isEpisodic)
        assertEquals("Inception", p.title)
        assertEquals(2010, p.year)
        assertEquals("1080p", p.resolution)
    }

    @Test
    fun `04 movie with year-like number in title - Blade Runner 2049`() {
        val p = FilenameParser.parse("Blade.Runner.2049.2017.1080p.BluRay.x264-SPARKS.mkv")
        assertFalse(p.isEpisodic)
        assertEquals("Blade Runner 2049", p.title)
        assertEquals(2017, p.year)
        assertEquals("1080p", p.resolution)
        assertEquals("SPARKS", p.releaseGroup)
    }

    @Test
    fun `05 movie starting with a year in title - 2001 A Space Odyssey`() {
        val p = FilenameParser.parse("2001.A.Space.Odyssey.1968.REMASTERED.1080p.BluRay.x264-CHD.mkv")
        assertFalse(p.isEpisodic)
        assertEquals("2001 A Space Odyssey", p.title)
        assertEquals(1968, p.year)
    }

    @Test
    fun `06 numeric movie title - 1917`() {
        val p = FilenameParser.parse("1917.2019.1080p.WEBRip.x264-RARBG.mp4")
        assertFalse(p.isEpisodic)
        assertEquals("1917", p.title)
        assertEquals(2019, p.year)
        assertEquals("RARBG", p.releaseGroup)
    }

    @Test
    fun `07 hyphenated movie title - Spider-Man Across the Spider-Verse`() {
        val p = FilenameParser.parse("Spider-Man.Across.the.Spider-Verse.2023.1080p.AMZN.WEB-DL.DDP5.1.H.264-FLUX.mkv")
        assertFalse(p.isEpisodic)
        assertEquals("Spider-Man Across the Spider-Verse", p.title)
        assertEquals(2023, p.year)
        assertEquals("1080p", p.resolution)
        assertEquals("FLUX", p.releaseGroup)
    }

    @Test
    fun `08 extended edition movie - Lord of the Rings`() {
        val p = FilenameParser.parse(
            "The.Lord.of.the.Rings.The.Fellowship.of.the.Ring.2001.EXTENDED.1080p.BluRay.x265-RARBG.mkv",
        )
        assertFalse(p.isEpisodic)
        assertEquals("The Lord of the Rings The Fellowship of the Ring", p.title)
        assertEquals(2001, p.year)
    }

    @Test
    fun `09 movie with language tag before resolution - Spirited Away`() {
        val p = FilenameParser.parse("Spirited.Away.2001.JAPANESE.1080p.BluRay.H264.AAC-VXT.mp4")
        assertFalse(p.isEpisodic)
        assertEquals("Spirited Away", p.title)
        assertEquals(2001, p.year)
    }

    @Test
    fun `10 movie with spaces and parenthesized year - Your Name`() {
        val p = FilenameParser.parse("Your Name (2016) 1080p BluRay x264 Dual Audio.mkv")
        assertFalse(p.isEpisodic)
        assertEquals("Your Name", p.title)
        assertEquals(2016, p.year)
    }

    @Test
    fun `11 Dolby Vision WEB-DL movie`() {
        val p = FilenameParser.parse(
            "Everything.Everywhere.All.at.Once.2022.2160p.WEB-DL.DDP5.1.Atmos.DV.x265-SMURF.mkv",
        )
        assertFalse(p.isEpisodic)
        assertEquals("Everything Everywhere All at Once", p.title)
        assertEquals(2022, p.year)
        assertEquals("2160p", p.resolution)
    }

    @Test
    fun `12 fansub anime movie with CRC32 - Kimi no Na wa`() {
        val p = FilenameParser.parse("[Coalgirls] Kimi no Na wa. (2016) [1080p Blu-Ray FLAC] [11223344].mkv")
        assertFalse(p.isEpisodic)
        assertEquals("Kimi no Na wa", p.title)
        assertEquals(2016, p.year)
        assertEquals("Coalgirls", p.releaseGroup)
        assertEquals("1080p", p.resolution)
    }

    @Test
    fun `13 fansub anime movie with 1920x1080 - Akira`() {
        val p = FilenameParser.parse("[ReinForce] Akira (1988) (BDRip 1920x1080 x264 FLAC).mkv")
        assertFalse(p.isEpisodic)
        assertEquals("Akira", p.title)
        assertEquals(1988, p.year)
        assertEquals("ReinForce", p.releaseGroup)
        assertEquals("1080p", p.resolution)
    }

    @Test
    fun `14 movie inheriting year from parent folder`() {
        val p = FilenameParser.parse(
            fileName = "Dune.Part.Two.1080p.WEB-DL.mkv",
            folderPath = listOf("Dune Part Two (2024)"),
            sectionType = MediaType.MOVIE,
        )
        assertFalse(p.isEpisodic)
        assertEquals("Dune Part Two", p.title)
        assertEquals(2024, p.year)
    }

    @Test
    fun `15 movie with number in title - District 9`() {
        val p = FilenameParser.parse("District.9.2009.1080p.BluRay.x264-EbP.mkv")
        assertFalse(p.isEpisodic)
        assertEquals("District 9", p.title)
        assertEquals(2009, p.year)
    }

    // =========================================================================
    // 2. TV Shows & Cartoons (12 realistic filenames)
    // =========================================================================

    @Test
    fun `16 standard TV episode S02E05 with episode title`() {
        val p = FilenameParser.parse("Breaking.Bad.S02E05.Breakage.1080p.BluRay.x264-ROVERS.mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Breaking Bad", p.title)
        assertEquals(2, p.season)
        assertEquals(5, p.episode)
        assertEquals("Breakage", p.episodeTitle)
        assertEquals("1080p", p.resolution)
        assertEquals("ROVERS", p.releaseGroup)
    }

    @Test
    fun `17 TV episode 2160p WEB-DL - The Last of Us`() {
        val p = FilenameParser.parse(
            "The.Last.of.Us.S01E03.Long.Long.Time.2160p.HMAX.WEB-DL.DDP5.1.Atmos.DV.HEVC-FLUX.mkv",
        )
        assertTrue(p.isEpisodic)
        assertEquals("The Last of Us", p.title)
        assertEquals(1, p.season)
        assertEquals(3, p.episode)
        assertEquals("Long Long Time", p.episodeTitle)
        assertEquals("2160p", p.resolution)
    }

    @Test
    fun `18 multi-episode S04E01E02 - The Office US`() {
        val p = FilenameParser.parse("The.Office.US.S04E01E02.Fun.Run.1080p.AMZN.WEB-DL.DDP5.1.H.264-NTb.mkv")
        assertTrue(p.isEpisodic)
        assertEquals("The Office US", p.title)
        assertEquals(4, p.season)
        assertEquals(1, p.episode)
        assertEquals(2, p.endEpisode)
        assertEquals("Fun Run", p.episodeTitle)
    }

    @Test
    fun `19 multi-episode S02E14-E15 - Avatar The Last Airbender`() {
        val p = FilenameParser.parse(
            "Avatar.The.Last.Airbender.S02E14-E15.City.of.Walls.and.Secrets.1080p.BluRay.x264.mkv",
        )
        assertTrue(p.isEpisodic)
        assertEquals("Avatar The Last Airbender", p.title)
        assertEquals(2, p.season)
        assertEquals(14, p.episode)
        assertEquals(15, p.endEpisode)
        assertEquals("City of Walls and Secrets", p.episodeTitle)
    }

    @Test
    fun `20 TV show with disambiguating year - Doctor Who 2005`() {
        val p = FilenameParser.parse("Doctor.Who.2005.S04E08.Silence.in.the.Library.1080p.BluRay.x264-SHORTBREHD.mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Doctor Who", p.title)
        assertEquals(2005, p.year)
        assertEquals(4, p.season)
        assertEquals(8, p.episode)
        assertEquals("Silence in the Library", p.episodeTitle)
    }

    @Test
    fun `21 dot-separated S01_E09 - Severance`() {
        val p = FilenameParser.parse("Severance.S01.E09.The.We.We.Are.1080p.ATVP.WEB-DL.DDP5.1.Atmos.H.264-FLUX.mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Severance", p.title)
        assertEquals(1, p.season)
        assertEquals(9, p.episode)
        assertEquals("The We We Are", p.episodeTitle)
    }

    @Test
    fun `22 1x01 episode format - Friends`() {
        val p = FilenameParser.parse("Friends.1x01.The.One.Where.Monica.Gets.a.Roommate.720p.BluRay.x264.mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Friends", p.title)
        assertEquals(1, p.season)
        assertEquals(1, p.episode)
        assertEquals("720p", p.resolution)
    }

    @Test
    fun `23 spelled out Season 1 Episode 4 - True Detective`() {
        val p = FilenameParser.parse("True.Detective.Season.1.Episode.4.Who.Goes.There.1080p.BluRay.mkv")
        assertTrue(p.isEpisodic)
        assertEquals("True Detective", p.title)
        assertEquals(1, p.season)
        assertEquals(4, p.episode)
        assertEquals("Who Goes There", p.episodeTitle)
    }

    @Test
    fun `24 cartoon episode - Rick and Morty`() {
        val p = FilenameParser.parse("Rick.and.Morty.S03E07.The.Ricklantis.Mixup.1080p.BluRay.x264-ROVERS.mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Rick and Morty", p.title)
        assertEquals(3, p.season)
        assertEquals(7, p.episode)
        assertEquals("The Ricklantis Mixup", p.episodeTitle)
    }

    @Test
    fun `25 cartoon episode - Gravity Falls`() {
        val p = FilenameParser.parse("Gravity Falls S02E11 Not What He Seems (1080p WEB-DL x265).mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Gravity Falls", p.title)
        assertEquals(2, p.season)
        assertEquals(11, p.episode)
        assertEquals("Not What He Seems", p.episodeTitle)
    }

    @Test
    fun `26 show with spaces and hyphen separator`() {
        val p = FilenameParser.parse("Succession - S04E03 - Connor's Wedding [1080p WEB-DL HEVC].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Succession", p.title)
        assertEquals(4, p.season)
        assertEquals(3, p.episode)
        assertEquals("Connor's Wedding", p.episodeTitle)
    }

    @Test
    fun `27 lowercase s01e05 scene television release`() {
        val p = FilenameParser.parse("andor.s01e12.rix.road.2160p.dsnp.web-dl.ddp5.1.atmos.dv.hevc-flux.mkv")
        assertTrue(p.isEpisodic)
        assertEquals("andor", p.title)
        assertEquals(1, p.season)
        assertEquals(12, p.episode)
        assertEquals("rix road", p.episodeTitle)
    }

    // =========================================================================
    // 3. Anime & Bracketed Fansub Names (12 realistic filenames)
    // =========================================================================

    @Test
    fun `28 SubsPlease standard anime release`() {
        val p = FilenameParser.parse("[SubsPlease] Sousou no Frieren - 05 (1080p) [A1B2C3D4].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Sousou no Frieren", p.title)
        assertEquals(1, p.season)
        assertEquals(5, p.episode)
        assertEquals(5, p.absoluteEpisode)
        assertEquals("SubsPlease", p.releaseGroup)
        assertEquals("1080p", p.resolution)
    }

    @Test
    fun `29 Erai-raws 2nd Season anime release`() {
        val p = FilenameParser.parse("[Erai-raws] Jujutsu Kaisen 2nd Season - 05 [1080p][Multiple Subtitle][8F3C1B2A].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Jujutsu Kaisen", p.title)
        assertEquals(2, p.season)
        assertEquals(5, p.episode)
        assertEquals("Erai-raws", p.releaseGroup)
        assertEquals("1080p", p.resolution)
    }

    @Test
    fun `30 anime with subtitle dash before episode number - Attack on Titan`() {
        val p = FilenameParser.parse("[SubsPlease] Shingeki no Kyojin - The Final Season - 12 (1080p) [1234ABCD].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Shingeki no Kyojin - The Final Season", p.title)
        assertEquals(1, p.season)
        assertEquals(12, p.episode)
    }

    @Test
    fun `31 4-digit absolute episode anime - One Piece`() {
        val p = FilenameParser.parse("[HorribleSubs] One Piece - 1089 [1080p].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("One Piece", p.title)
        assertEquals(1, p.season)
        assertEquals(1089, p.episode)
        assertEquals(1089, p.absoluteEpisode)
        assertEquals("HorribleSubs", p.releaseGroup)
    }

    @Test
    fun `32 anime with number in title and S02E05 - Mob Psycho 100`() {
        val p = FilenameParser.parse("[Judas] Mob Psycho 100 - S02E05 [1080p][HEVC x265 10bit][Multi-Subs].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Mob Psycho 100", p.title)
        assertEquals(2, p.season)
        assertEquals(5, p.episode)
        assertEquals("Judas", p.releaseGroup)
    }

    @Test
    fun `33 anime starting with number and hyphen - 86 Eighty Six`() {
        val p = FilenameParser.parse("[EMBER] 86 - Eighty Six (2021) - S01E09 [1080p] [Dual Audio] [HEVC WEBRip].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("86 - Eighty Six", p.title)
        assertEquals(2021, p.year)
        assertEquals(1, p.season)
        assertEquals(9, p.episode)
        assertEquals("EMBER", p.releaseGroup)
    }

    @Test
    fun `34 underscore-separated fansub - Coalgirls Toradora`() {
        val p = FilenameParser.parse("[Coalgirls]_Toradora!_05_(1920x1080_Blu-ray_FLAC)_[75F3B891].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Toradora!", p.title)
        assertEquals(1, p.season)
        assertEquals(5, p.episode)
        assertEquals("Coalgirls", p.releaseGroup)
        assertEquals("1080p", p.resolution)
    }

    @Test
    fun `35 anime with semicolon in title - Steins Gate`() {
        val p = FilenameParser.parse("[Commie] Steins;Gate - 12 [BD 1080p AAC] [C8D9E0F1].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Steins;Gate", p.title)
        assertEquals(1, p.season)
        assertEquals(12, p.episode)
        assertEquals("Commie", p.releaseGroup)
    }

    @Test
    fun `36 anime episode v2 revision - Kusuriya no Hitorigoto`() {
        val p = FilenameParser.parse("[SubsPlease] Kusuriya no Hitorigoto - 24v2 (1080p) [DEADBEEF].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Kusuriya no Hitorigoto", p.title)
        assertEquals(1, p.season)
        assertEquals(24, p.episode)
    }

    @Test
    fun `37 anime with parenthesized season and hyphen in title - Kaguya-sama`() {
        val p = FilenameParser.parse("[DameDesuYo] Kaguya-sama - Love is War (Season 3) - 04 (1080p) [CAFE1234].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Kaguya-sama - Love is War", p.title)
        assertEquals(3, p.season)
        assertEquals(4, p.episode)
    }

    @Test
    fun `38 anime with episode title after episode number - Cowboy Bebop`() {
        val p = FilenameParser.parse("[MTBB] Cowboy Bebop - 05 - Ballad of Fallen Angels [BD 1080p].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Cowboy Bebop", p.title)
        assertEquals(1, p.season)
        assertEquals(5, p.episode)
        assertEquals("Ballad of Fallen Angels", p.episodeTitle)
    }

    @Test
    fun `39 anime with S3 marker in title - Vinland Saga`() {
        val p = FilenameParser.parse("[SubsPlease] Vinland Saga S2 - 18 (1080p) [99AA88BB].mkv")
        assertTrue(p.isEpisodic)
        assertEquals("Vinland Saga", p.title)
        assertEquals(2, p.season)
        assertEquals(18, p.episode)
    }

    // =========================================================================
    // 4. Folder-based Show / Season Structure (6 realistic cases)
    // =========================================================================

    @Test
    fun `40 Season 2 folder with Episode 5 filename`() {
        val p = FilenameParser.parse(
            fileName = "Episode 5.mkv",
            folderPath = listOf("Stranger Things", "Season 2"),
            sectionType = MediaType.TV_SHOW,
        )
        assertTrue(p.isEpisodic)
        assertEquals("Stranger Things", p.title)
        assertEquals(2, p.season)
        assertEquals(5, p.episode)
    }

    @Test
    fun `41 Show with year and Season folder with numbered filename`() {
        val p = FilenameParser.parse(
            fileName = "07 - Review.mkv",
            folderPath = listOf("The Bear (2022)", "Season 01"),
            sectionType = MediaType.TV_SHOW,
        )
        assertTrue(p.isEpisodic)
        assertEquals("The Bear", p.title)
        assertEquals(2022, p.year)
        assertEquals(1, p.season)
        assertEquals(7, p.episode)
        assertEquals("Review", p.episodeTitle)
    }

    @Test
    fun `42 E03 filename inside Show and Season folder`() {
        val p = FilenameParser.parse(
            fileName = "E03 - The Base Violence Necessary for Change.mkv",
            folderPath = listOf("Arcane (2021)", "Season 1"),
            sectionType = MediaType.TV_SHOW,
        )
        assertTrue(p.isEpisodic)
        assertEquals("Arcane", p.title)
        assertEquals(2021, p.year)
        assertEquals(1, p.season)
        assertEquals(3, p.episode)
        assertEquals("The Base Violence Necessary for Change", p.episodeTitle)
    }

    @Test
    fun `43 S01E02 filename without show name inside show folder`() {
        val p = FilenameParser.parse(
            fileName = "S01E02 - Hard Times at the Huskin' Bee.mkv",
            folderPath = listOf("Over the Garden Wall", "Season 1"),
            sectionType = MediaType.TV_SHOW,
        )
        assertTrue(p.isEpisodic)
        assertEquals("Over the Garden Wall", p.title)
        assertEquals(1, p.season)
        assertEquals(2, p.episode)
        assertEquals("Hard Times at the Huskin' Bee", p.episodeTitle)
    }

    @Test
    fun `44 bare episode number inside Anime show folder`() {
        val p = FilenameParser.parse(
            fileName = "05.mkv",
            folderPath = listOf("Sousou no Frieren"),
            sectionType = MediaType.TV_SHOW,
        )
        assertTrue(p.isEpisodic)
        assertEquals("Sousou no Frieren", p.title)
        assertEquals(1, p.season)
        assertEquals(5, p.episode)
    }

    @Test
    fun `45 Specials folder maps to season 0`() {
        val p = FilenameParser.parse(
            fileName = "Episode 01 - Behind the Scenes.mkv",
            folderPath = listOf("Cowboy Bebop (1998)", "Specials"),
            sectionType = MediaType.TV_SHOW,
        )
        assertTrue(p.isEpisodic)
        assertEquals("Cowboy Bebop", p.title)
        assertEquals(1998, p.year)
        assertEquals(0, p.season)
        assertEquals(1, p.episode)
        assertEquals("Behind the Scenes", p.episodeTitle)
    }

    @Test
    fun `46 movie with 10th Anniversary Edition before year - Fight Club`() {
        val p = FilenameParser.parse("Fight.Club.10th.Anniversary.Edition.1999.1080p.BrRip.x264.YIFY.mp4")
        assertFalse(p.isEpisodic)
        assertEquals("Fight Club", p.title)
        assertEquals(1999, p.year)
        assertEquals("1080p", p.resolution)
    }

    @Test
    fun `47 triple episode range S09E203-E204-E205 - Naruto`() {
        val p = FilenameParser.parse("Naruto S09E203-E204-E205.avi")
        assertTrue(p.isEpisodic)
        assertEquals("Naruto", p.title)
        assertEquals(9, p.season)
        assertEquals(203, p.episode)
        assertEquals(205, p.endEpisode)
    }
}
