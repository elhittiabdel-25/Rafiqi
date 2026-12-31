package com.ael.rafiqi

import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale

/** What the app can speak. It is Arabic until the user chooses another one, whatever the phone's language is. */
enum class Language(val code: String, val label: String) { Arabic("ar", "العربية"), English("en", "English"), French("fr", "Français") }

private fun Context.settings() = getSharedPreferences("settings", Context.MODE_PRIVATE)

fun Context.language() = settings().getString("language", null).let { code -> Language.entries.find { it.code == code } } ?: Language.Arabic

/** The same context with its texts in the user's language. */
fun Context.inLanguage(): Context = createConfigurationContext(
    Configuration().apply {
        fontScale = 0f // not set: the phone's own stays
        setLocale(Locale.forLanguageTag(language().code))
    },
)

/** Each language under its own name. A tap changes the app at once. */
@Composable
internal fun Languages() {
    val context = LocalContext.current
    val activity = LocalActivity.current // a dialog has a context of its own
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (language in Language.entries) FilterChip(
            language == context.language(),
            {
                context.settings().edit().putString("language", language.code).apply()
                activity?.recreate()
            },
            { Text(language.label) },
        )
    }
}
