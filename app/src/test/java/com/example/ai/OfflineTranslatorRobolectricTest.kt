package com.example.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineTranslatorRobolectricTest {

    @Test
    fun `loadDictionary reads english_indonesian json and translates text`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dictionary = OfflineTranslatorHelper.loadDictionary(context)
        assertTrue("Dictionary should contain more than 100 entries", dictionary.size > 100)

        val translated = OfflineTranslatorHelper.translate(
            "Hello world!\nHow are you? Thank you.",
            dictionary
        )
        assertEquals("Halo dunia!\nApa kabar? Terima kasih.", translated)
    }

    @Test
    fun `translator prefs and language switcher prefs do not overwrite each other`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        OfflineTranslatorHelper.setEnabled(context, false)
        assertFalse(OfflineTranslatorHelper.isEnabled(context))

        OfflineTranslatorHelper.setEnabled(context, true)
        LanguageManager.setLanguage(context, LanguageManager.LANG_EN)

        assertTrue(OfflineTranslatorHelper.isEnabled(context))
        assertEquals(LanguageManager.LANG_EN, LanguageManager.getCurrentLanguage(context))

        LanguageManager.setLanguage(context, LanguageManager.LANG_ID)
        assertTrue(OfflineTranslatorHelper.isEnabled(context))
        assertEquals(LanguageManager.LANG_ID, LanguageManager.getCurrentLanguage(context))
    }
}
