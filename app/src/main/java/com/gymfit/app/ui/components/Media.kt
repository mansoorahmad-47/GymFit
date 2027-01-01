package com.gymfit.app.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gymfit.app.LocalAppContainer
import com.gymfit.app.anim.ExerciseAnimation
import com.gymfit.app.bodymap.BodySide
import com.gymfit.app.bodymap.BodyView
import com.gymfit.app.bodymap.MuscleBodyMap
import com.gymfit.app.data.model.Exercise
import com.gymfit.app.data.model.Muscle
import com.gymfit.app.data.model.MusclePart
import com.gymfit.app.ui.theme.GymFit
import com.gymfit.app.ui.theme.GymFitType

/**
 * Realistic exercise clips. A clip is a looping MP4 in res/raw named `clip_<exercise id>.mp4`
 * (for example `clip_barbell_bench_press.mp4`). Exercises without one show the animated guide.
 */
class ClipRepository(private val context: Context) {
    private val ids = HashMap<String, Int>()

    @SuppressLint("DiscouragedApi")
    fun clipFor(exercise: Exercise): Int? {
        val id = ids.getOrPut(exercise.id) { context.resources.getIdentifier("clip_${exercise.id}", "raw", context.packageName) }
        return id.takeIf { it != 0 }
    }

    fun uriFor(resId: Int): Uri = "android.resource://${context.packageName}/$resId".toUri()

    private val pictureIds = HashMap<String, Int>()

    /** Picture for instruction step [index] (0-based): res/drawable-nodpi/step_<exercise id>_<index + 1>. */
    fun stepPictureFor(exercise: Exercise, index: Int): Int? =
        drawable("step_${exercise.id}_${index + 1}")

    fun thumbnailFor(exercise: Exercise): Int? =
        exercise.thumbnailStep?.let { stepPictureFor(exercise, it - 1) }
            ?: drawable("thumb_${exercise.id}")

    @SuppressLint("DiscouragedApi")
    private fun drawable(name: String): Int? {
        val id = pictureIds.getOrPut(name) { context.resources.getIdentifier(name, "drawable", context.packageName) }
        return id.takeIf { it != 0 }
    }
}

/** What the media area is showing. */
enum class MediaKind(val label: String) { VIDEO("Video"), ANIMATION("Animation") }

/**
 * Swipes that start on the media stay there: they move between the video and the animation,
 * and never reach a pager around it (such as the plan's exercise cards).
 */
private val KeepSwipeInside = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset(available.x, 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(available.x, 0f)
}

/**
 * The exercise's realistic video first and the app's animated guide next: swipe sideways on the
 * media to switch. Exercises without a video show the animation only. [overlay] draws badges and
 * buttons on top and is told which of the two is showing.
 */
@Composable
fun ExerciseMedia(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    speed: Float = 1f,
    showFallbackLabel: Boolean = false,
    fallbackAspect: Float = 16f / 9f,
    /** Where the "● ○ Video" page indicator sits, clear of the caller's own buttons. */
    indicatorAlignment: Alignment = Alignment.BottomCenter,
    overlay: @Composable BoxScope.(MediaKind) -> Unit = {},
) {
    val container = LocalAppContainer.current
    val clip = remember(exercise.id, container.clips) {
        container.clips.clipFor(exercise)?.let { LoopingClip(container.clips.uriFor(it)) }
    }
    // Fit the whole panel to the decoded video, including when height is capped on wide screens.
    val frame = modifier.wrapContentWidth().aspectRatio(clip?.aspect ?: fallbackAspect)
    Box(frame.clip(RoundedCornerShape(14.dp)).background(GymFit.colors.surfaceRaised)) {
        if (clip == null) {
            ExerciseAnimation(exercise, Modifier.fillMaxSize().padding(8.dp), playing = playing, speed = speed, showMuscles = true)
            if (showFallbackLabel) {
                Text(
                    "No video yet · showing animated guide",
                    Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(999.dp)).background(GymFit.colors.bg).padding(horizontal = 10.dp, vertical = 6.dp),
                    style = GymFitType.caption,
                    color = GymFit.colors.inkMuted,
                )
            }
            overlay(MediaKind.ANIMATION)
            return@Box
        }
        val kinds = MediaKind.entries
        val pager = rememberPagerState(pageCount = { kinds.size })
        HorizontalPager(pager, Modifier.fillMaxSize().nestedScroll(KeepSwipeInside), beyondViewportPageCount = 1) { page ->
            when (kinds[page]) {
                MediaKind.VIDEO -> ClipPlayer(clip, playing && pager.currentPage == page, speed, exercise.name, Modifier.fillMaxSize())
                MediaKind.ANIMATION -> ExerciseAnimation(
                    exercise, Modifier.fillMaxSize().padding(8.dp),
                    playing = playing && pager.currentPage == page, speed = speed, showMuscles = true,
                )
            }
        }
        MediaDots(kinds[pager.currentPage], pager.currentPage, kinds.size, Modifier.align(indicatorAlignment).padding(10.dp))
        overlay(kinds[pager.currentPage])
    }
}

