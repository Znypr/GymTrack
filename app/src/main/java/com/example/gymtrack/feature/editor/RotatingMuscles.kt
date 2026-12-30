package com.example.gymtrack.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import com.example.gymtrack.core.muscle.Muscle
import com.example.gymtrack.core.muscle.MuscleLevel
import com.example.gymtrack.core.ui.components.BodyMapArt
import com.example.gymtrack.core.ui.components.BodyMapArtView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

private const val WIDTH = 220
private const val HEIGHT = 460
private data class Slice(val center: Double, val radius: Double, val depth: Double, val offset: Double)
private data class Frame(val image: Bitmap, val ids: ByteArray)

/**
 * Illustrative surface of revolution from the project's original atlas. Cross sections
 * are elliptical. The two profiles share the same region masks and training calculations.
 * Only loaded on demand, never on a set-entry frame.
 */
private object Surface {
    private val slices = Array(HEIGHT) { mutableListOf<Slice>() }
    private val masks: List<IntArray>

    init {
        val bitmap = createBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(bitmap)
        val pen = Paint()
        fun draw(path: String, color: Int, line: Boolean = false) {
            pen.style = if (line) Paint.Style.STROKE else Paint.Style.FILL
            pen.color = color
            pen.strokeWidth = 0.9f
            canvas.drawPath(PathParser.createPathFromPathData(path), pen)
        }
        fun pixels() = IntArray(WIDTH * HEIGHT).also { bitmap.getPixels(it, 0, WIDTH, 0, 0, WIDTH, HEIGHT) }
        canvas.translate(-90f, 0f)
        val view = BodyMapArt.front
        val parts = view.partsUnder
        val groups = listOf(
            listOf(view.silhouette[0], parts[0]) + parts.drop(5) + view.partsOver,
            listOf(view.silhouette[1], parts[1], parts[3]),
            listOf(view.silhouette[2], parts[2], parts[4]),
        )
        groups.forEachIndexed { index, paths ->
            bitmap.eraseColor(0)
            paths.forEach { draw(it, Color.WHITE) }
            val mask = pixels()
            for (y in 0 until HEIGHT) {
                val row = y * WIDTH
                val left = (0 until WIDTH).firstOrNull { mask[row + it] != 0 } ?: continue
                val right = (WIDTH - 1 downTo left).first { mask[row + it] != 0 }
                val radius = (right - left + 1) / 2.0
                if (index == 0 && y >= 226) {
                    val inner = (110..right).firstOrNull { mask[row + it] != 0 } ?: continue
                    val hip = ((243 - y) / 17.0).coerceAtLeast(0.0)
                    val foot = ((y - 411) / 33.0).coerceAtLeast(0.0)
                    val mid = (inner + right) / 2.0 - 110 - hip * 3
                    val half = (right - inner + 1) / 2.0 + hip * 3
                    for (side in listOf(-1, 1)) slices[y].add(Slice(side * mid, half, half * 1.08 + foot * 8, foot * 12))
                } else {
                    val arm = index != 0
                    val depth = radius * when { arm -> .91; y < 77 -> 1.06; y < 95 -> .83; else -> .66 }
                    slices[y].add(Slice((left + right) / 2.0 - 110, radius, depth, if (arm) max(0, y - 166) * .075 else 0.0))
                }
            }
        }
        fun mask(art: BodyMapArtView): IntArray {
            bitmap.eraseColor(0)
            art.regions.forEach {
                val id = it.muscle.ordinal + 1
                draw(it.d, Color.rgb(id, 0, 0))
                draw(it.d, Color.rgb(id, 255, 0), true)
            }
            art.partsOver.forEach { draw(it, Color.BLACK) }
            art.details.forEach { draw(it, Color.GREEN, true) }
            return pixels()
        }
        val front = mask(BodyMapArt.front)
        canvas.translate(-BodyMapArt.BACK_OFFSET_X, 0f)
        masks = listOf(front, mask(BodyMapArt.back))
        bitmap.recycle()
    }

