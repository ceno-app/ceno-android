package ie.equalit.ceno.browser

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.core.net.toUri
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ie.equalit.ceno.R
import ie.equalit.ceno.ui.browser.ErrorPageScreen
import ie.equalit.ceno.ui.theme.ThemeUtils.isNightMode
import ie.equalit.ceno.ui.viewModels.OuinetViewModel
import mozilla.components.support.base.feature.UserInteractionHandler
import mozilla.components.ui.widgets.VerticalSwipeRefreshLayout

class BaseBrowserErrorPageFragment : BaseBrowserFragment(), UserInteractionHandler {

    private val ouinetViewModel: OuinetViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val siteName = arguments?.getString("site")
            ?.toUri()?.host ?: return

        view.findViewById<VerticalSwipeRefreshLayout>(R.id.swipeRefresh)
            .apply {
                visibility = View.GONE
            }

        val composeView = view.findViewById<ComposeView>(R.id.compose_view)
            .apply {
                visibility = View.VISIBLE
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                )
                layoutParams.apply {
                    height = ViewGroup.LayoutParams.MATCH_PARENT
                }
            }

        composeView.setContent {
            val DarkColorScheme = darkColorScheme(
                background = colorResource(R.color.ceno_home_background),
            )

            val LightColorScheme = lightColorScheme(
                background = colorResource(R.color.ceno_home_background),
            )
            val isLoading by ouinetViewModel.restartStateLoading.collectAsStateWithLifecycle()
            MaterialTheme(
                colorScheme = if (isNightMode()) DarkColorScheme else LightColorScheme,
            ) {
                Scaffold { innerPadding ->
                    Box(Modifier.padding(innerPadding)) {
                        ErrorPageScreen(
                            siteName,
                            isLoading
                        ) {
                            ouinetViewModel.restartOuinet(requireContext())
                        }
                    }
                }
            }
        }

    }
}