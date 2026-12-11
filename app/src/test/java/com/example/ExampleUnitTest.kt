package com.example

import com.example.data.local.VyroProjectSerializer
import com.example.data.remote.GitHubUpdateService
import com.example.media.KeyframeEvaluator
import com.example.media.VyroArchiveManager
import com.example.model.AppliedEffect
import com.example.model.AspectRatioPreset
import com.example.model.EffectType
import com.example.model.ExportResolution
import com.example.model.Keyframe
import com.example.model.KeyframeProperty
import com.example.model.MediaType
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.VyroProject
import com.example.viewmodel.splitVideoClipsAtTimestamps
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream

class ExampleUnitTest {

  @Test
  fun audioGain_evaluatesFadeInMidFadeOutAndMute() {
    val clip = TimelineClip(
      mediaType = MediaType.AUDIO,
      startMs = 0L,
      durationMs = 4000L,
      volume = 0.8f,
      fadeInMs = 1000L,
      fadeOutMs = 1000L
    )
    assertEquals(0f, KeyframeEvaluator.evaluateAudioGainAt(clip, 0L, trackMuted = false), 0.001f)
    assertEquals(0.4f, KeyframeEvaluator.evaluateAudioGainAt(clip, 500L, trackMuted = false), 0.001f)
    assertEquals(0.8f, KeyframeEvaluator.evaluateAudioGainAt(clip, 2000L, trackMuted = false), 0.001f)
    assertEquals(0.4f, KeyframeEvaluator.evaluateAudioGainAt(clip, 3500L, trackMuted = false), 0.001f)
    assertEquals(0f, KeyframeEvaluator.evaluateAudioGainAt(clip, 2000L, trackMuted = true), 0.001f)
  }

  @Test
  fun mergeWithEffectLayers_appliesGlobalEffectsOverBaseClip() {
    val baseClip = TimelineClip(mediaType = MediaType.VIDEO, startMs = 0L, durationMs = 5000L)
    val effectLayer = TimelineClip(
      mediaType = MediaType.EFFECT_LAYER,
      startMs = 1000L,
      durationMs = 2000L,
      effects = listOf(
        AppliedEffect(type = EffectType.VIGNETTE, intensity = 0.85f),
        AppliedEffect(type = EffectType.NEGATIVE_INVERT, intensity = 1f)
      )
    )
    val baseEval = KeyframeEvaluator.evaluateAt(baseClip, 1500L)
    val merged = KeyframeEvaluator.mergeWithEffectLayers(baseEval, listOf(effectLayer), 1500L)

    assertEquals(0f, baseEval.vignetteIntensity, 0.001f)
    assertEquals(0.85f, merged.vignetteIntensity, 0.001f)
    assertEquals(1f, merged.negativeInvert, 0.001f)
  }

