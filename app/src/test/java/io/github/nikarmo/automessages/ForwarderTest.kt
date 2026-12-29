package io.github.nikarmo.automessages

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.MessagingStyle
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.nikarmo.automessages.Phone.DISCORD
import io.github.nikarmo.automessages.data.Car
import io.github.nikarmo.automessages.data.Journal
import io.github.nikarmo.automessages.data.Outcome
import io.github.nikarmo.automessages.data.Rules
import io.github.nikarmo.automessages.data.Settings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pl")
class ForwarderTest {
    private lateinit var forwarder: Forwarder
    private val now get() = System.currentTimeMillis()

    @Before fun drive() {
        Phone.install(DISCORD, "Discord", Color.rgb(88, 101, 242))
        Phone.registerReceivers()
        Settings.choose(DISCORD, true)
        forwarder = Robolectric.buildService(Forwarder::class.java).create().get()
        forwarder.onListenerConnected()
        connect(true)
    }

    @After fun end() {
        connect(false)
        forwarder.onDestroy()
        Phone.reset()
    }

    private fun connect(on: Boolean) {
        Car._connected.value = on
        Phone.idle()
    }

    private fun arrive(sbn: StatusBarNotification, importance: Int = NotificationManager.IMPORTANCE_HIGH) =
        forwarder.onNotificationPosted(sbn, Phone.rankings(sbn.key, importance))

    private fun remove(sbn: StatusBarNotification, reason: Int = NotificationListenerService.REASON_APP_CANCEL) =
        forwarder.onNotificationRemoved(sbn, Phone.rankings(), reason)

    private fun arrive(style: MessagingStyle, change: NotificationCompat.Builder.() -> Unit = {}): StatusBarNotification =
        Phone.sbn(Phone.notification(style) { addAction(Phone.replyAction()); change() }).also { arrive(it) }

    private val Notification.style get() = MessagingStyle.extractMessagingStyleFromNotification(this)!!
    private val Notification.texts get() = style.messages.map { it.text.toString() }

    /** Does what Android Auto does with a dictated reply. */
    private fun dictate(copy: Notification, text: String) {
        val action = NotificationCompat.getAction(copy, 0)!!
        val filled = Intent()
        RemoteInput.addResultsToIntent(action.remoteInputs!!, filled, Bundle().apply { putCharSequence(action.remoteInputs!!.single().resultKey, text) })
        action.actionIntent!!.send(Phone.context, 0, filled)
        Phone.idle()
    }

