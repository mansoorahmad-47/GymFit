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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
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
import com.gymfit.app.data.model.MusclePart
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType
import kotlin.math.min
import kotlinx.serialization.Serializable

enum class BodySide { FRONT, BACK }

class BodyRegion(val muscle: Muscle, val halves: List<List<Offset>>)

/** Where [part] lies. Cut to the outline of its muscle, unless it is [free]: a muscle of its own beside that outline. */
class PartArea(val part: MusclePart, val free: Boolean, val halves: List<List<Offset>>)

class BodyMap(
    val width: Float,
    val height: Float,
    val front: List<BodyRegion>,
    val back: List<BodyRegion>,
    private val frontParts: List<PartArea>,
    private val backParts: List<PartArea>,
) {
    fun regions(side: BodySide) = if (side == BodySide.FRONT) front else back

    private fun areas(side: BodySide) = if (side == BodySide.FRONT) frontParts else backParts

    fun areas(side: BodySide, part: MusclePart) = areas(side).filter { it.part == part }

    /** Whether [p] is on [part]. */
    fun isOn(side: BodySide, part: MusclePart, p: Offset): Boolean = areas(side, part).any { area ->
        area.halves.any { contains(it, p) } &&
            (area.free || regions(side).any { r -> r.muscle == part.muscle && r.halves.any { contains(it, p) } })
    }

    /** Muscle under [p] (in map units), checking regions drawn last first and then the parts beside them, such as the shins. */
    fun hitTest(side: BodySide, p: Offset): Muscle? =
        regions(side).asReversed().firstOrNull { r -> r.halves.any { contains(it, p) } }?.muscle
            ?: areas(side).firstOrNull { a -> a.free && a.halves.any { contains(it, p) } }?.part?.muscle

    internal fun contains(poly: List<Offset>, p: Offset): Boolean {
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
private data class SideDto(val axis: Float, val regions: List<RegionDto>, val parts: List<PartDto>)

@Serializable
private data class RegionDto(val muscle: String, val pts: List<List<Float>>)

@Serializable
private data class PartDto(val part: String, val pts: List<List<Float>>, val free: Boolean)

/** Map points are pixels in one half of the artwork, reflected about each figure's spine. */
internal fun parseBodyMap(text: String): BodyMap {
    val dto = AppJson.decodeFromString(BodyMapDto.serializer(), text)
    fun halves(side: SideDto, pts: List<List<Float>>): List<List<Offset>> {
        val left = pts.map { Offset(it[0], it[1]) }
        return listOf(left, left.map { Offset(2 * side.axis - it.x, it.y) })
    }
    fun regions(side: SideDto) = side.regions.map { BodyRegion(requireNotNull(Muscle.fromId(it.muscle)), halves(side, it.pts)) }
    fun parts(side: SideDto) = side.parts.map { PartArea(requireNotNull(MusclePart.fromId(it.part)), it.free, halves(side, it.pts)) }
    return BodyMap(dto.width, dto.height, regions(dto.front), regions(dto.back), parts(dto.front), parts(dto.back))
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

/** Retain the original shading and muscle fibres. Red and yellow stay far apart, as parts of one muscle lie side by side. */
private fun muscleTint(tone: Color): ColorFilter {
    fun scale(channel: Float) = .15f + .57f * channel
    return ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        scale(tone.red), 0f, 0f, 0f, tone.red * 122f,
        0f, scale(tone.green), 0f, 0f, tone.green * 122f - 8f,
        0f, 0f, scale(tone.blue), 0f, tone.blue * 122f - 8f,
        0f, 0f, 0f, 1f, 0f,
    )))
}

// The artwork is the same in the light and the dark theme, so its colours are too.
private val MainColor = Color(0xFFFF5A4A)
private val HelpingColor = Color(0xFFFFD23F)
private val MainTint = muscleTint(MainColor)
private val HelpingTint = muscleTint(HelpingColor)

/** Explains a colour of the body map. The thin edge keeps the yellow visible on a light background. */
@Composable
fun MuscleColorDot(main: Boolean, modifier: Modifier = Modifier) {
    val edge = GymFit.colors.inkMuted
    Canvas(modifier.size(12.dp)) {
        drawCircle(if (main) MainColor else HelpingColor)
        drawCircle(edge, radius = size.minDimension / 2 - .5.dp.toPx(), alpha = .5f, style = Stroke(1.dp.toPx()))
    }
}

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

