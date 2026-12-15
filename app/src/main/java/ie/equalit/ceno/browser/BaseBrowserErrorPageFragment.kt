package ie.equalit.ceno.browser

import android.R.attr.visibility
import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.transition.Visibility
import ie.equalit.ceno.R
import ie.equalit.ceno.databinding.FragmentBrowserBinding
import ie.equalit.ceno.ui.browser.ErrorPageScreen
import ie.equalit.ceno.ui.theme.ThemeUtils.isNightMode
import ie.equalit.ceno.ui.viewModels.OuinetViewModel
import ie.equalit.ceno.ui.viewModels.SettingsViewModel
import mozilla.components.support.base.feature.UserInteractionHandler
import mozilla.components.ui.widgets.VerticalSwipeRefreshLayout

class BaseBrowserErrorPageFragment : BaseBrowserFragment(), UserInteractionHandler {

    private val ouinetViewModel: OuinetViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val siteName = arguments?.getString("site") ?: return

        view.findViewById<VerticalSwipeRefreshLayout>(R.id.swipeRefresh).apply {
           visibility = View.GONE
        }

        val composeView = view.findViewById<ComposeView>(R.id.compose_view).apply {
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