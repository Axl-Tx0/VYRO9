package com.example

import com.example.data.remote.GitHubUpdateService
import com.example.media.KeyframeEvaluator
import com.example.model.AppliedEffect
import com.example.model.AspectRatioPreset
import com.example.model.EffectType
import com.example.model.ExportResolution
import com.example.model.MediaType
import com.example.model.TimelineClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
    assertTrue(GitHubUpdateService.isUpdateAvailable("1.2.0", 10200, "1.1.0", 10100, isGitHubSource = true))
    assertTrue(GitHubUpdateService.isUpdateAvailable("vyro9-v1.2.0", 10200, "1.1.0", 10100, isGitHubSource = true))
    assertFalse(GitHubUpdateService.isUpdateAvailable("v1.0", 10000, "1.0", 1, isGitHubSource = true))
    assertTrue(GitHubUpdateService.isUpdateAvailable("1.0", 2, "1.0", 1, isGitHubSource = false))
    assertFalse(GitHubUpdateService.isUpdateAvailable("1.0.0", 1, "1.0.0", 1, isGitHubSource = false))
  }

  @Test
  fun exportResolution_producesEvenDimensions() {
    val (w, h) = ExportResolution.RES_1080P.dimensionsFor(AspectRatioPreset.RATIO_9_16)
    assertEquals(1080, w)
    assertEquals(1920, h)
    assertEquals(0, w % 2)
    assertEquals(0, h % 2)
  }
}