  @Test
  fun githubUpdateService_validatesTrustedDomainsAndSlugs() {
    assertTrue(GitHubUpdateService.isTrustedGitHubUrl("https://github.com/Axl-Tx0/VYRO9/releases/latest"))
    assertTrue(GitHubUpdateService.isTrustedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/vyro9.apk"))
    assertTrue(GitHubUpdateService.isTrustedGitHubUrl("https://release-assets.githubusercontent.com/vyro9.apk"))
    assertFalse(GitHubUpdateService.isTrustedGitHubUrl("https://evil.example.com/vyro9.apk"))
    assertFalse(GitHubUpdateService.isTrustedGitHubUrl("http://github.com/Axl-Tx0/VYRO9"))

    assertEquals("Axl-Tx0/VYRO9", GitHubUpdateService.normalizeRepoSlug("https://github.com/Axl-Tx0/VYRO9/"))
    assertNull(GitHubUpdateService.normalizeRepoSlug("not a repo"))
    assertEquals(7, GitHubUpdateService.parseBuildNumberFromText("VYRO9 Studio v1.0.6 (Build 7)"))
    assertEquals(12, GitHubUpdateService.parseBuildNumberFromText("Build #12"))
    assertNull(GitHubUpdateService.parseBuildNumberFromText("Release sin numero de compilacion"))
    assertTrue(GitHubUpdateService.compareVersionNames("1.0.5", "1.0") > 0)
    assertEquals(0, GitHubUpdateService.compareVersionNames("1.0.0", "1.0"))
    assertTrue(GitHubUpdateService.isUpdateAvailable("1.2.0", 10200, "1.1.0", 10100, isGitHubSource = true))
    assertTrue(GitHubUpdateService.isUpdateAvailable("vyro9-v1.2.0", 10200, "1.1.0", 10100, isGitHubSource = true))
    assertTrue(GitHubUpdateService.isUpdateAvailable("1.0.4", 5, "1.0", 1, isGitHubSource = true))
    assertFalse(GitHubUpdateService.isUpdateAvailable("v1.0", 10000, "1.0", 1, isGitHubSource = true))
    assertTrue(GitHubUpdateService.isUpdateAvailable("1.0", 2, "1.0", 1, isGitHubSource = false))
    assertFalse(GitHubUpdateService.isUpdateAvailable("1.0.0", 1, "1.0.0", 1, isGitHubSource = false))

    assertEquals("VYRO9-v1.0.5.apk", GitHubUpdateService.buildBrandedApkFileName("1.0.5"))
    assertEquals("VYRO9-v1.0.5.apk", GitHubUpdateService.buildBrandedApkFileName("v1.0.5"))
    assertEquals("VYRO9-v1.0.5.apk", GitHubUpdateService.buildBrandedApkFileName("vyro9-v1.0.5"))
    assertEquals("VYRO9.apk", GitHubUpdateService.buildBrandedApkFileName(""))

    assertTrue(GitHubUpdateService.isDirectApkUrl("https://github.com/Axl-Tx0/VYRO9/releases/download/v1.0.5/VYRO9-v1.0.5.apk"))
    assertFalse(GitHubUpdateService.isDirectApkUrl("https://github.com/Axl-Tx0/VYRO9/releases/latest"))

    val preferred = GitHubUpdateService.selectPreferredApkUrl(
      listOf(
        "app-debug.apk" to "https://github.com/Axl-Tx0/VYRO9/releases/download/v1.0.5/app-debug.apk",
        "VYRO9-v1.0.5.apk" to "https://github.com/Axl-Tx0/VYRO9/releases/download/v1.0.5/VYRO9-v1.0.5.apk"
      )
    )
    assertEquals("https://github.com/Axl-Tx0/VYRO9/releases/download/v1.0.5/VYRO9-v1.0.5.apk", preferred)
  }

  @Test
  fun exportResolution_producesEvenDimensions() {
    val (w, h) = ExportResolution.RES_1080P.dimensionsFor(AspectRatioPreset.RATIO_9_16)
    assertEquals(1080, w)
    assertEquals(1920, h)
    assertEquals(0, w % 2)
    assertEquals(0, h % 2)
  }

  @Test
  fun splitVideoClipsAtTimestamps_splitsCleanlyAndGuardsMicroCuts() {
    val clip = TimelineClip(
      id = "clip1",
      name = "Scene",
      mediaType = MediaType.VIDEO,
      startMs = 0L,
      durationMs = 6000L,
      trimStartMs = 0L,
      trimEndMs = 6000L,
      sourceDurationMs = 6000L,
      keyframes = listOf(
        Keyframe(timeOffsetMs = 500L, property = KeyframeProperty.ZOOM, value = 1.2f),
        Keyframe(timeOffsetMs = 4500L, property = KeyframeProperty.ZOOM, value = 1.4f)
      )
    )
    // 1600ms is < 350ms after 1500ms and 5900ms is < 350ms before 6000ms, so both must be ignored
    val split = splitVideoClipsAtTimestamps(listOf(clip), listOf(1500L, 1600L, 3800L, 5900L))
    assertEquals(3, split.size)
    assertEquals(0L, split[0].startMs)
    assertEquals(1500L, split[0].durationMs)
    assertEquals(1500L, split[1].startMs)
    assertEquals(2300L, split[1].durationMs)
    assertEquals(3800L, split[2].startMs)
    assertEquals(2200L, split[2].durationMs)
    assertEquals(1, split[0].keyframes.size)
    assertEquals(1, split[2].keyframes.size)
    assertEquals(700L, split[2].keyframes.first().timeOffsetMs)
  }

  @Test
  fun writeProjectBundle_packsProjectJsonAndLocalAssetsIntoZip() = runBlocking {
    val tempMedia = Files.createTempFile("vyro_test_clip", ".mp4").toFile()
    tempMedia.writeText("fake-mp4-payload")
    try {
      val project = VyroProject(
        name = "Bundle Test",
        tracks = listOf(
          TimelineTrack(
            name = "Video 1",
            type = TrackType.VIDEO,
            clips = listOf(
              TimelineClip(
                name = "Clip A",
                mediaUri = tempMedia.toURI().toString(),
                mediaType = MediaType.VIDEO,
                durationMs = 3000L
              )
            )
          )
        )
      )
      val baos = ByteArrayOutputStream()
      val res = VyroArchiveManager.writeProjectBundle(project, baos)
      assertTrue(res.isSuccess)

      val entries = mutableMapOf<String, ByteArray>()
      ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
        var e = zis.nextEntry
        while (e != null) {
          entries[e.name] = zis.readBytes()
          zis.closeEntry()
          e = zis.nextEntry
        }
      }
      assertTrue(entries.containsKey("project.json"))
      assertTrue(entries.keys.any { it.startsWith("assets/") && it.endsWith(tempMedia.name) })
      val restored = VyroProjectSerializer.fromJson(String(entries.getValue("project.json"), Charsets.UTF_8))
      assertNotNull(restored)
      assertTrue(restored!!.tracks.first().clips.first().mediaUri.startsWith("vyrobundle://assets/"))
    } finally {
      tempMedia.delete()
    }
  }

