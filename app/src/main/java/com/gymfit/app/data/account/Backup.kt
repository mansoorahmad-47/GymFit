package com.gymfit.app.data.account

import com.gymfit.app.core.AppJson
import com.gymfit.app.data.chat.ChatRepository
import com.gymfit.app.data.chat.Conversation
import com.gymfit.app.data.chat.StoredMessage
import com.gymfit.app.data.food.FoodState
import com.gymfit.app.data.food.StepHistory
import com.gymfit.app.data.log.DayLog
import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlansState
import com.gymfit.app.data.plans.withoutRepeats
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** Something the user should read as it is. */
class DriveException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Everything the user recorded, as one file in their own Google Drive.
 * AI keys, app settings, photos and voice notes stay on the phone.
 */
@Serializable
data class Backup(
    val app: String = APP,
    val format: Int = FORMAT,
    val plans: PlansState = PlansState(),
    val log: LogState = LogState(),
    val food: FoodState = FoodState(),
    val steps: SavedSteps = SavedSteps(),
    val chats: List<Conversation> = emptyList(),
    /** How often each phone has saved, to notice when one phone's save was overwritten or the file is a new one. */
    val saves: Map<String, Long> = emptyMap(),
) {
    fun encode(): String {
        // Keep older installations compatible until there is data they could overwrite.
        val version = if (food.cardio.isEmpty() && food.stepGoal == 10_000) 1 else FORMAT
        return AppJson.encodeToString(serializer(), copy(format = version))
    }

    /** The same data, whatever the order of the lists and who saved it. */
    fun sameAs(other: Backup): Boolean = sorted() == other.sorted()

    private fun sorted() = copy(
        plans = plans.copy(plans = plans.plans.sortedBy { it.id }),
        log = LogState(log.days.map { it.copy(done = it.done.sorted()) }.sortedBy { it.key.toString() }),
        food = food.copy(entries = food.entries.sortedBy { it.id }, cardio = food.cardio.sortedBy { it.id }),
        chats = chats.sortedBy { it.id },
        saves = emptyMap(),
    )

    companion object {
        const val APP = "GymFit"
        const val FORMAT = 2

        /** Refuses a file it can't fully understand: saving over it would lose what is in there. */
        fun decode(text: String): Backup {
            val backup = try {
                AppJson.decodeFromString(serializer(), text)
            } catch (e: IllegalArgumentException) {
                // SerializationException is one too.
                throw DriveException("The copy in your Google Drive can’t be read.", e)
            }
            if (backup.format > FORMAT) throw DriveException("The copy in your Google Drive was made by a newer GymFit. Update the app.")
            return backup.copy(format = FORMAT)
        }

        fun of(plans: PlansState, log: LogState, food: FoodState, steps: SavedSteps, chats: List<Conversation>) = Backup(
            plans = plans.copy(lost = false), log = log.copy(lost = false), food = food.copy(lost = false),
            steps = steps, chats = chats.map { it.withoutFiles() },
        )
    }
}

/** Data files that were damaged on this phone and started again empty. What is missing there was not deleted by the user. */
data class Lost(val plans: Boolean = false, val log: Boolean = false, val food: Boolean = false, val steps: Boolean = false, val chats: Boolean = false) {
    internal fun forgottenIn(base: Backup) = base.copy(
        plans = if (plans) PlansState() else base.plans,
        log = if (log) LogState() else base.log,
        food = if (food) FoodState() else base.food,
        steps = if (steps) SavedSteps() else base.steps,
        chats = if (chats) emptyList() else base.chats,
    )
}

/** What phone and Drive should both hold, and whether the Drive file has to be written for that. */
internal data class SyncPlan(val merged: Backup, val write: Boolean)

/**
 * [base] is what [phone] and Drive had in common after the last sync, [previous] what was in Drive before this phone's last save.
 * [theirs] is the Drive file now, null when there is none.
 */
