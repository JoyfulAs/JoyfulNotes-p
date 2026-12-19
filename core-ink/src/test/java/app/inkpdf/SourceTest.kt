package app.inkpdf

import app.inkpdf.model.isOnPhone
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceTest {
    @Test fun filesOnThePhoneAreOnThePhone() {
        assertTrue(isOnPhone("file:///storage/emulated/0/Download/a.pdf"))
        assertTrue(isOnPhone("content://com.android.providers.downloads.documents/document/12"))
        assertTrue(isOnPhone("content://com.android.externalstorage.documents/document/primary%3AA.pdf"))
        assertTrue(isOnPhone("content://media/external/file/33"))
        assertTrue(isOnPhone("created:abc"))
        assertTrue(isOnPhone(""))
    }

    @Test fun cloudMailAndChatAreNot() {
        assertFalse(isOnPhone("content://com.google.android.apps.docs.storage/document/acc%3D1"))
        assertFalse(isOnPhone("content://com.google.android.gm.sapi/attachment/1"))
        assertFalse(isOnPhone("content://com.whatsapp.provider.media/item/9"))
    }
}