  @Test
  fun effectLayers_mergeColorGradingAndNewEffectsAndTransitions() {
    val baseClip = TimelineClip(
      mediaType = MediaType.VIDEO,
      startMs = 0L,
      durationMs = 4000L,
      transitionIn = com.example.model.TransitionType.WIPE_CIRCLE,
      transitionInDurationMs = 800L
    )
    val effectLayer = TimelineClip(
      mediaType = MediaType.EFFECT_LAYER,
      startMs = 0L,
      durationMs = 4000L,
      effects = listOf(
        AppliedEffect(type = EffectType.COLOR_GRADING, intensity = 0.8f, paramA = 0.9f, paramB = 0.85f),
        AppliedEffect(type = EffectType.HALATION, intensity = 0.7f),
        AppliedEffect(type = EffectType.DUOTONE, intensity = 0.6f, paramA = 0.2f, paramB = 0.8f),
        AppliedEffect(type = EffectType.RAIN_OVERLAY, intensity = 0.5f)
      )
    )
    val baseEval = KeyframeEvaluator.evaluateAt(baseClip, 200L)
    assertTrue(baseEval.wipeCircleProgress in 0.05f..0.95f)

    val merged = KeyframeEvaluator.mergeWithEffectLayers(baseEval, listOf(effectLayer), 200L)
    assertTrue(merged.colorContrast > 1.05f)
    assertTrue(merged.colorWarmth > 0.2f)
    assertTrue(merged.halationIntensity > 0.5f)
    assertTrue(merged.duotoneIntensity > 0.4f)
    assertEquals(0.2f, merged.duotonePaletteParam, 0.001f)
    assertEquals(0.5f, merged.rainIntensity, 0.001f)
  }

