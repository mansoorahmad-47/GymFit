package com.gymfit.app

import com.gymfit.app.data.account.Backup
import com.gymfit.app.data.account.DriveException
import com.gymfit.app.data.account.DriveFile
import com.gymfit.app.data.account.DriveTokenException
import com.gymfit.app.data.account.Lost
import com.gymfit.app.data.account.SavedSteps
import com.gymfit.app.data.account.merge
import com.gymfit.app.data.account.mergeSteps
import com.gymfit.app.data.account.planSync
import com.gymfit.app.data.account.restored
import com.gymfit.app.data.account.withFilesOf
import com.gymfit.app.data.account.withoutFiles
import com.gymfit.app.data.chat.Conversation
import com.gymfit.app.data.chat.StoredChatImage
import com.gymfit.app.data.chat.StoredMessage
import com.gymfit.app.data.food.BodyProfile
import com.gymfit.app.data.food.Food
import com.gymfit.app.data.food.FoodEntry
import com.gymfit.app.data.food.FoodState
import com.gymfit.app.data.food.Nutrients
import com.gymfit.app.data.food.StepHistory
import com.gymfit.app.data.log.DayLog
import com.gymfit.app.data.log.LogState
import com.gymfit.app.data.plans.Plan
import com.gymfit.app.data.plans.PlanDay
import com.gymfit.app.data.plans.PlanExercise
import com.gymfit.app.data.plans.PlansState
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Saving to and getting back from the user's Google Drive. */
class BackupTest {

    private fun plan(id: String, name: String = id, at: Long = 1) = Plan(id = id, name = name, methodId = "ppl", days = emptyList(), createdAt = 1, updatedAt = at)
    private fun meal(id: String, date: String, kcal: Double = 100.0) = FoodEntry(date, Food("Roti", Nutrients(kcal = kcal)), id = id)
    private fun done(date: String, vararg ids: String, completed: Boolean = false) = DayLog(date, "p", "push", "Push", ids.toList(), 3, completed)

    private val full = Backup(
        plans = PlansState(listOf(plan("p"), plan("q")), "q"),
        log = LogState(listOf(done("2026-12-20", "a", "b", "c", completed = true), done("2026-12-24", "a"))),
        food = FoodState(BodyProfile(true, 1996, 180, 80.5), listOf(meal("m1", "2026-12-23"), meal("m2", "2026-12-24"))),
        steps = SavedSteps(mapOf("2026-12-23" to 8000, "2026-12-24" to 1000), mapOf("A" to mapOf("2026-12-23" to 8000, "2026-12-24" to 900))),
        chats = listOf(Conversation("c1", "Knees", 1, 5, listOf(StoredMessage("x", "user", "Hi", 1)))),
    )

    /** A phone with its own data, syncing the way DriveAccount does. */
    private class Phone(val id: String, var data: Backup = Backup()) {
        var base: Backup? = null
        var previous: Backup? = null
        var lost = Lost()
        var writes = 0

        /** Reads now; the answer writes later, so that two phones can overlap or an upload can get lost. */
        fun read(drive: Drive): () -> Unit {
            val theirs = drive.file?.let(Backup::decode)
            val (merged, write) = planSync(id, base, previous, data, theirs, lost)
            data = merged.copy(saves = emptyMap())
            base = merged
            if (write) previous = theirs
            lost = Lost()
            return { if (write) { drive.file = merged.encode(); writes++ } }
        }

        fun sync(drive: Drive) = read(drive)()
        val meals get() = data.food.entries.map { it.id }.toSet()
        fun eat(id: String) { data = data.copy(food = data.food.copy(entries = data.food.entries + FoodEntry("2026-12-25", Food("Roti", Nutrients(kcal = 100.0)), id = id))) }
        fun remove(id: String) { data = data.copy(food = data.food.copy(entries = data.food.entries.filterNot { it.id == id })) }
    }

    private class Drive(var file: String? = null)

    private fun twoPhones(): Triple<Phone, Phone, Drive> {
        val drive = Drive()
        val a = Phone("A", full).also { it.sync(drive) }
        val b = Phone("B").also { it.sync(drive) }
        assertTrue(b.data.sameAs(full))
        return Triple(a, b, drive)
    }

