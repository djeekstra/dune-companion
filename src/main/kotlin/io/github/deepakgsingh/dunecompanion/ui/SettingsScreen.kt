package io.github.deepakgsingh.dunecompanion.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.deepakgsingh.dunecompanion.Steward
import io.github.deepakgsingh.dunecompanion.service.testSpeaker

/** The voice, and the two things that use a network. Neither of those is needed to play. */
@Composable
fun SettingsScreen(panelOn: Boolean, panelUrls: List<String>?, sharingAs: String?, onSharing: () -> Unit, onDone: () -> Unit) {
    Page(onDone) {
        PageTitle("SETTINGS", "ALL OPTIONAL")

        Heading("VOICE")
        TapButton("TEST SPEAKER") { testSpeaker() }
        TapButton("STOP TALKING") { Steward.requestAudioReset() }

        Heading("SECOND PHONE")
        Note("RUN THE GAME FROM ANOTHER DEVICE’S BROWSER,\nWITHOUT PICKING THIS PHONE UP")
        TapButton(if (panelOn) "REMOTE IS ON" else "REMOTE IS OFF", selected = panelOn) { Steward.setPanelOn(!panelOn) }
        if (panelOn) {
            val url = panelUrls?.firstOrNull()
            when {
                panelUrls == null -> Note("THE REMOTE COULD NOT START. TURN IT OFF AND ON AGAIN", color = Palette.Fire)
                url == null -> Note("NOT ON A NETWORK\nJOIN WI-FI OR START A HOTSPOT", color = Palette.Fire)
                else -> {
                    val qr = remember(url) { qrBitmap(url, 600) }
                    Image(qr.asImageBitmap(), contentDescription = "Remote’s address", modifier = Modifier.size(240.dp))
                    Note("JOIN THE SAME WI-FI, THEN SCAN")
                    panelUrls.forEach { Label(it) }
                }
            }
            Note("ANYONE ON THE SAME NETWORK WITH THIS ADDRESS CAN CONTROL THE GAME")
        }

        Heading("SHARE STATS ONLINE")
        Note(if (sharingAs == null) "NEEDS A CODE FROM THE DUBBLEG ADMIN" else "CONNECTED AS ${sharingAs.uppercase()}")
        TapButton(if (sharingAs == null) "CONNECT TO DUBBLEG" else "CHANGE OR DISCONNECT", onClick = onSharing)

        TapButton("BACK", onClick = onDone)
    }
}

private fun qrBitmap(text: String, size: Int): Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    // Plain black on white: phone camera apps are far less reliable reading an inverted or
    // low-contrast code, and this is scanned once per game night, not looked at.
    val pixels = IntArray(size * size) { i ->
        if (matrix.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}
