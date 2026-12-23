package com.liuzh.z8transfer.scoring

import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.PhotoKind
import com.liuzh.z8transfer.ui.ScoreFilter
import com.liuzh.z8transfer.ui.ScoreOrder
import com.liuzh.z8transfer.ui.applyScoreOptions
import org.junit.Assert.*
import org.junit.Test

class PhotoScoringCoreTest {
    private fun photo(id: Int, kind: PhotoKind = PhotoKind.JPEG, volume: String = "card", folder: String = "DCIM") =
        CameraPhoto("session", "camera", 1, volume, "CF", id, folder,
            "DSC_0001.${if (kind == PhotoKind.RAW) "NEF" else "JPG"}", id.toLong(), 1000, 1000, kind)
    private fun score(value: Float) = PhotoScore(value, 1f, 0f, 0f, 100f, ScoreSource.THUMBNAIL, 320, 240, 10f, 1f, 1000)

    @Test fun distributionUsesBucketIndicesAndNormalizesRoundingErrors() {
        val uniform = ratingDistribution(FloatArray(10) { .1f })
        assertEquals(5.5f, uniform.mean, .0001f)
        assertEquals(2.8722813f, uniform.deviation, .0001f)
        assertEquals(10f, ratingDistribution(FloatArray(10) { if (it == 9) .9999f else 0f }).mean, 0f)
    }

    @Test fun invalidModelOutputsAreRejectedInsteadOfBecomingFakeScores() {
        listOf(FloatArray(9), FloatArray(10), FloatArray(10) { Float.NaN }, FloatArray(10) { -1f }).forEach {
            assertThrows(IllegalArgumentException::class.java) { ratingDistribution(it) }
        }
    }

    @Test fun rawJpegPairSharesOneInferenceAndBothCacheAliases() {
        val raw = photo(1, PhotoKind.RAW); val jpeg = photo(2)
        val plan = photoScorePlan(listOf(raw, jpeg, raw), listOf(raw, jpeg))
        assertEquals(1, plan.size)
        assertEquals(jpeg, plan.single().photo)
        assertEquals(setOf(raw.importKey, jpeg.importKey), plan.single().aliases.toSet())
        val jpegOnly = photoScorePlan(listOf(jpeg), listOf(raw, jpeg)).single()
        assertEquals(jpeg, jpegOnly.photo)
        assertEquals(plan.single().aliases.toSet(), jpegOnly.aliases.toSet())
    }

    @Test fun matchingNamesOnOtherVolumesAndFoldersAreNotPaired() {
        val raw = photo(1, PhotoKind.RAW)
        val wrongCard = photo(2, volume = "other")
        val wrongFolder = photo(3, folder = "other")
        assertEquals(raw, photoScorePlan(listOf(raw), listOf(raw, wrongCard, wrongFolder)).single().photo)
    }

    @Test fun aLargePairingPlanRemainsOneTargetPerFilePair() {
        val all = (0 until 5000).flatMap { i ->
            listOf(photo(i * 2 + 1, PhotoKind.RAW).copy(name = "$i.NEF"), photo(i * 2 + 2).copy(name = "$i.JPG"))
        }
        val plan = photoScorePlan(all, all)
        assertEquals(5000, plan.size)
        assertEquals(10000, plan.sumOf { it.aliases.size })
    }

    @Test fun timingWindowIsBoundedAndIgnoresInvalidSamples() {
        val samples = InferenceTimings(16)
        assertEquals(null to null, samples.percentiles())
        (1..64).forEach { samples.add(it.toFloat()) }
        samples.add(Float.NaN); samples.add(-1f)
        assertEquals(56f to 64f, samples.percentiles())
    }

    @Test fun scoringOptionsKeepUnratedLastInEitherDirectionAndKeepTiesStable() {
        val files = listOf(photo(1), photo(2), photo(3), photo(4))
        val scores = mapOf(files[0].importKey to score(6f), files[2].importKey to score(8f), files[3].importKey to score(6f))
        assertSame(files, applyScoreOptions(files, scores, ScoreFilter.ALL, ScoreOrder.ORIGINAL))
        assertEquals(listOf(files[2], files[0], files[3], files[1]), applyScoreOptions(files, scores, ScoreFilter.ALL, ScoreOrder.BEST))
        assertEquals(listOf(files[0], files[3], files[2], files[1]), applyScoreOptions(files, scores, ScoreFilter.ALL, ScoreOrder.WORST))
        assertEquals(listOf(files[2]), applyScoreOptions(files, scores, ScoreFilter.SEVEN, ScoreOrder.ORIGINAL))
        assertEquals(listOf(files[1]), applyScoreOptions(files, scores, ScoreFilter.UNRATED, ScoreOrder.BEST))
    }

    @Test fun thumbnailStatisticsDoNotClaimToDetectSubjectFocus() {
        val value = score(7f).copy(detailVariance = 0f)
        assertFalse(value.advice.contains("失焦"))
        assertFalse(value.advice.contains("细节较少"))
        assertTrue(value.copy(source = ScoreSource.PREVIEW, width = 1024, height = 768).advice.contains("放大核对"))
    }

    @Test fun scoreFiltersMatchDisplayedRoundingAndExcludeVideosFromPendingPhotos() {
        assertEquals("7.0", score(6.96f).label)
        assertTrue(ScoreFilter.SEVEN.matches(score(6.96f)))
        assertFalse(ScoreFilter.LOW.matches(score(4.96f)))
        val image = photo(1)
        val video = photo(2).copy(kind = PhotoKind.MOV, name = "A.MOV")
        assertEquals(listOf(image), applyScoreOptions(listOf(image, video), emptyMap(), ScoreFilter.UNRATED, ScoreOrder.ORIGINAL))
    }
}