    @Test
    fun aNewPhoneGetsEverythingBackAndThenNothingIsWritten() {
        val (a, b, drive) = twoPhones()
        val writes = a.writes + b.writes
        repeat(3) { a.sync(drive); b.sync(drive) }
        assertEquals(writes, a.writes + b.writes)
        assertTrue(a.data.sameAs(full) && b.data.sameAs(full))
    }

    @Test
    fun whatThisPhoneHasIsKeptAtTheFirstSignIn() {
        val drive = Drive()
        Phone("A", full).sync(drive)
        val b = Phone("B", Backup(plans = PlansState(listOf(plan("new")), "new"), food = FoodState(entries = listOf(meal("m0", "2026-12-22")))))
        b.sync(drive)
        assertEquals(listOf("new", "p", "q"), b.data.plans.plans.map { it.id })
        assertEquals("new", b.data.plans.activePlanId)
        assertEquals(listOf("m0", "m1", "m2"), b.data.food.entries.map { it.id })
        assertEquals(80.5, b.data.food.profile!!.weightKg, 0.0)
    }

    @Test
    fun deletedThingsStayDeletedOnBothPhones() {
        val (a, b, drive) = twoPhones()
        a.remove("m1")
        a.sync(drive); b.sync(drive); a.sync(drive)
        assertEquals(setOf("m2"), a.meals)
        assertEquals(setOf("m2"), b.meals)
    }

    @Test
    fun twoPhonesSavingAtTheSameMomentLoseNothing() {
        val (a, b, drive) = twoPhones()
        a.eat("a"); b.eat("b"); a.remove("m1")
        val finishA = a.read(drive)
        val finishB = b.read(drive)
        finishA(); finishB()
        repeat(2) { a.sync(drive); b.sync(drive) }
        assertEquals(setOf("m2", "a", "b"), a.meals)
        assertEquals(setOf("m2", "a", "b"), b.meals)
    }

    @Test
    fun anInterruptedUploadConfusesNothing() {
        for (arrives in listOf(true, false)) {
            val (a, b, drive) = twoPhones()
            a.eat("wrong")
            val upload = a.read(drive)
            if (arrives) upload()
            // The phone does not know what happened to it. The user takes the meal out again.
            a.remove("wrong"); a.remove("m1"); b.eat("b")
            b.sync(drive); a.sync(drive); b.sync(drive)
            assertEquals(setOf("m2", "b"), a.meals)
            assertEquals(setOf("m2", "b"), b.meals)
        }
    }

    @Test
    fun anUploadThatArrivesLateConfusesNothing() {
        val (a, b, drive) = twoPhones()
        // Sent, then taken back, then something new is saved; only now the first upload arrives.
        a.eat("wrong")
        val first = a.read(drive)
        a.remove("wrong"); a.sync(drive)
        a.eat("lunch"); a.sync(drive)
        first()
        a.sync(drive); b.sync(drive); a.sync(drive)
        assertEquals(setOf("m1", "m2", "lunch"), a.meals)
        assertEquals(setOf("m1", "m2", "lunch"), b.meals)
        // The same without a quiet sync in between.
        a.eat("wrong")
        val second = a.read(drive)
        a.remove("wrong"); a.eat("dinner"); a.sync(drive)
        second()
        a.sync(drive); b.sync(drive)
        assertEquals(setOf("m1", "m2", "lunch", "dinner"), b.meals)
    }

    @Test
    fun aCopyDeletedAndMadeAgainKeepsWhatIsNew() {
        val (a, b, drive) = twoPhones()
        // Phone B deletes the copy, eats something and signs in again, as if for the first time.
        drive.file = null
        val again = Phone("B", b.data).also { it.eat("new"); it.sync(drive) }
        a.sync(drive); again.sync(drive)
        assertEquals(setOf("m1", "m2", "new"), a.meals)
        assertEquals(setOf("m1", "m2", "new"), again.meals)
    }

    @Test
    fun aNewEmptyFileDeletesNothing() {
        val (a, b, drive) = twoPhones()
        // The copy was deleted, and an empty phone was the first to save again.
        drive.file = null
        Phone("C").sync(drive)
        b.sync(drive); a.sync(drive)
        assertTrue(b.data.sameAs(full) && a.data.sameAs(full))
        // Without any file the phone fills it again.
        drive.file = null
        a.sync(drive)
        assertTrue(Backup.decode(drive.file!!).sameAs(full))
    }

