package com.gymfit.app.bodymap

import android.content.Context
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.R
import com.gymfit.app.core.AppJson
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MuscleGroup
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlin.math.min
import kotlinx.serialization.Serializable

enum class BodySide { FRONT, BACK }

class BodyRegion(val muscle: Muscle, val halves: List<List<Offset>>)

class BodyMap(
    val width: Float,
    val height: Float,
    val front: List<BodyRegion>,
    val back: List<BodyRegion>,
) {
    fun regions(side: BodySide) = if (side == BodySide.FRONT) front else back

    /** Muscle under [p] (in map units), checking regions drawn last first. */
    fun hitTest(side: BodySide, p: Offset): Muscle? =
        regions(side).asReversed().firstOrNull { r -> r.halves.any { contains(it, p) } }?.muscle

    private fun contains(poly: List<Offset>, p: Offset): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
        return inside
    }
}

@Serializable
private data class BodyMapDto(
    val width: Float,
    val height: Float,
    val front: SideDto,
    val back: SideDto,
)

@Serializable
private data class SideDto(val axis: Float, val regions: List<RegionDto>)

@Serializable
private data class RegionDto(val muscle: String, val pts: List<List<Float>>)

/** Map points are pixels in one half of the artwork, reflected about each figure's spine. */
internal fun parseBodyMap(text: String): BodyMap {
    val dto = AppJson.decodeFromString(BodyMapDto.serializer(), text)
    fun regions(side: SideDto) = side.regions.map { region ->
        val muscle = requireNotNull(Muscle.fromId(region.muscle))
        val left = region.pts.map { Offset(it[0], it[1]) }
        BodyRegion(muscle, listOf(left, left.map { Offset(2 * side.axis - it.x, it.y) }))
    }
    return BodyMap(dto.width, dto.height, regions(dto.front), regions(dto.back))
}

class BodyMapRepository(private val context: Context) {
    val anatomy by lazy { ImageBitmap.imageResource(context.resources, R.drawable.anatomy) }
    val map: BodyMap? by lazy {
        runCatching {
            context.assets.open("bodymap.json").bufferedReader().use { parseBodyMap(it.readText()) }
        }.onFailure { Log.e("GymFit", "Failed to load body map", it) }.getOrNull()
    }
}

enum class BodyView(val top: Int, val bottom: Int) {
    FULL(12, 1512), UPPER(12, 790), LOWER(544, 1512);
    val height get() = bottom - top

    companion object {
        fun forTargets(targets: Collection<Muscle>) = when {
            targets.isEmpty() -> FULL
            targets.none { it.group == MuscleGroup.LEGS } -> UPPER
            targets.all { it.group == MuscleGroup.LEGS } -> LOWER
            else -> FULL
        }
    }
}

/** Retain the original shading and muscle fibres, lifting the colour on darker areas. */
private fun muscleTint(tone: Color) = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    .72f, 0f, 0f, 0f, tone.red * 122f,
    0f, .65f, 0f, 0f, tone.green * 110f - 22f,
    0f, 0f, .62f, 0f, tone.blue * 100f - 25f,
    0f, 0f, 0f, 1f, 0f,
)))

/** Closed Catmull-Rom spline through [pts]. */
private fun smoothClosedPath(pts: List<Offset>): Path = Path().apply {
    val n = pts.size
    for (i in 0 until n) {
        val p0 = pts[(i - 1 + n) % n]
        val p1 = pts[i]
        val p2 = pts[(i + 1) % n]
        val p3 = pts[(i + 2) % n]
        if (i == 0) moveTo(p1.x, p1.y)
        cubicTo(
            p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
            p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
            p2.x, p2.y,
        )
    }
    close()
}

/**
 * Anatomical front or back view with [primary] muscles in red and [secondary] in amber.
 * With [onMuscleClick] set, tapping a muscle reports it and [selected] is outlined.
 */
