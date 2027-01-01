package de.gu471.yashelf

import kotlin.math.*
import kotlin.random.Random
import kotlin.test.*

/** Four-dot photo: on 30.12.2026 letters were missing after stitching because the photos lay offset on top of each other. */
class ComposerTest {
    private fun rgb(r: Int, g: Int, b: Int) = (255 shl 24) or (r shl 16) or (g shl 8) or b
    /** Dark book with white "letters" (rectangles) on a beige background, to the right of it a strip of shadow up to [isShadow]. */
    private val b = 900; private val h = 1200
    private fun scene(isShadow: Int = 0): PixelImage { val z = Random(4); val output = IntArray(b * h) { rgb(200, 172, 132) }
        for (y in 100 until 1100) for (x in 100 until 760 + isShadow) output[y * b + x] = if (x < 760) rgb(40, 32, 42) else rgb(92, 54, 33)
        repeat(90) { val x0 = z.nextInt(130, 690); val y0 = z.nextInt(130, 1040); val br = z.nextInt(6, 50); val ho = z.nextInt(6, 40); for (y in y0 until y0 + ho) for (x in x0 until x0 + br) output[y * b + x] = rgb(235, 235, 235) }
        return PixelImage(output, b, h) }
    private fun corners(l: Int, o: Int, r: Int, u: Int) = listOf(Corner(l / 899f, o / 1199f), Corner(r / 899f, o / 1199f), Corner(r / 899f, u / 1199f), Corner(l / 899f, u / 1199f))

    /** Percentage of positions whose color is not found again within a radius of 5 pixels: lost content, not just a hint of offset in the crop. */
    private fun lost(expected: PixelImage, actual: PixelImage): Double { var n = 0; var close = 0; for (y in 12 until expected.height - 12 step 3) for (x in 12 until expected.width - 12 step 3) { n++; val g = expected.argb[y * expected.width + x] shr 8 and 255
            if ((-5..5).none { dy -> (-5..5).any { dx -> abs((actual.argb[(y + dy) * actual.width + x + dx] shr 8 and 255) - g) < 45 } }) close++ }
        return close * 100.0 / n }

    @Test fun placementFromMotifDespiteWrongCorners() { val s = scene(); val a = Dewarp.straighten(s, corners(100, 100, 760, 1100), 1000); val c = Dewarp.straighten(s, corners(100, 100, 810, 1100), 1000)
        val l = assertNotNull(ImageRegistration.locate(a, c)); for ((x, y) in listOf(.1 to .1, .9 to .5, .5 to .9)) { val (u, v) = l(x, y); assertEquals(x * 660 / 710, u, .004); assertEquals(y, v, .004) } }

    @Test fun foreignPictureIsDiscarded() { val z = Random(8); val s = scene(); val r = PixelImage(IntArray(b * h) { val k = (it % b / 30 * 7 + it / b / 30 * 13) % 17 * 13; rgb(k, z.nextInt(60), k / 2) }, b, h); assertNull(ImageRegistration.locate(s, r)) }

    @Test fun writingStaysGlareVanishes() { val s = scene(80); val book = corners(100, 100, 760, 1100); val withShadow = corners(100, 100, 840, 1100)
        fun withSpot(mx: Int, my: Int) = PixelImage(IntArray(b * h) { val c = s.argb[it]; val f = (260 * exp(-((it % b - mx).toDouble().pow(2) + (it / b - my).toDouble().pow(2)) / 5000)).toInt(); fun k(w: Int): Int { return min(255, (c shr w and 255) + f) }; rgb(k(16), k(8), k(0)) }, b, h)
        val photos = listOf(withSpot(250, 300) to book, withSpot(600, 300) to withShadow, withSpot(600, 900) to book, withSpot(250, 900) to withShadow)
        val r = assertNotNull(Composer.fromPhotos(4, 1000) { photos[it] }); val finished = Dewarp.straighten(r.picture, r.corners, 1000); val expected = Dewarp.straighten(s, book, 1000, finished.width to finished.height)
        assertEquals(.66f, finished.width / finished.height.toFloat(), .02f, "Schatten nicht abgeschnitten")
        val wrongShare = lost(expected, finished); assertTrue(wrongShare < 1, "$wrongShare % falsch") }

