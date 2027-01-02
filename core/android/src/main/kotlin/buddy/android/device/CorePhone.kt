package buddy.android.device

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.util.Log
import buddy.android.BuddyApp
import buddy.android.surface.call.CallStore

/** A call that happened. [missed] is an incoming one nobody answered. */
data class PastCall(val id: Long, val who: String, val number: String, val at: Long, val missed: Boolean, val outgoing: Boolean)

/** A conversation, by its newest text. */
data class TextThread(val id: Long, val who: String, val number: String, val last: String, val at: Long)

data class TextLine(val id: Long, val text: String, val mine: Boolean, val at: Long)

/**
 * Calls and texts done by hand. buddy holds both roles and there is no phone or messages app in
 * the build, so without these the only way to ring a number or read a thread is to ask. Asking
 * is the better way; this is for when you would rather not.
 *
 * Reads are blocking; call them off the main thread.
 */
object CorePhone {
    fun call(context: Context, number: String): Boolean = attempt("place the call") {
        context.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", number, null), Bundle())
    }

    fun recentCalls(context: Context, limit: Int = 30): List<PastCall> = rows(
        context, CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE),
        null, null, "${CallLog.Calls.DATE} DESC", limit,
    ) { c ->
        val number = c.getString(1).orEmpty()
        val type = c.getInt(3)
        PastCall(
            c.getLong(0), CallStore.nameFor(number), number, c.getLong(2),
            missed = type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE,
            outgoing = type == CallLog.Calls.OUTGOING_TYPE,
        )
    }

    fun threads(context: Context, limit: Int = 40): List<TextThread> = rows(
        context, Telephony.Sms.CONTENT_URI,
        arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
        null, null, "${Telephony.Sms.DATE} DESC", 600,
    ) { c ->
        val number = c.getString(1).orEmpty()
        TextThread(c.getLong(0), CallStore.nameFor(number), number, c.getString(2).orEmpty(), c.getLong(3))
    }.distinctBy { it.id }.take(limit)

    /** One conversation, oldest first. */
    fun texts(context: Context, thread: Long, limit: Int = 80): List<TextLine> = rows(
        context, Telephony.Sms.CONTENT_URI,
        arrayOf(Telephony.Sms._ID, Telephony.Sms.BODY, Telephony.Sms.TYPE, Telephony.Sms.DATE),
        "${Telephony.Sms.THREAD_ID} = ?", arrayOf(thread.toString()), "${Telephony.Sms.DATE} DESC", limit,
    ) { c -> TextLine(c.getLong(0), c.getString(1).orEmpty(), c.getInt(2) != Telephony.Sms.MESSAGE_TYPE_INBOX, c.getLong(3)) }.reversed()

    /** Sends, and files the copy: the framework leaves that to the app holding the SMS role. */
    fun text(context: Context, number: String, body: String): Boolean = attempt("send the text") {
        val sms = context.getSystemService(SmsManager::class.java)
        sms.sendMultipartTextMessage(number, null, sms.divideMessage(body), null, null)
        context.contentResolver.insert(
            Telephony.Sms.Sent.CONTENT_URI,
            ContentValues().apply {
                put(Telephony.Sms.ADDRESS, number)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.READ, 1)
            },
        )
    }

    fun camera(context: Context): Boolean = go(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    fun settings(context: Context): Boolean = go(context, Intent(Settings.ACTION_SETTINGS))

    private fun go(context: Context, intent: Intent) = attempt("open $intent") {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun attempt(what: String, block: () -> Unit): Boolean = runCatching(block)
        .onFailure { Log.w(BuddyApp.TAG, "could not $what", it) }.isSuccess

    private fun <T> rows(
        context: Context, uri: Uri, columns: Array<String>, where: String?, args: Array<String>?, order: String, limit: Int,
        read: (android.database.Cursor) -> T,
    ): List<T> = runCatching {
        context.contentResolver.query(uri, columns, where, args, order)?.use { c ->
            buildList { while (size < limit && c.moveToNext()) add(read(c)) }
        } ?: emptyList()
    }.getOrElse {
        Log.w(BuddyApp.TAG, "could not read $uri", it)
        emptyList()
    }
}