@Composable
fun MuscleBodyMap(
    side: BodySide,
    modifier: Modifier = Modifier,
    primary: Set<Muscle> = emptySet(),
    secondary: Set<Muscle> = emptySet(),
    selected: Muscle? = null,
    onMuscleClick: ((Muscle) -> Unit)? = null,
    view: BodyView = BodyView.FULL,
) {
    val repository = LocalAppContainer.current.bodyMap
    val map = repository.map ?: return
    val anatomy = repository.anatomy
    val tokens = GymFit.colors
    val main = remember(tokens.musclePrimary) { muscleTint(tokens.musclePrimary) }
    val helping = remember(tokens.muscleSecondary) { muscleTint(tokens.muscleSecondary) }
    val paths = remember(map, side) {
        map.regions(side).map { r -> r.muscle to r.halves.map(::smoothClosedPath) }
    }
    val tap = if (onMuscleClick == null) Modifier else Modifier.pointerInput(map, side, view) {
        detectTapGestures { pos ->
            val k = min(size.width / map.width, size.height.toFloat() / view.height)
            val ox = (size.width - map.width * k) / 2f
            val oy = (size.height - view.height * k) / 2f
            val point = Offset((pos.x - ox) / k, (pos.y - oy) / k + view.top)
            if (point.y >= view.top && point.y < view.bottom) map.hitTest(side, point)?.let(onMuscleClick)
        }
    }
    val described = (primary + secondary).filter { m -> paths.any { it.first == m } }.joinToString { it.label }
    Canvas(
        modifier
            .aspectRatio(map.width / view.height)
            .then(tap)
            .semantics {
                contentDescription = buildString {
                    append(if (side == BodySide.FRONT) "Body front view" else "Body back view")
                    if (described.isNotEmpty()) append(", highlighted: $described")
                }
            },
    ) {
        val k = min(size.width / map.width, size.height / view.height)
        val src = IntOffset(if (side == BodySide.FRONT) 0 else map.width.toInt(), view.top)
        val frame = IntSize(map.width.toInt(), view.height)
        withTransform({
            translate((size.width - map.width * k) / 2f, (size.height - view.height * k) / 2f)
            scale(k, k, pivot = Offset.Zero)
            translate(0f, -view.top.toFloat())
        }) {
            val destination = IntOffset(0, view.top)
            drawImage(anatomy, src, frame, destination, frame)
            for ((muscle, halves) in paths) {
                val tint = when (muscle) {
                    in primary -> main
                    in secondary -> helping
                    else -> continue
                }
                halves.forEach { path ->
                    clipPath(path) { drawImage(anatomy, src, frame, destination, frame, colorFilter = tint) }
                    if (muscle == selected) drawPath(path, tokens.accent, style = Stroke(width = 5f))
                }
            }
        }
    }
}

/** Front and back views side by side with a colour legend. */
@Composable
fun BodyMapPair(
    primary: Set<Muscle>,
    secondary: Set<Muscle>,
    modifier: Modifier = Modifier,
    selected: Muscle? = null,
    onMuscleClick: ((Muscle) -> Unit)? = null,
    showLegend: Boolean = true,
    view: BodyView = BodyView.FULL,
    showLabels: Boolean = true,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (side in BodySide.entries) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val inset = if (showLabels) 8.dp else 3.dp
                    MuscleBodyMap(side, Modifier.fillMaxWidth().padding(horizontal = inset), primary, secondary, selected, onMuscleClick, view)
                    if (showLabels) Text(
                        if (side == BodySide.FRONT) "Front" else "Back",
                        style = GymFitType.caption,
                        color = GymFit.colors.inkSubtle,
                    )
                }
            }
        }
        if (showLegend && (primary.isNotEmpty() || secondary.isNotEmpty())) MuscleLegend(Modifier.padding(top = 8.dp))
    }
}

@Composable
fun MuscleLegend(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(GymFit.colors.musclePrimary, "Main")
        LegendDot(GymFit.colors.muscleSecondary, "Helping")
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(10.dp)) { drawCircle(color) }
        Text(label, style = GymFitType.caption, color = GymFit.colors.inkMuted)
    }
}
