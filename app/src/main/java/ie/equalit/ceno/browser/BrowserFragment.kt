/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package ie.equalit.ceno.browser

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.addCallback
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import ie.equalit.ceno.R
import ie.equalit.ceno.ext.components
import ie.equalit.ceno.ext.requireComponents
import ie.equalit.ceno.settings.Settings
import ie.equalit.ceno.tooltip.CenoTooltip
import ie.equalit.ceno.tooltip.CenoTourStartOverlay
import ie.equalit.ceno.ui.viewModels.SettingsViewModel
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.toolbar.BrowserToolbar
import mozilla.components.support.base.feature.UserInteractionHandler
import uk.co.samuelwall.materialtaptargetprompt.MaterialTapTargetPrompt
import uk.co.samuelwall.materialtaptargetprompt.extras.focals.CirclePromptFocal

/**
 * Fragment used for browsing the web within the main app.
 */
class BrowserFragment : BaseBrowserFragment(), UserInteractionHandler {
    private var tooltip: CenoTooltip? = null
    private var startTooltip: CenoTourStartOverlay? = null

    private val toolbar: BrowserToolbar
        get() = requireView().findViewById(R.id.toolbar)

    private val settingsViewModel: SettingsViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val homeAction = BrowserToolbar.Button(
            imageDrawable = ResourcesCompat.getDrawable(
                resources,
                R.drawable.mozac_ic_home_24,
                null
            )!!,
            contentDescription = requireContext().getString(R.string.browser_toolbar_home),
            iconTintColorResource = themeManager.getIconColor(),
            listener = ::onHomeButtonClicked,
        )


        if (Settings.shouldShowHomeButton(requireContext())) {
            toolbar.addNavigationAction(homeAction)
        }

        binding.swipeRefresh.visibility = View.VISIBLE

        requireActivity().onBackPressedDispatcher.addCallback {
            val session = requireComponents.core.store.state.selectedTab
            if (session?.content?.canGoBack == true) {
                requireComponents.useCases.sessionUseCases.goBack.invoke()
            } else {
                findNavController().popBackStack()
            }
        }


        requireContext().components.core.store.state.selectedTab?.let { selectedTab ->
            if (
                selectedTab.content.title == getString(R.string.error_page_title) &&
                settingsViewModel.isTabSessionErrorPage(
                    requireContext(),
                    selectedTab.id,
                    selectedTab.content.url
                ) &&
                arguments?.getBoolean("render") == null
            ) {
                findNavController().navigate(
                    R.id.action_global_browser_error_page,
                    Bundle().apply {
                        putString("site", selectedTab.content.url)
                        putBoolean("rendered", true)
                    }
                )
            }
        }
    }

    @Suppress("LongMethod")
    private fun showSourcesTooltip() {
        when (requireComponents.cenoPreferences.nextTooltip) {
            TOOLTIP_CENO_SOURCES -> {
                tooltip = CenoTooltip(
                    this,
                    R.id.mozac_browser_toolbar_tracking_protection_indicator,
                    getString(R.string.tooltip_sources_title),
                    getString(R.string.tooltip_sources_description),
                    CirclePromptFocal(),
                    isAutoFinish = true,
                    listener = { _, state ->
                        when (state) {
                            MaterialTapTargetPrompt.STATE_FINISHED -> {
                                requireComponents.cenoPreferences.nextTooltip += 1
                                tooltip?.dismiss()
                            }

                            MaterialTapTargetPrompt.STATE_FOCAL_PRESSED -> {
                                tooltip?.dismiss()
                            }

                            MaterialTapTargetPrompt.STATE_REVEALED -> {
                                tooltip?.addButtons {
                                    exitCenoTour()
                                }
                            }
                        }
                    },
                    onNextButtonPressListener = {
                        goToNextTooltip()
                    }
                )
                tooltip?.tooltip?.show()
            }

            TOOLTIP_CLEAR_CENO -> {
                tooltip = CenoTooltip(
                    this,
                    R.id.action_image,
                    getString(R.string.onboarding_cleanup_title),
                    getString(R.string.onboarding_cleanup_text),
                    CirclePromptFocal(),
                    stopCaptureTouchOnFocal = true,
                    buttonText = if (requireComponents.permissionHandler.shouldShowPermissionsTooltip())
                        R.string.btn_next
                    else
                        R.string.onboarding_finish_button,
                    listener = { _, state ->
                        when (state) {
                            MaterialTapTargetPrompt.STATE_FINISHED -> {
                                requireComponents.cenoPreferences.nextTooltip += 1
                                tooltip?.dismiss()
                            }

                            MaterialTapTargetPrompt.STATE_REVEALED -> {
                                tooltip?.addButtons(Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                    exitCenoTour()
                                }
                            }
                        }
                    },
                    onNextButtonPressListener = {
                        if (requireComponents.permissionHandler.shouldShowPermissionsTooltip())
                            goToNextTooltip()
                        else {
                            exitCenoTour()
                        }
                    }
                )
                tooltip?.tooltip?.show()
            }

            TOOLTIP_PERMISSION -> {
                startTooltip = CenoTourStartOverlay(
                    this,
                    true,
                    startListener = {
                        requireComponents.cenoPreferences.nextTooltip = -1
                        Settings.setShowOnboarding(requireContext(), false)
                        askForPermissions()
                    },
                    skipListener = {}
                )
                startTooltip?.show()
            }
        }
    }

    private fun exitCenoTour() {
        tooltip?.dismiss()
        if (requireComponents.permissionHandler.shouldShowPermissionsTooltip()) {
            requireComponents.cenoPreferences.nextTooltip = TOOLTIP_PERMISSION
            showSourcesTooltip()
        } else {
            requireComponents.cenoPreferences.nextTooltip = -1
        }
        Settings.setShowOnboarding(requireContext(), false)
    }

    private fun goToNextTooltip() {
        requireComponents.cenoPreferences.nextTooltip += 1
        tooltip?.dismiss()
        showSourcesTooltip()
    }

    override fun onCancelSourcesPopup() {
        showSourcesTooltip()
    }

    override fun onResume() {
        super.onResume()
        showSourcesTooltip()
    }

    override fun onPause() {
        super.onPause()
        tooltip?.dismiss()
        startTooltip?.remove()
    }


    private fun onHomeButtonClicked() {
        findNavController().navigate(R.id.action_global_home)
    }

    private fun askForPermissions() {
        settingsViewModel.requestPermissions(
            requireActivity(),
            this
        )
    }

    companion object {
        private const val TAG = "BrowserFragment"
        const val TOOLTIP_CENO_SOURCES = 5
        const val TOOLTIP_CLEAR_CENO = 6
        const val TOOLTIP_PERMISSION = 7
    }
}