    fun render(angle: Double, female: Boolean, levels: Map<Muscle, MuscleLevel>, selected: Muscle?): Frame {
        val colors = Muscle.entries.map {
            when (levels[it]) {
                MuscleLevel.HIGH -> 0x31dfbd
                MuscleLevel.MODERATE -> 0x58abdc
                MuscleLevel.LOW -> 0x9186dd
                MuscleLevel.UNMAPPED -> 0x917d69
                else -> 0x68788e
            }
        }
        val pixels = IntArray(WIDTH * HEIGHT)
        val ids = ByteArray(pixels.size) { -1 }
        val depth = DoubleArray(WIDTH)
        val c = cos(angle)
        val s = sin(angle)
        for (y in slices.indices) {
            depth.fill(-1000.0)
            val scale = if (female) 1 - .13 * exp(-((y - 110) / 62.0).pow(2)) + .12 * exp(-((y - 228) / 47.0).pow(2)) else 1.0
            for ((cx, radius, d, offset) in slices[y]) {
                val r = radius * scale
                val center = 110 + cx * scale * c + offset * s
                val width = hypot(r * c, d * s)
                val ca = r * c / width
                val sa = d * s / width
                for (x in ceil(center - width).toInt().coerceAtLeast(0)..floor(center + width).toInt().coerceAtMost(WIDTH - 1)) {
                    val v = (x - center) / width
                    val w = sqrt(max(0.0, 1 - v * v))
                    val u = v * ca - w * sa
                    val nz = v * sa + w * ca
                    val z = (offset + nz * d) * c - (cx * scale + u * r) * s
                    if (z < depth[x]) continue
                    depth[x] = z
                    val tx = (110 + (if (nz < 0) -1 else 1) * (cx + u * radius)).roundToInt().coerceIn(0, WIDTH - 1)
                    val sample = masks[if (nz < 0) 1 else 0][y * WIDTH + tx]
                    val id = Color.red(sample) - 1
                    val rgb = colors.getOrElse(id) { 0x768296 }
                    val shade = (.57 + .49 * w - .2 * v + if (selected?.ordinal == id) .25 else 0.0) *
                        (if (Color.green(sample) > 0) .52 else 1.0)
                    fun lit(channel: Int) = (channel * shade).roundToInt().coerceIn(0, 255)
                    pixels[y * WIDTH + x] = Color.rgb(lit(Color.red(rgb)), lit(Color.green(rgb)), lit(Color.blue(rgb)))
                    ids[y * WIDTH + x] = id.toByte()
                }
            }
        }
        return Frame(Bitmap.createBitmap(pixels, WIDTH, HEIGHT, Bitmap.Config.ARGB_8888), ids)
    }
}

@Composable
internal fun RotatingMuscles(levels: Map<Muscle, MuscleLevel>, target: Muscle?, onTap: (Muscle) -> Unit) {
    var female by remember { mutableStateOf(false) }
    var angle by remember { mutableDoubleStateOf(0.0) }
    val frame by produceState<Frame?>(null, angle, female, levels, target) {
        val rotation = angle
        val profile = female
        value = withContext(Dispatchers.Default) { Surface.render(rotation, profile, levels, target) }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row {
            FilterChip(!female, { female = false }, { Text("Male") })
            FilterChip(female, { female = true }, { Text("Female") })
            TextButton(onClick = { angle += PI }) { Text("Turn around") }
        }
        Box(Modifier.width(176.dp).height(368.dp)
            .pointerInput(Unit) { detectHorizontalDragGestures { event, dx ->
                event.consume()
                angle += dx * PI / size.width
            } }
            .pointerInput(Unit) { detectTapGestures { pos ->
                val x = (pos.x * WIDTH / size.width).toInt().coerceIn(0, WIDTH - 1)
                val y = (pos.y * HEIGHT / size.height).toInt().coerceIn(0, HEIGHT - 1)
                val id = frame?.ids?.get(y * WIDTH + x)?.toInt() ?: -1
                Muscle.entries.getOrNull(id)?.let(onTap)
            } }) {
            frame?.let { Image(it.image.asImageBitmap(), "Muscle surface", Modifier.fillMaxSize()) }
        }
        Text("Illustrative model · drag to rotate, tap a muscle")
    }
}