    @Test fun aMessageGetsToTheCarTheWayAndroidAutoWantsIt() {
        arrive(Phone.style(Triple("Anna", "Jedziesz?", now)))
        val copy = Phone.copies.single()
        assertEquals(listOf("Jedziesz?"), copy.texts)
        assertEquals("Anna · Discord", copy.style.messages.single().person!!.name)
        assertFalse(copy.style.isGroupConversation)
        val reply = NotificationCompat.getAction(copy, 0)!!
        assertEquals(NotificationCompat.Action.SEMANTIC_ACTION_REPLY, reply.semanticAction)
        assertFalse(reply.showsUserInterface)
        assertEquals(1, reply.remoteInputs!!.size)
        assertFalse(reply.actionIntent!!.isImmutable)
        val read = NotificationCompat.getInvisibleActions(copy).single()
        assertEquals(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ, read.semanticAction)
        assertFalse(read.showsUserInterface)
        assertNotNull(copy.getLargeIcon())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, Phone.notifications.getNotificationChannel(copy.channelId).importance)
    }

    @Test fun aGroupNamesTheGroupAndTheSender() {
        arrive(Phone.style(Triple("Anna", "Hej", now)).setGroupConversation(true).setConversationTitle("Rodzina"))
        val style = Phone.copies.single().style
        assertEquals("Rodzina · Discord", style.conversationTitle)
        assertTrue(style.isGroupConversation)
        assertEquals("Anna", style.messages.single().person!!.name)
    }

    @Test fun aDictatedReplyGoesOutThroughTheMessenger() {
        val sent = Phone.listen("discord.reply")
        arrive(Phone.style(Triple("Anna", "Jedziesz?", now)))
        dictate(Phone.copies.single(), "Będę za 10 minut")
        assertEquals("Będę za 10 minut", RemoteInput.getResultsFromIntent(sent.single())!!.getCharSequence("discord_text"))
        assertTrue(Phone.copies.isEmpty())
    }

    @Test fun aReplyStillGoesOutAfterTheMessengerRemovedItsNotification() {
        val sent = Phone.listen("discord.reply")
        val original = arrive(Phone.style(Triple("Anna", "Jedziesz?", now)))
        val copy = Phone.copies.single()
        remove(original)
        assertTrue(Phone.copies.isEmpty())
        dictate(copy, "Tak")
        assertEquals(1, sent.size)
    }

    @Test fun theDriverHearsThatAReplyDidNotGoOut() {
        arrive(Phone.sbn(Phone.notification(Phone.style(Triple("Anna", "Jedziesz?", now)))))
        dictate(Phone.copies.single(), "Tak")
        assertEquals(listOf("Odpowiedź nie została wysłana. Discord nie przyjmuje odpowiedzi z powiadomień."), Phone.copies.single().texts)
    }

    @Test fun aCanceledReplyIsReported() {
        val intent = Phone.broadcast("discord.reply")
        arrive(Phone.sbn(Phone.notification(Phone.style(Triple("Anna", "Jedziesz?", now))) { addAction(Phone.replyAction(intent)) }))
        intent.cancel()
        dictate(Phone.copies.single(), "Tak")
        assertEquals(listOf("Odpowiedź nie została wysłana. Discord jej nie przyjmuje."), Phone.copies.single().texts)
    }

    @Test fun aReplyThatWouldGetLostOrOpenAScreenIsNotTried() {
        val screen = PendingIntent.getActivity(Phone.context, 0, Intent("discord.open"), PendingIntent.FLAG_MUTABLE)
        for (intent in listOf(screen, Phone.broadcast("discord.fixed", PendingIntent.FLAG_IMMUTABLE))) {
            arrive(Phone.sbn(Phone.notification(Phone.style(Triple("Anna", "Hej", now))) { addAction(Phone.replyAction(intent)) }, id = intent.hashCode()))
            dictate(Phone.copies.last(), "Tak")
            assertTrue(Phone.copies.last().texts.single().startsWith("Odpowiedź nie została wysłana"))
        }
    }

    @Test fun readingInTheCarMarksTheMessageAsReadInTheMessenger() {
        val read = Phone.listen("discord.read")
        arrive(Phone.style(Triple("Anna", "Hej", now))) {
            addInvisibleAction(
                NotificationCompat.Action.Builder(0, "Przeczytane", Phone.broadcast("discord.read"))
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).build(),
            )
        }
        NotificationCompat.getInvisibleActions(Phone.copies.single()).single().actionIntent!!.send()
        Phone.idle()
        assertEquals(1, read.size)
        assertTrue(Phone.copies.isEmpty())
    }

    @Test fun onlyNewMessagesAreAnnounced() {
        val t = now
        val first = Triple("Anna", "Hej", t)
        val second = Triple("Anna", "Jesteś?", t + 1000)
        arrive(Phone.style(first))
        arrive(Phone.style(first, second))
        assertEquals(listOf("Hej", "Jesteś?"), Phone.copies.single().texts)
        // Heard; then the messenger refreshes its notification and later adds one more message.
        forwarder.read(Phone.sbn(Notification()).key)
        arrive(Phone.style(first, second))
        assertTrue(Phone.copies.isEmpty())
        arrive(Phone.style(first, second, Triple("Anna", "Halo", t + 2000)))
        assertEquals(listOf("Halo"), Phone.copies.single().texts)
    }

    @Test fun aDismissedMessageIsNotRepeatedWithTheNextOne() {
        val first = Triple("Anna", "Hej", now)
        arrive(Phone.style(first))
        val copy = Phone.notifications.activeNotifications.single { it.id == CarNotifier.ID }
        remove(Phone.sbn(copy.notification, Phone.context.packageName, copy.id, copy.tag), NotificationListenerService.REASON_CANCEL)
        arrive(Phone.style(first, Triple("Anna", "Halo", now + 1000)))
        assertEquals(listOf("Halo"), Phone.copies.single().texts)
    }

    @Test fun answeringOnThePhoneTakesTheMessageOffTheCar() {
        val question = Triple("Anna", "Hej", now)
        arrive(Phone.style(question))
        arrive(Phone.style(question, Triple(null, "Cześć", now + 1000)))
        assertTrue(Phone.copies.isEmpty())
    }

    @Test fun historyIsNotReadOut() {
        arrive(Phone.style(Triple("Anna", "Wczoraj", now - 86_400_000), Triple(null, "Ok", now - 80_000_000), Triple("Anna", "Rano", now - 9_000_000), Triple("Anna", "Teraz", now + 1000)))
        assertEquals(listOf("Teraz"), Phone.copies.single().texts)
    }

    @Test fun aPlainNotificationIsAnnouncedOnceUntilItIsGone() {
        fun plain(text: String) = Phone.sbn(Phone.notification { setContentTitle("Anna"); setContentText(text); setWhen(now) })
        arrive(plain("Hej"))
        assertEquals(listOf("Hej"), Phone.copies.single().texts)
        forwarder.read(plain("").key)
        arrive(plain("Hej"))
        assertTrue(Phone.copies.isEmpty())
        remove(plain("Hej"))
        arrive(plain("Hej"))
        assertEquals(1, Phone.copies.size)
    }

    @Test fun whatIsNotAMessageForTheDriverStaysOnThePhone() {
        val style = Phone.style(Triple("Anna", "Hej", now))
        arrive(Phone.sbn(Phone.notification(style), pkg = "com.other"))
        arrive(Phone.sbn(Phone.notification(style) { setGroup("g"); setGroupSummary(true) }))
        arrive(Phone.sbn(Phone.notification(style) { setOngoing(true) }))
        arrive(Phone.sbn(Phone.notification(style) { setCategory(NotificationCompat.CATEGORY_CALL) }))
        arrive(Phone.sbn(Phone.notification(style)), NotificationManager.IMPORTANCE_LOW) // a muted conversation
        assertTrue(Phone.copies.isEmpty())
    }

    @Test fun nothingIsPassedOnWithoutACar() {
        arrive(Phone.style(Triple("Anna", "Hej", now)))
        connect(false)
        assertTrue(Phone.copies.isEmpty())
        arrive(Phone.style(Triple("Anna", "Hej", now), Triple("Anna", "Halo", now + 1)))
        assertTrue(Phone.copies.isEmpty())
        Settings.withoutCar(true)
        Phone.idle()
        arrive(Phone.style(Triple("Anna", "Znowu", now + 2)))
        assertEquals(1, Phone.copies.size)
    }

    private val minute = 60_000L

    /** Puts a notification on the phone where the service finds it. */
    private fun lie(style: MessagingStyle) = shadowOf(forwarder).addActiveNotification(Phone.sbn(Phone.notification(style) { addAction(Phone.replyAction()) }))

    /** A new drive, long after the last one. */
    private fun driveAgain() {
        connect(false)
        Forwarder.clock = { System.currentTimeMillis() + 60 * minute }
        connect(true)
    }

    private val outcomes get() = Journal.entries.value.map { it.outcome }

    @Test fun messagesFromJustBeforeTheDriveShowUp() {
        lie(Phone.style(Triple("Anna", "Dawno", now + 40 * minute), Triple("Anna", "Przed chwilą", now + 50 * minute)))
        driveAgain()
        assertEquals(listOf("Przed chwilą"), Phone.copies.single().texts)
    }

    @Test fun olderMessagesDoNotShowUpWhenTheDriveBegins() {
        lie(Phone.style(Triple("Anna", "Dawno", now + 40 * minute)))
        driveAgain()
        assertTrue(Phone.copies.isEmpty())
        assertEquals(Outcome.BEFORE_DRIVE, outcomes.first())
    }

    @Test fun aBreakInTheConnectionLosesNothing() {
        val heard = Triple("Anna", "Usłyszane", now)
        val unheard = Triple("Anna", "Nieusłyszane", now + 1000)
        arrive(Phone.style(heard))
        forwarder.read(Phone.sbn(Notification()).key)
        arrive(Phone.style(heard, unheard))
        connect(false)
        assertTrue(Phone.copies.isEmpty())
        // One more comes in the meantime.
        val all = Phone.style(heard, unheard, Triple("Anna", "W przerwie", now + 2000))
        arrive(all)
        lie(all)
        Forwarder.clock = { System.currentTimeMillis() + 5 * minute }
        connect(true)
        assertEquals(listOf("Nieusłyszane", "W przerwie"), Phone.copies.single().texts)
    }

    @Test fun aMessageStillWaitingInTheCarIsShownAgainAfterABreak() {
        val style = Phone.style(Triple("Anna", "Hej", now))
        arrive(style)
        lie(style)
        connect(false)
        connect(true)
        assertEquals(listOf("Hej"), Phone.copies.single().texts)
    }

    @Test fun whatWasReadOnThePhoneDuringABreakDoesNotComeBack() {
        val original = arrive(Phone.style(Triple("Anna", "Hej", now)))
        connect(false)
        remove(original, NotificationListenerService.REASON_CLICK)
        connect(true)
        assertTrue(Phone.copies.isEmpty())
    }

    @Test fun groupsCanBeLeftOut() {
        Settings.rules(DISCORD) { it.copy(noGroups = true) }
        arrive(groupStyle(withFaces = false))
        assertTrue(Phone.copies.isEmpty())
        assertEquals(listOf(Outcome.GROUP), outcomes)
        arrive(Phone.sbn(Phone.notification(Phone.style(Triple("Anna", "Hej", now))), id = 8))
        assertEquals(1, Phone.copies.size)
    }

    @Test fun mutedConversationsCanBeLetThrough() {
        val muted = Phone.sbn(Phone.notification(Phone.style(Triple("Anna", "Hej", now))))
        arrive(muted, NotificationManager.IMPORTANCE_LOW)
        assertEquals(listOf(Outcome.MUTED), outcomes)
        Settings.rules(DISCORD) { it.copy(muted = true) }
        arrive(muted, NotificationManager.IMPORTANCE_MIN)
        assertTrue(Phone.copies.isEmpty())
        arrive(muted, NotificationManager.IMPORTANCE_LOW)
        assertEquals(1, Phone.copies.size)
    }

    @Test fun theTextCanBeHidden() {
        val sent = Phone.listen("discord.reply")
        Settings.rules(DISCORD) { it.copy(hideText = true) }
        val secret = Triple("Anna", "Sekret", now)
        arrive(Phone.style(secret))
        assertEquals(listOf("Nowa wiadomość"), Phone.copies.single().texts)
        arrive(Phone.style(secret, Triple("Anna", "Drugi sekret", now + 1000)))
        val copy = Phone.copies.single()
        assertEquals(listOf("Nowe wiadomości: 2"), copy.texts)
        assertEquals("Anna · Discord", copy.style.messages.single().person!!.name)
        assertFalse(copy.extras.toString().contains("ekret"))
        dictate(copy, "Ok")
        assertEquals(1, sent.size)
    }

    @Test fun messagesWithTheWordsAreLeftOut() {
        Settings.rules(DISCORD) { it.copy(words = listOf("promocja", "Bot")) }
        val t = now
        arrive(Phone.style(Triple("Anna", "Wielka PROMOCJA!", t)))
        arrive(Phone.sbn(Phone.notification(Phone.style(Triple("Super Bot", "Hej", t))), id = 8))
        assertTrue(Phone.copies.isEmpty())
        assertEquals(listOf(Outcome.WORDS, Outcome.WORDS), outcomes)
        arrive(Phone.style(Triple("Anna", "Wielka PROMOCJA!", t), Triple("Anna", "Jedziesz?", t + 1000)))
        assertEquals(listOf("Jedziesz?"), Phone.copies.single().texts)
    }

    @Test fun rulesAndTheJournalOutliveTheApp() {
        val rules = Rules(noGroups = true, hideText = true, words = listOf("a|b", "\"c\""))
        Settings.rules(DISCORD) { rules }
        Journal.add(DISCORD, Outcome.SHOWN, 5)
        val entries = Journal.entries.value
        Settings.init(Phone.context)
        Journal.init(Phone.context)
        assertEquals(rules, Settings.state.value.rules(DISCORD))
        assertEquals(Rules(), Settings.state.value.rules("com.other"))
        assertEquals(entries, Journal.entries.value)
    }

    @Test fun theJournalSaysWhatHappenedAndNotWhatWasWritten() {
        arrive(Phone.style(Triple("Anna", "Sekret", now)))
        dictate(Phone.copies.single(), "Odpowiedź")
        arrive(Phone.sbn(Phone.notification(Phone.style(Triple("Anna", "Hej", now))) { addAction(Phone.replyAction()) }, pkg = "com.new.chat"))
        connect(false)
        repeat(3) { arrive(Phone.style(Triple("Anna", "Hej $it", now + it))) }
        assertEquals(listOf(Outcome.NO_CAR, Outcome.NOT_CHOSEN, Outcome.REPLY_SENT, Outcome.SHOWN), outcomes)
        val saved = Phone.context.getSharedPreferences("journal", Context.MODE_PRIVATE).all.toString()
        assertFalse(listOf("Anna", "Sekret", "Odpowiedź", "Hej").any { it in saved })
    }

    @Test fun aSummaryIsNotedOnlyWhenItComesAlone() {
        Journal.add(DISCORD, Outcome.SUMMARY, 1_000)
        Journal.add(DISCORD, Outcome.SHOWN, 1_100)
        Journal.add(DISCORD, Outcome.SUMMARY, 1_200)
        assertEquals(listOf(Outcome.SHOWN), outcomes)
        Journal.add(DISCORD, Outcome.SUMMARY, 60_000)
        assertEquals(listOf(Outcome.SUMMARY, Outcome.SHOWN), outcomes)
    }

    @Test fun messagesFromBeforeTheDriveAreNotNewsWhenTheUserDoesNotWantThem() {
        Settings.beforeDrive(false)
        val old = Triple("Anna", "Stare", now)
        lie(Phone.style(old))
        driveAgain()
        arrive(Phone.style(old))
        assertTrue(Phone.copies.isEmpty())
        arrive(Phone.style(old, Triple("Anna", "Nowe", now + 1000)))
        assertEquals(listOf("Nowe"), Phone.copies.single().texts)
    }

    @Test fun aMessengerIsRecognizedByItsNotification() {
        arrive(Phone.sbn(Phone.notification(Phone.style(Triple("Anna", "Hej", now))) { addAction(Phone.replyAction()) }, pkg = "com.new.chat"))
        assertTrue("com.new.chat" in Settings.state.value.messengers)
        assertTrue(Phone.copies.isEmpty())
    }

    @Test fun theTestMessageGoesThereAndBackWithoutACar() {
        connect(false)
        fun original() = Phone.notifications.activeNotifications.single { it.tag == Tester.TAG }
            .let { Phone.sbn(it.notification, Phone.context.packageName, it.id, it.tag) }
        Tester.send(Phone.context)
        arrive(original(), NotificationManager.IMPORTANCE_LOW)
        dictate(Phone.copies.single(), "Raz dwa")
        arrive(original(), NotificationManager.IMPORTANCE_LOW)
        assertEquals("Twoja odpowiedź dotarła: Raz dwa", Phone.copies.single().texts.last())
    }

    @Test fun thePictureCarriesTheOriginalIconOfTheApp() {
        arrive(Phone.style(Triple("Anna", "Hej", now)))
        shot("picture-app", Phone.copies.single())
        arrive(Phone.style(Triple("Anna", "Hej", now), Triple("Anna", "Hej!", now + 1))) { setLargeIcon(Phone.picture(Color.rgb(200, 80, 120), "A")) }
        shot("picture-sender", Phone.copies.single())
    }

    private val anna = Color.rgb(200, 80, 120)
    private val piotr = Color.rgb(60, 140, 90)
    private val family = Color.rgb(120, 120, 40)

    /** Anna writes, then Piotr. */
    private fun groupStyle(withFaces: Boolean) = Phone.style().setGroupConversation(true).setConversationTitle("Rodzina").also { style ->
        listOf("Anna" to anna, "Piotr" to piotr).forEachIndexed { i, (name, color) ->
            val icon = if (withFaces) IconCompat.createWithBitmap(Phone.picture(color, name.take(1))) else null
            style.addMessage("Hej", now + i, Phone.person(name).toBuilder().setIcon(icon).build())
        }
    }

    @Test fun aGroupShowsWhoWroteLast() {
        arrive(groupStyle(withFaces = true)) { setLargeIcon(Phone.picture(family, "R")) }
        val copy = Phone.copies.single()
        assertEquals(piotr, top(copy.getLargeIcon()))
        assertEquals(listOf(anna, piotr), copy.style.messages.map { top(it.person!!.icon!!.toIcon(Phone.context)) })
        shot("picture-group", copy)
    }

    @Test fun aGroupWithoutFacesKeepsItsOwnPicture() {
        arrive(groupStyle(withFaces = false)) { setLargeIcon(Phone.picture(family, "R")) }
        val copy = Phone.copies.single()
        assertEquals(family, top(copy.getLargeIcon()))
        assertTrue(copy.style.messages.all { it.person!!.icon == null })
    }

    @Test fun theIconOfTheAppLeavesTheRightCornerToAndroidAuto() {
        arrive(Phone.style(Triple("Anna", "Hej", now))) { setLargeIcon(Phone.picture(anna, "A")) }
        val picture = bitmap(Phone.copies.single().getLargeIcon())
        fun at(x: Float, y: Float) = picture.getPixel((picture.width * x).toInt(), (picture.height * y).toInt())
        assertEquals(Color.rgb(88, 101, 242), at(0.16f, 0.71f)) // beside the letter in the icon of Discord
        assertEquals(anna, at(0.78f, 0.78f))
    }

    private fun bitmap(icon: Icon) = (icon.loadDrawable(Phone.context) as BitmapDrawable).bitmap

    /** Colour of a picture above the letter and away from the badge. */
    private fun top(icon: Icon) = bitmap(icon).let { it.getPixel(it.width / 2, it.height / 10) }

    private fun shot(name: String, copy: Notification) = bitmap(copy.getLargeIcon()).captureRoboImage("build/outputs/roborazzi/$name.png")
}