/** "● ○ Video": which page of the media is showing; tells people they can swipe. */
@Composable
private fun MediaDots(kind: MediaKind, current: Int, count: Int, modifier: Modifier) {
    val c = GymFit.colors
    Row(
        modifier.clip(RoundedCornerShape(999.dp)).background(c.bg.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 5.dp)
            .semantics { contentDescription = "Showing ${kind.label.lowercase()}, ${current + 1} of $count. Swipe the media to switch." },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            Box(Modifier.padding(end = 4.dp).size(6.dp).clip(CircleShape).background(if (i == current) c.accent else c.inkSubtle))
        }
        Text(kind.label, style = GymFitType.caption, color = c.ink, modifier = Modifier.padding(start = 2.dp))
    }
}

/** Changing the speed also starts playback, and fails if the player isn't ready; both are fine here. */
private fun setSpeed(mp: MediaPlayer, speed: Float) {
    try {
        if (mp.playbackParams.speed != speed) mp.playbackParams = mp.playbackParams.setSpeed(speed)
    } catch (_: IllegalStateException) {
    } catch (_: IllegalArgumentException) {
    }
}

/**
 * A muted, looping clip drawn into a TextureView. Unlike VideoView's SurfaceView, a TextureView is
 * part of the normal drawing, so it slides and fades with the screen during transitions instead of
 * flashing or lagging behind. Plays only while [playing] and the screen is at least started.
 */
@Composable
private fun ClipPlayer(clip: LoopingClip, playing: Boolean, speed: Float, name: String, modifier: Modifier) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsState()
    val play = playing && state.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(clip, play, speed) { clip.set(play, speed) }
    Box(modifier.semantics { contentDescription = "Video showing how to do $name" }, contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx -> TextureView(ctx).apply { surfaceTextureListener = clip.listener(ctx) } },
            onRelease = { clip.release() },
        )
    }
}

/** Single background executor so MediaPlayer.release() never blocks UI transitions when leaving an exercise. */
private val mediaReleaseExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

/** One MediaPlayer bound to a TextureView's surface; recreated whenever the surface comes back. */
private class LoopingClip(private val uri: Uri) {
    /** Width / height of the video; the clips are 854x480. */
    var aspect by mutableFloatStateOf(16f / 9f)
        private set
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared = false
    private var playing = false
    private var speed = 1f

    fun listener(context: Context) = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = open(context, Surface(texture))
        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            release()
            return true
        }
        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
    }

    fun set(playing: Boolean, speed: Float) {
        this.playing = playing
        this.speed = speed
        apply()
    }

    private fun open(context: Context, target: Surface) {
        release()
        surface = target
        player = MediaPlayer().apply {
            try {
                setSurface(target)
                setDataSource(context, uri)
                isLooping = true
                setVolume(0f, 0f)
                setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) aspect = w.toFloat() / h }
                setOnPreparedListener {
                    prepared = true
                    if (!playing) seekTo(0) // shows the first frame instead of an empty box
                    apply()
                }
                prepareAsync()
            } catch (_: Exception) {
                release()
            }
        }
    }

    private fun apply() {
        val mp = player?.takeIf { prepared } ?: return
        try {
            if (playing) {
                setSpeed(mp, speed)
                if (!mp.isPlaying) mp.start()
            } else if (mp.isPlaying) mp.pause()
        } catch (_: IllegalStateException) {
        }
    }

    fun release() {
        val mp = player
        val s = surface
        player = null
        surface = null
        prepared = false
        if (mp != null || s != null) {
            mediaReleaseExecutor.execute {
                try { mp?.setSurface(null) } catch (_: Exception) {}
                try { mp?.release() } catch (_: Exception) {}
                try { s?.release() } catch (_: Exception) {}
            }
        }
    }
}

/** Keep the full pose visible even in compact picker and swap rows. */
@Composable
fun ExerciseThumb(exercise: Exercise, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    MovementPhoto(exercise, modifier.size(width = size * 4 / 3, height = size))
}

/** Small anatomy figure showing [primary] (and [secondary]), or only [part] of it, on whichever side shows them. */
@Composable
fun MuscleFigure(primary: Set<Muscle>, secondary: Set<Muscle>, modifier: Modifier = Modifier, width: Dp = 40.dp, part: MusclePart? = null) {
    val map = LocalAppContainer.current.bodyMap.map ?: return
    val side = remember(primary, part) {
        // A part that shows on both sides shows best from the back.
        val front = if (part != null) map.areas(BodySide.BACK, part).isEmpty() else map.front.any { it.muscle in primary }
        if (front) BodySide.FRONT else BodySide.BACK
    }
    val view = BodyView.forTargets(primary + secondary)
    MuscleBodyMap(side, modifier.width(width), primary = primary, secondary = secondary, view = view, parts = setOfNotNull(part))
}

/** "Barbell · also front delts, triceps outer heads" */
fun equipmentMeta(ex: Exercise): String =
    ex.equipment.label + if (ex.secondary.isNotEmpty()) " · also " + ex.secondary.take(2).joinToString(", ") { ex.nameOf(it).lowercase() } else ""

/** Thumbnail, name and one meta line; the standard tappable exercise row. */
@Composable
fun ExerciseListRow(exercise: Exercise, meta: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = GymFit.colors
    Column(modifier.padding(start = 24.dp)) {
        Hairline()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 82.dp).clickable(role = Role.Button, onClick = onClick).padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MovementPhoto(exercise, Modifier.width(92.dp).height(69.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(exercise.name, style = GymFitType.bodyStrong, color = c.ink)
                Text(meta, style = GymFitType.caption, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = c.inkSubtle)
        }
    }
}