  @Test
  fun fontCatalog_andAllEffectsTransitionsAreConsistent() {
    assertEquals(20, com.example.ui.theme.VyroFontCatalog.allFonts.size)
    assertEquals(20, com.example.ui.theme.VyroFontCatalog.allFonts.map { it.id }.toSet().size)
    assertEquals(41, EffectType.entries.size)
    assertEquals(21, com.example.model.TransitionType.entries.size)

    // Verify backwards-compatible JSON deserialization without newer TextStyleConfig keys
    val legacyJson = """
      {"id":"p1","name":"Legacy","tracks":[{"id":"t1","name":"Texto","type":"TEXT","clips":[{"id":"c1","name":"Txt","mediaType":"TEXT","textConfig":{"text":"Hola","fontFamilyId":"space_grotesk","fontSizeSp":26.0,"colorHex":-1,"outlineColorHex":-16777216,"outlineWidth":2.0,"hasShadow":true,"animIn":"POP","animOut":"FADE"}}]}]}
    """.trimIndent()
    val parsed = VyroProjectSerializer.fromJson(legacyJson)
    assertNotNull(parsed)
    val tc = parsed!!.tracks.first().clips.first().textConfig
    assertNotNull(tc)
    assertEquals(0x00000000L, tc!!.bgColorHex)
    assertEquals(0f, tc.letterSpacingSp, 0.001f)
    assertFalse(tc.uppercase)
  }

  @Test
  fun autoTitleDetection_extractsSongAndVideoTitlesAndCleansFilenames() {
    val (songWithMeta, songExplicit) = com.example.media.MediaInspector.resolveAutoTitle(
      metaTitle = "Midnight City",
      metaArtist = "M83",
      rawDisplayName = "track_04.mp3",
      mediaType = MediaType.AUDIO,
      fallbackName = "Canción"
    )
    assertEquals("Midnight City — M83", songWithMeta)
    assertTrue(songExplicit)

    val (songFromFile, fileExplicit) = com.example.media.MediaInspector.resolveAutoTitle(
      metaTitle = "<unknown>",
      metaArtist = "<unknown>",
      rawDisplayName = "Mi_Cancion_Favorita.m4a",
      mediaType = MediaType.AUDIO,
      fallbackName = "Canción"
    )
    assertEquals("Mi Cancion Favorita", songFromFile)
    assertTrue(fileExplicit)

    val (videoFromFile, videoExplicit) = com.example.media.MediaInspector.resolveAutoTitle(
      metaTitle = null,
      metaArtist = null,
      rawDisplayName = "Vacaciones_Playa_4K.mp4",
      mediaType = MediaType.VIDEO,
      fallbackName = "Video"
    )
    assertEquals("Vacaciones Playa 4K", videoFromFile)
    assertTrue(videoExplicit)

    val (numericFallback, numericExplicit) = com.example.media.MediaInspector.resolveAutoTitle(
      metaTitle = null,
      metaArtist = null,
      rawDisplayName = "1000048291.mp4",
      mediaType = MediaType.VIDEO,
      fallbackName = "Video"
    )
    assertEquals("Video", numericFallback)
    assertFalse(numericExplicit)

    assertTrue(VyroProject.isPlaceholderTitle("Nuevo proyecto"))
    assertFalse(VyroProject.isPlaceholderTitle("Midnight City — M83"))

    val proj = VyroProject(
      name = "Nuevo proyecto",
      isAutoTitle = true,
      tracks = listOf(
        TimelineTrack(
          name = "Audio 1",
          type = TrackType.AUDIO,
          clips = listOf(TimelineClip(name = "Starboy — The Weeknd", mediaType = MediaType.AUDIO))
        )
      )
    )
    assertEquals("Starboy — The Weeknd", proj.detectedMediaTitle)
  }
}