internal fun planSync(phone: String, base: Backup?, previous: Backup?, mine: Backup, theirs: Backup?, lost: Lost = Lost()): SyncPlan {
    // A version counts as common only while Drive still has every save it knew. Otherwise something in it was overwritten,
    // or the file is a new one, and what is missing there was not deleted by anyone.
    val own = base?.saves?.get(phone) ?: 0
    // An older save of this same phone that arrived late, over a newer one: the phone already knows everything in it.
    val older = theirs?.takeIf { (it.saves[phone] ?: own) < own && it.saves - phone == base?.saves.orEmpty() - phone }
    val common = older ?: listOfNotNull(base, previous).firstOrNull { b -> theirs != null && b.saves.all { (id, n) -> (theirs.saves[id] ?: 0) >= n } }
    val merged = merge(lost.forgottenIn(common ?: Backup()), mine, theirs ?: Backup())
    val saves = theirs?.saves.orEmpty()
    // Also when Drive is behind in counting, so that no number is used twice.
    val write = theirs == null || !merged.sameAs(theirs) || (saves[phone] ?: 0) < own
    val next = maxOf(saves[phone] ?: 0, own) + 1
    return SyncPlan(merged.copy(saves = if (write) saves + (phone to next) else saves), write)
}

/**
 * Brings two versions together that both started as [base]. An item changed or deleted on one side only follows that side.
 * When both sides changed it, [both] decides (it gets the base item too); a deleted item that was changed on the other side stays.
 */
internal fun <K, T : Any> merge(base: Map<K, T>, mine: Map<K, T>, theirs: Map<K, T>, both: (T?, T, T) -> T?): Map<K, T> =
    (mine.keys + theirs.keys).mapNotNull { key ->
        val b = base[key]
        val m = mine[key]
        val t = theirs[key]
        val item = when {
            m == t -> m
            m == b -> t
            t == b -> m
            m == null -> t
            t == null -> m
            else -> both(b, m, t)
        }
        item?.let { key to it }
    }.toMap()

private fun <K, T : Any> merge(base: List<T>?, mine: List<T>, theirs: List<T>, key: (T) -> K, both: (T?, T, T) -> T?): List<T> =
    merge(base.orEmpty().associateBy(key), mine.associateBy(key), theirs.associateBy(key), both).values.toList()

/** One value instead of a list: mine, unless only the other side changed it. */
private fun <T> pick(base: T?, mine: T, theirs: T): T = if (mine == base) theirs else mine

/** The later version first. Both phones have to agree, also when the times are equal. */
private fun <T : Any> latest(a: T, b: T, at: (T) -> Long): Pair<T, T> =
    if (compareValuesBy(a, b, at, { it.toString() }) >= 0) a to b else b to a

private val DayLog.key get() = listOf(date, planId, dayId, manual)

private fun mergePlan(base: Plan?, a: Plan, b: Plan): Plan {
    val (late, early) = latest(a, b) { it.updatedAt }
    val both = late.copy(
        name = pick(base?.name, late.name, early.name),
        notes = pick(base?.notes, late.notes, early.notes),
        days = merge(base?.days, late.days, early.days, { it.id }) { day, l, e ->
            l.copy(
                name = pick(day?.name, l.name, e.name),
                focus = pick(day?.focus, l.focus, e.focus),
                exercises = merge(day?.exercises, l.exercises, e.exercises, { it.id }) { _, x, _ -> x },
            )
        },
    ).withoutRepeats()
    // A combined plan gets its own time: the coach offers Undo only while nothing else has changed the plan.
    return if (both == late) late else both.copy(updatedAt = late.updatedAt + 1)
}

private fun mergeLog(base: DayLog?, mine: DayLog, theirs: DayLog): DayLog? {
    val before = base?.done.orEmpty()
    // Ticked on both sides, or new on one. A tick that is gone on one side was taken off there.
    val done = (mine.done + theirs.done).distinct().filter { (it in mine.done && it in theirs.done) || it !in before }
    if (done.isEmpty() && !mine.manual) return null
    val total = maxOf(mine.total, theirs.total)
    return mine.copy(
        done = done, total = total,
        completed = listOf(mine, theirs).any { it.completed && done.containsAll(it.done) } || (total > 0 && done.size >= total),
    )
}

private fun mergeChat(base: Conversation?, a: Conversation, b: Conversation): Conversation {
    val (late, early) = latest(a, b) { it.updatedAt }
    val named = if (pick(base?.title, late.title, early.title) == late.title) late else early
    return late.copy(
        title = named.title, hasCustomTitle = named.hasCustomTitle,
        messages = merge(base?.messages, late.messages, early.messages, { it.id }) { _, l, e -> if (e.undone) e else l }
            .sortedBy { it.at }.takeLast(ChatRepository.MAX_MESSAGES),
    )
}

