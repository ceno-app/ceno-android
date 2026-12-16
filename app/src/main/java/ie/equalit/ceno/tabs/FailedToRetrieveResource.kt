/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 *  License, v. 2.0. If a copy of the MPL was not distributed with this
 *  file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

package ie.equalit.ceno.tabs

import android.content.Context
import android.view.View
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.text.layoutDirection
import ie.equalit.ceno.R
import ie.equalit.ceno.ui.viewModels.SettingsViewModel
import io.sentry.vendor.Base64
import java.security.SecureRandom
import java.util.Locale

object FailedToRetrieveResource {
    /**
     * Load and generate a localized error page
     */
    fun createErrorPage(
        context: Context
    ): String {
        val svm = SettingsViewModel()

        val injectedInput = ByteArray(32)
        SecureRandom().nextBytes(injectedInput)

        val b64InjectedInput = Base64.encodeToString(injectedInput, Base64.NO_WRAP)
        val signature = svm.signWithAndroidKeystore(injectedInput)

        return context.resources.openRawResource(R.raw.server500)
            .bufferedReader()
            .use { it.readText() }
            .replace(
                "%body_theme%",
                getHexColor(ContextCompat.getColor(context, R.color.fx_mobile_layer_color_2))
            )
            .replace("%page_title%", context.getString(R.string.error_page_title))
            .plus("\n$b64InjectedInput\n$signature\n")
    }

    private fun getHexColor(color: Int): String {
        return String.format("#%06x", color and 0xffffff)
    }

    private fun getCurrentLocale() = (
            AppCompatDelegate.getApplicationLocales()
                .get(0) ?: Locale.getDefault()
            )

    private fun isRTL(locale: Locale): Boolean {
        return locale.layoutDirection == View.LAYOUT_DIRECTION_RTL
    }

}
