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
import androidx.core.view.isGone
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import ie.equalit.ceno.R
import ie.equalit.ceno.components.ceno.appstate.AppAction
import ie.equalit.ceno.ext.components
import ie.equalit.ceno.ext.createSegment
import ie.equalit.ceno.ext.requireComponents
import ie.equalit.ceno.ext.withoutScheme
import ie.equalit.ceno.ui.browser.ErrorPageScreen
import ie.equalit.ceno.ui.theme.ThemeUtils.isNightMode
import ie.equalit.ceno.ui.viewModels.OuinetViewModel
import ie.equalit.ceno.ui.viewModels.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.support.base.feature.UserInteractionHandler
import mozilla.components.ui.widgets.VerticalSwipeRefreshLayout
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

class BaseBrowserErrorPageFragment : BaseBrowserFragment(), UserInteractionHandler {

    val ouinetViewModel: OuinetViewModel by viewModels()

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

        runnable = Runnable {
            lifecycleScope.launch {
                withContext(IO) {
                    updateStats()
                    handler.postDelayed(runnable, SOURCES_COUNT_FETCH_DELAY)
                }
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
                            ouinetViewModel.restartOuinet(requireContext()) {
                                CoroutineScope(Dispatchers.Main).launch {
                                    requireComponents.useCases.sessionUseCases.reload.invoke()
                                    binding.errorPageProgressBar.isGone = false
                                    ouinetViewModel.setRestartStateLoading(false)
                                }
                            }
                        }
                    }
                }
            }
        }

    }
}