/** Three-way merge of all data; see [merge]. */
internal fun merge(base: Backup, mine: Backup, theirs: Backup): Backup {
    val plans = merge(base.plans.plans, mine.plans.plans, theirs.plans.plans, { it.id }, ::mergePlan)
    val active = pick(base.plans.activePlanId, mine.plans.activePlanId, theirs.plans.activePlanId)
    return Backup(
        plans = PlansState(plans, active?.takeIf { id -> plans.any { it.id == id } }),
        log = LogState(merge(base.log.days, mine.log.days, theirs.log.days, { it.key }, ::mergeLog).sortedBy { it.date }),
        food = FoodState(
            pick(base.food.profile, mine.food.profile, theirs.food.profile),
            merge(base.food.entries, mine.food.entries, theirs.food.entries, { it.id }) { _, m, _ -> m }.sortedBy { it.date },
            cardio = merge(base.food.cardio, mine.food.cardio, theirs.food.cardio, { it.id }) { _, a, b ->
                latest(a, b) { it.updatedAt }.first
            }.sortedBy { it.date },
            stepGoal = pick(base.food.stepGoal, mine.food.stepGoal, theirs.food.stepGoal),
        ),
        steps = mergeSteps(base.steps, mine.steps, theirs.steps),
        chats = merge(base.chats, mine.chats, theirs.chats, { it.id }, ::mergeChat).sortedByDescending { it.updatedAt },
    )
}

/**
 * Steps in the Drive file. [shown] is the number of each day the user sees; [counted] is what each phone counted itself,
 * so that a phone does not add its own steps a second time after GymFit is installed again.
 */
@Serializable
data class SavedSteps(val shown: Map<String, Int> = emptyMap(), val counted: Map<String, Map<String, Int>> = emptyMap()) {
    companion object {
        fun of(history: StepHistory, phone: String) = SavedSteps(
            (history.days.keys + history.changes.keys).associateWith { history.on(it) },
            if (history.days.isEmpty()) emptyMap() else mapOf(phone to history.days),
        )
    }
}

internal fun mergeSteps(base: SavedSteps, mine: SavedSteps, theirs: SavedSteps) = SavedSteps(
    shown = merge(base.shown, mine.shown, theirs.shown) { before, m, t ->
        val from = before ?: 0
        // Phones carried together count the same steps, so the higher number is right. A number that went down
        // was corrected by hand: that counts, plus what the other phone walked.
        if (m >= from && t >= from) maxOf(m, t) else (m + t - from).coerceAtLeast(0)
    },
    counted = (mine.counted.keys + theirs.counted.keys).associateWith { phone ->
        val a = mine.counted[phone].orEmpty()
        val b = theirs.counted[phone].orEmpty()
        (a.keys + b.keys).associateWith { maxOf(a[it] ?: 0, b[it] ?: 0) }
    },
)

/**
 * Shows the days of [saved] on [phone]. Its own count goes on from where it was.
 * A change of 0 stays in the list: without it, a day reset to 0 would look like one that was removed here.
 */
internal fun StepHistory.restored(saved: SavedSteps, phone: String): StepHistory {
    val known = saved.counted[phone].orEmpty()
    val days = (days.keys + known.keys).associateWith { maxOf(days[it] ?: 0, known[it] ?: 0) }
    return copy(days = days, changes = saved.shown.mapValues { (date, n) -> n - (days[date] ?: 0) }, lost = false)
}

/** Photos and voice notes are not saved; a message that was nothing else says so. */
internal fun Conversation.withoutFiles(): Conversation = copy(messages = messages.map { it.withoutFiles() })

private fun StoredMessage.withoutFiles(): StoredMessage = if (images.isEmpty()) this else copy(
    content = content.ifBlank { if (images.all { it.isAudio }) "(Voice note)" else "(Photo)" },
    images = emptyList(),
)

/** Gives chats that come out of a [Backup] their photos and voice notes back, as far as [mine] has them. */
internal fun List<Conversation>.withFilesOf(mine: List<Conversation>): List<Conversation> {
    val messages = mine.flatMap { it.messages }.filter { it.images.isNotEmpty() }.associateBy { it.id }
    return if (messages.isEmpty()) this else map { chat ->
        chat.copy(messages = chat.messages.map { m -> messages[m.id]?.takeIf { it.withoutFiles() == m } ?: m })
    }
}