    @Test fun edgeStaysWithoutShadow() { val s = scene(); val e = corners(100, 100, 760, 1100); assertTrue(Tracking.distance(e, Shadow.without(s, e)) < .004f) }

    @Test fun croppedPhotoDistortsNothing() { val s = scene(); val book = corners(100, 100, 760, 1100); val shortened = PixelImage(s.argb.copyOf(b * 1000), b, 1000)
        fun e(u: Int, ho: Int) = listOf(Corner(100 / 899f, 100f / (ho - 1)), Corner(760 / 899f, 100f / (ho - 1)), Corner(760 / 899f, u / (ho - 1f)), Corner(100 / 899f, u / (ho - 1f)))
        val photos = listOf(shortened to e(995, 1000), s to book, s to book, s to book); val r = assertNotNull(Composer.fromPhotos(4, 1000) { photos[it] })
        val finished = Dewarp.straighten(r.picture, r.corners, 1000); val expected = Dewarp.straighten(s, book, 1000, finished.width to finished.height)
        val wrongShare = lost(expected, finished); assertTrue(wrongShare < 1, "$wrongShare % falsch") }

    /** Real case: the photo that was sharpest overall was blurred by rotation, so the author name at the bottom was unreadable. */
    @Test fun photoBlurredAtBottomOnlyIsNotPrimary() { val s = scene(); val book = corners(100, 100, 760, 1100)
        fun smear(from: Int, reach: Int) = PixelImage(IntArray(b * h) { i -> val x = i % b; if (i / b < from) s.argb[i] else { var n = 0; val w = IntArray(3); for (k in max(0, x - reach)..min(b - 1, x + reach)) { val c = s.argb[i - x + k]; n++; w[0] += c shr 16 and 255; w[1] += c shr 8 and 255; w[2] += c and 255 }; rgb(w[0] / n, w[1] / n, w[2] / n) } }, b, h)
        val photos = listOf(smear(700, 16) to book, smear(0, 1) to book, smear(0, 1) to book, smear(0, 1) to book); val r = assertNotNull(Composer.fromPhotos(4, 1000) { photos[it] })
        val finished = Dewarp.straighten(r.picture, r.corners, 1000); val expected = Dewarp.straighten(s, book, 1000, finished.width to finished.height)
        // Edge strength in the bottom fifth, compared with the original
        fun edges(p: PixelImage): Double { var k = 0.0; for (y in p.height * 4 / 5 until p.height - 20) for (x in 20 until p.width - 20) k += abs((p.argb[y * p.width + x + 1] shr 8 and 255) - (p.argb[y * p.width + x - 1] shr 8 and 255)).toDouble().pow(2); return k }
        val share = edges(finished) / edges(expected); assertTrue(share > .3, "unten nur $share der Kantenstärke") }

    /** Photo test 30.12.2026: from a distance the book filled only about 8 % of the image and was considered too small; a piece of floor was taken instead. */
    @Test fun smallBookIsFound() { val z = Random(4); val p = PixelImage(IntArray(b * h) { i -> val x = i % b; val y = i / b; if (x in 330 until 560 && y in 430 until 780) rgb(40, 32, 42) else { val r = z.nextInt(-6, 7); rgb(200 + r, 172 + r, 132 + r) } }, b, h)
        val e = assertNotNull(CornerSearch.locate(p)); assertTrue(Tracking.distance(e, corners(330, 430, 560, 780)) < .01f, "$e") }

    @Test fun noTriggerAtPictureEdge() { val f = PhotoGuide(); repeat(6) { assertFalse(f.picture(listOf(Corner(.36f, .36f), Corner(.8f, .36f), Corner(.8f, .985f), Corner(.36f, .985f)), 100.0, .75f).trigger) } }
}