    @Test
    fun aDamagedFileOnThePhoneComesBackFromDrive() {
        val (a, b, drive) = twoPhones()
        a.data = a.data.copy(food = FoodState(entries = listOf(meal("new", "2026-12-26"))))
        a.lost = Lost(food = true)
        a.sync(drive); b.sync(drive)
        assertEquals(setOf("m1", "m2", "new"), a.meals)
        assertEquals(setOf("m1", "m2", "new"), b.meals)
        assertEquals(80.5, a.data.food.profile!!.weightKg, 0.0)
    }

    @Test
    fun changesInsideOneThingComeTogether() {
        fun day(id: String, vararg exercises: String) = PlanDay(id, id, exercises = exercises.map { PlanExercise(id = it, exerciseId = it) })
        fun chat(at: Long, vararg messages: Pair<String, Long>) = Conversation("c", "Knees", 1, at, messages.map { StoredMessage(it.first, "user", it.first, it.second) })
        val base = Backup(
            plans = PlansState(listOf(plan("p", at = 1).copy(days = listOf(day("push", "a", "b"), day("pull", "c"))))),
            log = LogState(listOf(done("2026-12-24", "a", "b"))), chats = listOf(chat(1, "q1" to 1)),
        )
        val mine = Backup(
            plans = PlansState(listOf(plan("p", at = 5).copy(days = listOf(day("push", "a", "b", "x"), day("pull", "c"))))),
            log = LogState(listOf(done("2026-12-24", "a", "b", "c"))), chats = listOf(chat(5, "q1" to 1, "mine" to 5)),
        )
        val theirs = Backup(
            plans = PlansState(listOf(plan("p", "Renamed", 3).copy(days = listOf(day("push", "b"), day("pull", "c", "y"))))),
            log = LogState(listOf(done("2026-12-24", "b", "d"))), chats = listOf(chat(4, "q1" to 1, "theirs" to 4)),
        )
        val merged = merge(base, mine, theirs)
        val plan = merged.plans.plans.single()
        assertEquals("Renamed", plan.name)
        assertEquals(listOf(listOf("b", "x"), listOf("c", "y")), plan.days.map { d -> d.exercises.map { it.id } })
        // "a" was taken off on the other phone, "c" and "d" are new on one each: all three of the day are done.
        assertEquals(setOf("b", "c", "d"), merged.log.days.single().done.toSet())
        assertTrue(merged.log.days.single().completed)
        assertEquals(listOf("q1", "theirs", "mine"), merged.chats.single().messages.map { it.id })
        assertTrue(merged.sameAs(merge(base, theirs, mine)))
        // Its own time: the coach's Undo would take the other phone's change away too.
        assertEquals(6, plan.updatedAt)
    }

    @Test
    fun aDeletedPlanThatWasChangedElsewhereStays() {
        val without = full.copy(plans = PlansState(listOf(plan("q")), "q"))
        val changed = full.copy(plans = PlansState(listOf(plan("p", "Better", 7), plan("q")), "q"))
        assertEquals(setOf("p", "q"), merge(full, without, changed).plans.plans.map { it.id }.toSet())
    }

    @Test
    fun manyChatsOfTwoPhonesAllStay() {
        fun chats(phone: String) = (1..45).map { Conversation("$phone$it", "", 1, it.toLong()) }
        val drive = Drive()
        val a = Phone("A", Backup(chats = chats("a"))).also { it.sync(drive) }
        val b = Phone("B", Backup(chats = chats("b"))).also { it.sync(drive) }
        a.sync(drive)
        assertEquals(90, a.data.chats.size)
        assertEquals(90, b.data.chats.size)
    }

    private val day: LocalDate = LocalDate.of(2026, 12, 24)
    private fun StepHistory.syncedWith(theirs: SavedSteps, base: SavedSteps = SavedSteps(), phone: String = "A") =
        restored(mergeSteps(base, SavedSteps.of(this, phone), theirs), phone)

    @Test
    fun stepsAreNotCountedTwiceAfterAReinstall() {
        val back = StepHistory().syncedWith(full.steps)
        assertEquals(1000, back.on(day))
        // Google Play services still knows the 900 steps, and counts on.
        assertEquals(1000, back.merge(mapOf(day to 900)).on(day))
        assertEquals(1050, back.merge(mapOf(day to 950)).on(day))
        // Read before signing in: the number with the user's change stays.
        assertEquals(1000, StepHistory(mapOf("2026-12-24" to 900)).syncedWith(full.steps).on(day))
    }