/** The outlines of [part] on [side], cut to its muscle; empty when the part can't be seen from there. */
private fun BodyMap.partPaths(side: BodySide, part: MusclePart): List<Path> {
    val muscle = regions(side).filter { it.muscle == part.muscle }.flatMap { it.halves }.map(::smoothClosedPath)
    return areas(side, part).flatMap { area ->
        if (area.free) area.halves.map(::smoothClosedPath)
        else area.halves.flatMap { half ->
            val cut = Path().apply {
                half.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
                close()
            }
            muscle.map { Path.combine(PathOperation.Intersect, it, cut) }.filterNot { it.isEmpty }
        }
    }
}

/**
 * Anatomical front or back view with [primary] muscles in red and [secondary] in yellow.
 * With [onMuscleClick] set, tapping a muscle reports it and [selected] is outlined.
 * [parts] are coloured like primary and [helpingParts] like secondary muscles; nothing else of their muscles is coloured.
 * A [selected] muscle without any is shown with the parts that lie beside its outline, such as the shins.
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
    parts: Set<MusclePart> = emptySet(),
    helpingParts: Set<MusclePart> = emptySet(),
) {
    val repository = LocalAppContainer.current.bodyMap
    val map = repository.map ?: return
    val anatomy = repository.anatomy
    val tokens = GymFit.colors
    val paths = remember(map, side) {
        map.regions(side).map { r -> r.muscle to r.halves.map(::smoothClosedPath) }
    }
    // Main parts come last: the brachialis and the biceps heads share an edge, where the main one should win.
    val partPaths = remember(map, side, parts, helpingParts) { (helpingParts + parts).map { it to map.partPaths(side, it) } }
    val besidePaths = remember(map, side, selected) {
        MusclePart.of(selected).flatMap { map.areas(side, it) }.filter { it.free }.flatMap { it.halves }.map(::smoothClosedPath)
    }
    // The tap handler outlives a recomposition, so it has to look up the newest callback.
    val click by rememberUpdatedState(onMuscleClick)
    val tap = if (onMuscleClick == null) Modifier else Modifier.pointerInput(map, side, view) {
        detectTapGestures { pos ->
            val k = min(size.width / map.width, size.height.toFloat() / view.height)
            val ox = (size.width - map.width * k) / 2f
            val oy = (size.height - view.height * k) / 2f
            val point = Offset((pos.x - ox) / k, (pos.y - oy) / k + view.top)
            if (point.y >= view.top && point.y < view.bottom) map.hitTest(side, point)?.let { click?.invoke(it) }
        }
    }
    val byParts = (parts + helpingParts).map { it.muscle }.toSet()
    fun described(muscles: Set<Muscle>, among: Set<MusclePart>) =
        partPaths.filter { (part, areas) -> part in among && areas.isNotEmpty() }.map { it.first.fullName } +
            (muscles - byParts).filter { m -> paths.any { it.first == m } }.map { it.label }
    val highlighted = (described(primary, parts) + described(secondary, helpingParts)).joinToString()
    Canvas(
        modifier
            .aspectRatio(map.width / view.height)
            .then(tap)
            .semantics {
                contentDescription = buildString {
                    append(if (side == BodySide.FRONT) "Body front view" else "Body back view")
                    if (highlighted.isNotEmpty()) append(", highlighted: $highlighted")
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
            fun colour(path: Path, tint: ColorFilter) =
                clipPath(path) { drawImage(anatomy, src, frame, destination, frame, colorFilter = tint) }
            fun tintOf(muscle: Muscle) = when (muscle) {
                in byParts -> null
                in primary -> MainTint
                in secondary -> HelpingTint
                else -> null
            }
            for ((part, areas) in partPaths) areas.forEach { colour(it, if (part in parts) MainTint else HelpingTint) }
            selected?.let(::tintOf)?.let { tint -> besidePaths.forEach { colour(it, tint) } }
            for ((muscle, halves) in paths) halves.forEach { path ->
                tintOf(muscle)?.let { colour(path, it) }
                if (muscle == selected) drawPath(path, tokens.accent, style = Stroke(width = 5f))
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
    parts: Set<MusclePart> = emptySet(),
    helpingParts: Set<MusclePart> = emptySet(),
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (side in BodySide.entries) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val inset = if (showLabels) 8.dp else 3.dp
                    MuscleBodyMap(side, Modifier.fillMaxWidth().padding(horizontal = inset), primary, secondary, selected, onMuscleClick, view, parts, helpingParts)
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
        LegendDot(main = true, "Main")
        LegendDot(main = false, "Helping")
    }
}

@Composable
private fun LegendDot(main: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MuscleColorDot(main)
        Text(label, style = GymFitType.caption, color = GymFit.colors.inkMuted)
    }
}
