package com.clefplay.core

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Signs a TV or watch in with a QR code, so nobody types an email or password on the TV.
 *  1. The TV asks the database for a pairing code and shows it as a QR code.
 *  2. The phone scans the QR code and calls the approve-pairing function, which makes a one-time sign-in token.
 *  3. The TV picks up that token and exchanges it for its own session.
 */
object Pairing {
    private const val PREFIX = "clefplay://pair/"
    private val ID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    /** The server keeps a code for 5 minutes. The TV shows a new one a little before that. */
    private const val CODE_LIFE_MS = 4 * 60_000L

    /** The text that goes into the QR code. */
    fun link(id: String) = PREFIX + id

    /** Reads a scanned QR code. Returns the pairing id, or null if it is not a Clefplay code. */
    fun idFromScan(text: String): String? {
        val t = text.trim()
        if (!t.startsWith(PREFIX)) return null
        return t.removePrefix(PREFIX).takeIf { ID.matches(it) }
    }

    /** Draws a QR code as a square black-and-white bitmap. */
    fun qrBitmap(text: String, size: Int): Bitmap {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val pixels = IntArray(size * size) { i -> if (matrix.get(i % size, i / size)) Color.BLACK else Color.WHITE }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /**
     * TV or watch: shows a code and waits until the phone approves it, then signs in.
     * [onCode] receives each new pairing id so the screen can draw its QR code.
     */
    suspend fun signIn(onCode: (String) -> Unit): AuthResult {
        while (true) {
            val id = try { withContext(Dispatchers.IO) { create() } } catch (e: Exception) { delay(4_000); continue }
            onCode(id)
            val until = System.currentTimeMillis() + CODE_LIFE_MS
            while (System.currentTimeMillis() < until) {
                delay(2_000)
                val token = try { withContext(Dispatchers.IO) { claim(id) } } catch (e: Exception) { null }
                if (token != null) return Repo.signInWithCode(token)
            }
        }
    }

    private fun create(): String = Api.rpc("create_pairing", "{}").trim().removeSurrounding("\"")

    /** Returns the one-time token once the phone has approved the code, otherwise null. */
    private fun claim(id: String): String? {
        val text = Api.rpc("claim_pairing", JSONObject().put("p_id", id).toString()).trim()
        return if (text.isEmpty() || text == "null") null else text.removeSurrounding("\"")
    }

    /** Phone: approves the code shown on a TV or watch. */
    suspend fun approve(id: String) {
        withContext(Dispatchers.IO) { Api.function("approve-pairing", JSONObject().put("pairing_id", id).toString()) }
    }
}