    @Test
    fun aNewPhoneCountsOnFromTheOldOne() {
        val new = StepHistory().syncedWith(full.steps, phone = "B")
        assertEquals(1000, new.on(day))
        assertEquals(1300, new.merge(mapOf(day to 300)).on(day))
        assertEquals(50, new.merge(mapOf(day to 300)).changed(day, 0).merge(mapOf(day to 350)).on(day))
        // The old phone takes over what the new one shows, and goes on from there.
        val saved = mergeSteps(full.steps, SavedSteps.of(new.merge(mapOf(day to 300)), "B"), full.steps)
        val old = StepHistory(mapOf("2026-12-23" to 8000, "2026-12-24" to 900), mapOf("2026-12-24" to 100)).syncedWith(saved, base = full.steps)
        assertEquals(1300, old.on(day))
        assertEquals(1310, old.merge(mapOf(day to 910)).on(day))
        assertEquals(8000, old.on(day.minusDays(1)))
    }

    @Test
    fun aResetIsNotUndoneByTheOtherPhone() {
        fun steps(n: Int) = SavedSteps(mapOf("2026-12-24" to n))
        fun merged(mine: Int, theirs: Int) = mergeSteps(steps(8000), steps(mine), steps(theirs)).shown.getValue("2026-12-24")
        assertEquals(100, merged(8100, 0))
        assertEquals(100, merged(0, 8100))
        assertEquals(5200, merged(5000, 8200))
        // Both phones carried along count the same walk.
        assertEquals(9000, merged(9000, 8900))
        assertEquals(0, merged(0, 8000))
    }

    /** The step history of one phone, syncing with the shown and counted numbers in [drive]. */
    private inner class Walker(val id: String) {
        var history = StepHistory()
        private var base = SavedSteps()
        private var raw = 0
        val shown get() = history.on(day)
        fun walk(n: Int) { raw += n; history = history.merge(mapOf(day to raw)) }
        fun type(n: Int) { history = history.changed(day, n) }
        fun sync(drive: MutableList<SavedSteps>) {
            val merged = mergeSteps(base, SavedSteps.of(history, id), drive.last())
            history = history.restored(merged, id)
            base = merged
            drive += merged
        }
    }

    @Test
    fun aResetReachesAPhoneThatDidNotCountThatDay() {
        val drive = mutableListOf(SavedSteps())
        val a = Walker("A")
        val b = Walker("B")
        a.walk(900); a.sync(drive); b.sync(drive)
        a.type(0); a.sync(drive)
        repeat(3) { b.sync(drive); a.sync(drive) }
        assertEquals(0, a.shown)
        assertEquals(0, b.shown)
    }

    @Test
    fun twoSyncedPhonesCountLikeOne() {
        val random = Random(7)
        repeat(300) {
            val drive = mutableListOf(SavedSteps())
            val phones = listOf(Walker("A"), Walker("B"))
            var expected = 0
            repeat(12) {
                val phone = phones[random.nextInt(2)]
                when (random.nextInt(4)) {
                    0 -> { phone.type(0); expected = 0 }
                    1 -> random.nextInt(9000).let { n -> phone.type(n); expected = n }
                    else -> random.nextInt(1, 900).let { n -> phone.walk(n); expected += n }
                }
                phone.sync(drive)
                repeat(random.nextInt(1, 4)) { phones.shuffled(random).forEach { it.sync(drive) } }
                phones.forEach { it.sync(drive) }
                assertEquals(listOf(expected, expected), phones.map { it.shown })
            }
        }
    }

    @Test
    fun stepsCopiedByAndroidToANewPhoneCountOn() {
        val old = StepHistory(mapOf("2026-12-24" to 8000), mapOf("2026-12-24" to 100)).ownedBy("A")
        assertEquals(old, old.ownedBy("A"))
        val new = old.ownedBy("B")
        assertEquals(8100, new.on(day))
        assertEquals(8400, new.merge(mapOf(day to 300)).on(day))
        assertEquals(50, new.merge(mapOf(day to 300)).changed(day, 0).merge(mapOf(day to 350)).on(day))
    }

    @Test
    fun photosStayOnThePhone() {
        val photo = StoredMessage("x", "user", "", 1, images = listOf(StoredChatImage("a.jpg")))
        val chat = Conversation("c1", "Lunch", 1, 5, listOf(photo, StoredMessage("y", "assistant", "Looks good", 2)))
        val saved = Backup.of(PlansState(lost = true), LogState(lost = true), FoodState(lost = true), SavedSteps(), listOf(chat))
        assertEquals("(Photo)", saved.chats.single().messages.first().content)
        assertTrue("a.jpg" !in saved.encode())
        assertEquals(PlansState(), saved.plans)
        // This phone keeps its own photos; a new phone shows the note.
        assertEquals(listOf(chat), saved.chats.withFilesOf(listOf(chat)))
        assertEquals(listOf(chat.withoutFiles()), saved.chats.withFilesOf(emptyList()))
    }

    @Test
    fun filesThatCannotBeReadAreRefused() {
        assertThrows(DriveException::class.java) { Backup.decode("not json") }
        assertThrows(DriveException::class.java) { Backup.decode("""{"plans": 5}""") }
        assertThrows(DriveException::class.java) { Backup.decode("""{"app":"GymFit","format":${Backup.FORMAT + 1}}""") }
    }

    /** Answers like Google Drive, with one app folder in memory. */
    private class FakeDrive {
        val saved = linkedMapOf<String, String>()
        val calls = mutableListOf<String>()
        var fail: Pair<Int, String>? = null

        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val r = chain.request()
            calls += "${r.method} ${r.url.encodedPath}"
            assertEquals("Bearer token", r.header("Authorization"))
            val (code, body) = fail ?: answer(r)
            Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("-").body(body.toResponseBody()).build()
        }.build()

        private fun answer(r: Request): Pair<Int, String> {
            val body = r.body?.let { b -> Buffer().also(b::writeTo).readUtf8() }.orEmpty()
            val id = r.url.pathSegments.last()
            return when {
                r.url.encodedPath == "/drive/v3/about" -> 200 to """{"user":{"emailAddress":"me@example.com"}}"""
                r.method == "GET" && id == "files" -> {
                    assertEquals("appDataFolder", r.url.queryParameter("spaces"))
                    200 to """{"files":[${saved.keys.joinToString { "{\"id\":\"$it\"}" }}]}"""
                }
                r.method == "GET" -> 200 to saved.getValue(id)
                r.method == "POST" -> {
                    assertTrue(r.body!!.contentType().toString().startsWith("multipart/related; boundary="))
                    assertTrue("\"parents\":[\"appDataFolder\"]" in body && "\"name\":\"gymfit.json\"" in body)
                    saved["f1"] = body.substringAfterLast("\r\n\r\n").substringBeforeLast("\r\n--")
                    200 to "{}"
                }
                r.method == "PATCH" -> 200 to "{}".also { saved[id] = body }
                r.method == "DELETE" -> 204 to "".also { saved -= id }
                else -> 400 to ""
            }
        }
    }

    @Test
    fun driveKeepsOneFile() = runBlocking {
        val fake = FakeDrive()
        val drive = DriveFile(fake.http)
        assertEquals(null, drive.find("token"))
        drive.write("token", null, full.encode())
        val id = drive.find("token")!!
        assertEquals(full, Backup.decode(drive.read("token", id)))
        drive.write("token", id, Backup().encode())
        assertEquals(Backup(), Backup.decode(drive.read("token", id)))
        assertEquals("me@example.com", drive.account("token"))
        drive.deleteAll("token")
        assertEquals(null, drive.find("token"))
        assertTrue("PATCH /upload/drive/v3/files/f1" in fake.calls && "POST /upload/drive/v3/files" in fake.calls)
    }

    @Test
    fun driveProblemsAreToldApart() {
        val fake = FakeDrive()
        val drive = DriveFile(fake.http)
        fake.fail = 401 to ""
        assertThrows(DriveTokenException::class.java) { runBlocking { drive.find("token") } }
        fake.fail = 403 to """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}"""
        assertThrows(DriveException::class.java) { runBlocking { drive.write("token", "f1", "{}") } }
        fake.fail = 403 to """{"error":{"errors":[{"reason":"domainPolicy"}]}}"""
        assertTrue("administrator" in assertThrows(DriveException::class.java) { runBlocking { drive.find("token") } }.message!!)
        fake.fail = 500 to ""
        assertThrows(java.io.IOException::class.java) { runBlocking { drive.find("token") } }
    }
}
