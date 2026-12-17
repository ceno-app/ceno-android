/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package ie.equalit.ceno.browser

import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.CallSuper
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isGone
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceManager
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import ie.equalit.ceno.BrowserActivity
import ie.equalit.ceno.R
import ie.equalit.ceno.addons.WebExtensionActionPopupPanel
import ie.equalit.ceno.bookmarks.BookmarkFragment
import ie.equalit.ceno.components.ceno.ClearButtonFeature
import ie.equalit.ceno.components.ceno.ClearToolbarAction
import ie.equalit.ceno.components.ceno.appstate.AppAction
import ie.equalit.ceno.components.toolbar.ToolbarIntegration
import ie.equalit.ceno.databinding.FragmentBrowserBinding
import ie.equalit.ceno.downloads.DownloadService
import ie.equalit.ceno.ext.components
import ie.equalit.ceno.ext.createSegment
import ie.equalit.ceno.ext.enableDynamicBehavior
import ie.equalit.ceno.ext.getPreferenceKey
import ie.equalit.ceno.ext.requireComponents
import ie.equalit.ceno.ext.showAsFixed
import ie.equalit.ceno.ext.withoutScheme
import ie.equalit.ceno.pip.PictureInPictureIntegration
import ie.equalit.ceno.search.AwesomeBarWrapper
import ie.equalit.ceno.settings.Settings
import ie.equalit.ceno.tabs.TabCounterView
import ie.equalit.ceno.ui.theme.ThemeManager
import ie.equalit.ceno.ui.viewModels.OuinetViewModel
import ie.equalit.ceno.ui.viewModels.SettingsViewModel
import ie.equalit.ouinet.Ouinet
import io.sentry.vendor.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.appservices.places.BookmarkRoot
import mozilla.appservices.places.uniffi.PlacesApiException
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.browser.thumbnails.BrowserThumbnails
import mozilla.components.browser.toolbar.BrowserToolbar
import mozilla.components.browser.toolbar.display.DisplayToolbar
import mozilla.components.concept.engine.EngineView
import mozilla.components.feature.app.links.AppLinksFeature
import mozilla.components.feature.awesomebar.AwesomeBarFeature
import mozilla.components.feature.awesomebar.provider.SearchSuggestionProvider
import mozilla.components.feature.downloads.DownloadsFeature
import mozilla.components.feature.downloads.manager.FetchDownloadManager
import mozilla.components.feature.downloads.temporary.ShareResourceFeature
import mozilla.components.feature.findinpage.view.FindInPageView
import mozilla.components.feature.prompts.PromptFeature
import mozilla.components.feature.readerview.view.ReaderViewControlsBar
import mozilla.components.feature.session.FullScreenFeature
import mozilla.components.feature.session.SessionFeature
import mozilla.components.feature.session.SwipeRefreshFeature
import mozilla.components.feature.sitepermissions.SitePermissionsFeature
import mozilla.components.feature.tabs.WindowFeature
import mozilla.components.lib.state.ext.consumeFlow
import mozilla.components.lib.state.ext.consumeFrom
import mozilla.components.support.base.feature.UserInteractionHandler
import mozilla.components.support.base.feature.ViewBoundFeatureWrapper
import mozilla.components.support.ktx.android.content.res.resolveAttribute
import mozilla.components.support.ktx.android.view.enterImmersiveMode
import mozilla.components.support.ktx.android.view.exitImmersiveMode
import mozilla.components.support.ktx.kotlinx.coroutines.flow.ifAnyChanged
import mozilla.components.support.utils.DefaultDownloadFileUtils
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension
import java.io.File
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * Base fragment extended by [BrowserFragment].
 * This class only contains shared code focused on the main browsing content.
 * UI code specific to the app or to custom tabs can be found in the subclasses.
 */
@Suppress("TooManyFunctions")
abstract class BaseBrowserFragment : Fragment(), UserInteractionHandler {
    private var ouinetStatus: Ouinet.RunningState = Ouinet.RunningState.Started
    var _binding: FragmentBrowserBinding? = null
    val binding get() = _binding!!

    private val sessionFeature = ViewBoundFeatureWrapper<SessionFeature>()
    private val toolbarIntegration = ViewBoundFeatureWrapper<ToolbarIntegration>()
    private val contextMenuIntegration = ViewBoundFeatureWrapper<ContextMenuIntegration>()
    private val downloadsFeature = ViewBoundFeatureWrapper<DownloadsFeature>()
    private val shareDownloadsFeature = ViewBoundFeatureWrapper<ShareResourceFeature>()
    private val appLinksFeature = ViewBoundFeatureWrapper<AppLinksFeature>()
    private val promptsFeature = ViewBoundFeatureWrapper<PromptFeature>()
    private val fullScreenFeature = ViewBoundFeatureWrapper<FullScreenFeature>()
    private val findInPageIntegration = ViewBoundFeatureWrapper<FindInPageIntegration>()
    private val sitePermissionFeature = ViewBoundFeatureWrapper<SitePermissionsFeature>()
    private val pictureInPictureIntegration = ViewBoundFeatureWrapper<PictureInPictureIntegration>()
    private val swipeRefreshFeature = ViewBoundFeatureWrapper<SwipeRefreshFeature>()
    private val windowFeature = ViewBoundFeatureWrapper<WindowFeature>()
    protected var webExtensionActionPopupPanel: WebExtensionActionPopupPanel? = null
    protected lateinit var runnable: Runnable
    private lateinit var progressBarTrackerRunnable: Runnable
    protected var handler = Handler(Looper.getMainLooper())

    private val readerViewFeature = ViewBoundFeatureWrapper<ReaderViewIntegration>()

    private val readerViewBar: ReaderViewControlsBar
        get() = requireView().findViewById(R.id.readerViewBar)
    private val readerViewAppearanceButton: FloatingActionButton
        get() = requireView().findViewById(R.id.readerViewAppearanceButton)

    private val backButtonHandler: List<ViewBoundFeatureWrapper<*>> = listOf(
        fullScreenFeature,
        findInPageIntegration,
        readerViewFeature,
        toolbarIntegration,
        sessionFeature
    )

    private val thumbnailsFeature = ViewBoundFeatureWrapper<BrowserThumbnails>()

    private val awesomeBar: AwesomeBarWrapper
        get() = requireView().findViewById(R.id.awesomeBar)
    private val toolbar: BrowserToolbar
        get() = requireView().findViewById(R.id.toolbar)
    private val engineView: EngineView
        get() = requireView().findViewById<View>(R.id.engineView) as EngineView

    protected val sessionId: String?
        get() = arguments?.getString(SESSION_ID)

    private lateinit var requestDownloadPermissionsLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var requestSitePermissionsLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var requestPromptsPermissionsLauncher: ActivityResultLauncher<Array<String>>

    private lateinit var browsingModeManager: BrowsingModeManager
    internal lateinit var themeManager: ThemeManager

    private val settingsViewModel: SettingsViewModel by viewModels()

    /**
     * Initializes themeManager, browsingModeManager, and permissions launchers
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeManager = (activity as BrowserActivity).themeManager
        browsingModeManager = (activity as BrowserActivity).browsingModeManager
        requestDownloadPermissionsLauncher =
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
                val permissions = results.keys.toTypedArray()
                val grantResults =
                    results.values
                        .map {
                            if (it) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
                        }
                        .toIntArray()
                downloadsFeature.withFeature {
                    it.onPermissionsResult(permissions, grantResults)
                }
            }

        requestSitePermissionsLauncher =
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
                val permissions = results.keys.toTypedArray()
                val grantResults =
                    results.values
                        .map {
                            if (it) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
                        }
                        .toIntArray()
                sitePermissionFeature.withFeature {
                    it.onPermissionsResult(permissions, grantResults)
                }
            }

        requestPromptsPermissionsLauncher =
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
                val permissions = results.keys.toTypedArray()
                val grantResults =
                    results.values
                        .map {
                            if (it) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
                        }
                        .toIntArray()
                promptsFeature.withFeature {
                    it.onPermissionsResult(permissions, grantResults)
                }
            }
    }

    /* CENO: do not make onCreateView "final", needs to be overridden by CenoHomeFragment */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentBrowserBinding.inflate(inflater, container, false)
        container?.background =
            ContextCompat.getDrawable(requireContext(), R.drawable.blank_background)
        (activity as AppCompatActivity).supportActionBar!!.hide()
        return binding.root
    }

    /* CENO: not using Jetpack ComposeUI anywhere yet
    *  option was removed from Settings, will be added back if needed */
    //abstract val shouldUseComposeUI: Boolean

    @SuppressLint("ClickableViewAccessibility")
    @Suppress("LongMethod")
    @CallSuper
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        sessionFeature.set(
            feature = SessionFeature(
                requireComponents.core.store,
                requireComponents.useCases.sessionUseCases.goBack,
                requireComponents.useCases.sessionUseCases.goForward,
                binding.engineView,
                sessionId
            ),
            owner = this,
            view = view,
        )

        val readerViewIntegration = ReaderViewIntegration(
            requireContext(),
            requireComponents.core.engine,
            requireComponents.core.store,
            binding.toolbar,
            readerViewBar,
            readerViewAppearanceButton
        )

        readerViewFeature.set(
            feature = readerViewIntegration,
            owner = this,
            view = view
        )


        /* CENO: Add onTabUrlChanged listener to toolbar, to handle fragment transactions */
        toolbarIntegration.set(
            feature = ToolbarIntegration(
                requireContext(),
                requireActivity(),
                binding.toolbar,
                requireComponents.core.historyStorage,
                requireComponents.core.store,
                requireComponents.useCases.sessionUseCases,
                requireComponents.useCases.webAppUseCases,
                sessionId,
                readerViewIntegration,
                bookmarkTapped = { url: String, title: String ->
                    viewLifecycleOwner.lifecycleScope.launch {
                        bookmarkTapped(url, title)
                    }
                }
            ),
            owner = this,
            view = view,
        )

        contextMenuIntegration.set(
            feature = ContextMenuIntegration(
                requireContext(),
                parentFragmentManager,
                requireComponents.core.store,
                requireComponents.useCases.tabsUseCases,
                requireComponents.useCases.contextMenuUseCases,
                binding.engineView,
                view,
                sessionId,
            ),
            owner = this,
            view = view,
        )

        shareDownloadsFeature.set(
            ShareResourceFeature(
                context = requireContext().applicationContext,
                httpClient = requireComponents.core.client,
                store = requireComponents.core.store,
                tabId = sessionId,
            ),
            owner = this,
            view = view,
        )

        downloadsFeature.set(
            feature = DownloadsFeature(
                requireContext(),
                store = requireComponents.core.store,
                useCases = requireComponents.useCases.downloadsUseCases,
                fragmentManager = childFragmentManager,
                downloadFileUtils = DefaultDownloadFileUtils(
                    context = requireContext().applicationContext,
                    downloadLocation = {
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).path
                    },
                ),
                downloadManager = FetchDownloadManager(
                    requireContext().applicationContext,
                    requireComponents.core.store,
                    DownloadService::class,
                    notificationsDelegate = requireComponents.notificationsDelegate,
                ),
                onNeedToRequestPermissions = { permissions ->
                    requestDownloadPermissionsLauncher.launch(permissions)
                },
            ),
            owner = this,
            view = view,
        )

        appLinksFeature.set(
            feature = AppLinksFeature(
                requireContext(),
                store = requireComponents.core.store,
                sessionId = sessionId,
                fragmentManager = parentFragmentManager,
                launchInApp = {
                    prefs.getBoolean(
                        requireContext().getPreferenceKey(R.string.pref_key_launch_external_app),
                        false
                    )
                },
            ),
            owner = this,
            view = view,
        )

        promptsFeature.set(
            feature = PromptFeature(
                fragment = this,
                store = requireComponents.core.store,
                tabsUseCases = requireComponents.useCases.tabsUseCases,
                customTabId = sessionId,
                fileUploadsDirCleaner = requireComponents.core.fileUploadsDirCleaner,
                fragmentManager = parentFragmentManager,
                onNeedToRequestPermissions = { permissions ->
                    requestPromptsPermissionsLauncher.launch(permissions)
                },
            ),
            owner = this,
            view = view,
        )

        windowFeature.set(
            feature = WindowFeature(
                requireComponents.core.store,
                requireComponents.useCases.tabsUseCases
            ),
            owner = this,
            view = view,
        )

        fullScreenFeature.set(
            feature = FullScreenFeature(
                store = requireComponents.core.store,
                sessionUseCases = requireComponents.useCases.sessionUseCases,
                tabId = sessionId,
                viewportFitChanged = ::viewportFitChanged,
                fullScreenChanged = ::fullScreenChanged,
            ),
            owner = this,
            view = view,
        )

        findInPageIntegration.set(
            feature = FindInPageIntegration(
                requireComponents.core.store,
                sessionId,
                binding.findInPageBar as FindInPageView,
                binding.engineView
            ),
            owner = this,
            view = view,
        )

        sitePermissionFeature.set(
            feature = SitePermissionsFeature(
                context = requireContext(),
                fragmentManager = parentFragmentManager,
                sessionId = sessionId,
                storage = requireComponents.core.geckoSitePermissionsStorage,
                onNeedToRequestPermissions = { permissions ->
                    requestSitePermissionsLauncher.launch(permissions)
                },
                onShouldShowRequestPermissionRationale = { shouldShowRequestPermissionRationale(it) },
                store = requireComponents.core.store,
                coroutineScope = requireComponents.applicationScope,
            ),
            owner = this,
            view = view,
        )

        pictureInPictureIntegration.set(
            feature = PictureInPictureIntegration(
                requireComponents.core.store,
                requireActivity(),
                sessionId,
            ),
            owner = this,
            view = view,
        )

        swipeRefreshFeature.set(
            feature = SwipeRefreshFeature(
                requireComponents.core.store,
                requireComponents.useCases.sessionUseCases.reload,
                binding.swipeRefresh,
            ),
            owner = this,
            view = view,
        )

        /* CENO: Add purge button to toolbar */
        if (prefs.getBoolean(
                requireContext().getPreferenceKey(R.string.pref_key_clear_in_toolbar),
                true
            )
        ) {
            val clearButtonFeature = ClearButtonFeature(
                requireContext(),
                viewLifecycleOwner,
                prefs.getString(
                    requireContext().getPreferenceKey(R.string.pref_key_clear_behavior), "0"
                )!!
                    .toInt()
            )
            binding.toolbar.addBrowserAction(
                ClearToolbarAction(
                    listener = {
                        clearButtonFeature.onClick()
                    },
                    context = themeManager.getContext()
                )
            )
        }

        if (prefs.getBoolean(
                requireContext().getPreferenceKey(R.string.pref_key_toolbar_hide),
                false
            )
        ) {
            binding.toolbar.enableDynamicBehavior(
                requireContext(),
                binding.swipeRefresh,
                binding.engineView,
                PreferenceManager.getDefaultSharedPreferences(requireContext())
                    .getBoolean(
                        requireContext().getPreferenceKey(R.string.pref_key_toolbar_position),
                        false
                    )
            )
        } else {
            binding.toolbar.showAsFixed(
                binding.engineView,
                prefs.getBoolean(
                    requireContext().getPreferenceKey(R.string.pref_key_toolbar_position),
                    false
                )
            )
        }

        AwesomeBarFeature(awesomeBar, toolbar, engineView).let {
            if (Settings.shouldShowSearchSuggestions(requireContext())) {
                it.addSearchProvider(
                    requireComponents.core.store,
                    requireComponents.useCases.searchUseCases.defaultSearch,
                    fetchClient = requireComponents.core.client,
                    mode = SearchSuggestionProvider.Mode.MULTIPLE_SUGGESTIONS,
                    engine = requireComponents.core.engine,
                    limit = 5,
                    filterExactMatch = true
                )
            }
            it.addSessionProvider(
                resources,
                requireComponents.core.store,
                requireComponents.useCases.tabsUseCases.selectTab
            )
            it.addHistoryProvider(
                requireComponents.core.historyStorage,
                requireComponents.useCases.sessionUseCases.loadUrl
            )
            it.addClipboardProvider(
                requireContext(),
                requireComponents.useCases.sessionUseCases.loadUrl
            )
        }

        TabCounterView(
            toolbar = toolbar,
            sessionId = sessionId,
            store = requireComponents.core.store,
            showTabs = ::showTabs,
            lifecycleOwner = this,
            browsingModeManager = browsingModeManager,
            themeManager = themeManager
        )

        thumbnailsFeature.set(
            feature = BrowserThumbnails(
                requireContext(),
                engineView,
                requireComponents.core.store
            ),
            owner = this,
            view = view
        )

        observeTabSelection(requireComponents.core.store)

        // start runnable to continuously fetch new source counts
        runnable = Runnable {
            lifecycleScope.launch {
                withContext(IO) {
                    updateStats()
                    handler.postDelayed(runnable, SOURCES_COUNT_FETCH_DELAY)
                }
            }
        }

        handler.postDelayed(runnable, SOURCES_COUNT_FETCH_DELAY)

        progressBarTrackerRunnable = Runnable {
            binding.sourcesProgressBar.isGone = true
            setStatusIconFromCachedData()
        }

        val callback: OnBackPressedCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Custom back press logic
                this@BaseBrowserFragment.onBackPressed()
                isEnabled = false
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, callback)
    }

    override fun onStart() {
        super.onStart()
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        /* CENO: Set toolbar appearance based on whether current tab is private or not
         * Doing this in onStart so it does not depend onViewCreated, which isn't run on returning to activity
         */

        binding.toolbar.private = themeManager.currentMode.isPersonal
        themeManager.applyTheme(binding.toolbar)

        binding.progressBarShield.background = ContextCompat.getDrawable(
            requireContext(),
            if (themeManager.currentMode.isPersonal) {
                R.color.fx_mobile_private_layer_color_1
            } else {
                requireContext().theme.resolveAttribute(
                    R.attr.toolbarBackground
                )
            }
        )
        // set Ceno icon as status icon
        setStatusIconFromCachedData()

        val isToolbarPositionTop = prefs.getBoolean(
            requireContext().getPreferenceKey(R.string.pref_key_toolbar_position),
            false
        )

        val toolBarCoordinatorLayoutParams =
            binding.toolbar.layoutParams as CoordinatorLayout.LayoutParams

        val progressBarShieldLayoutParams =
            binding.progressBarShield.layoutParams as CoordinatorLayout.LayoutParams

        val sourcesProgressCoordinatorLayoutParams =
            binding.sourcesProgressBar.layoutParams as CoordinatorLayout.LayoutParams
        sourcesProgressCoordinatorLayoutParams.anchorId = binding.toolbar.id

        binding.toolbar.display.progressGravity = if (isToolbarPositionTop) {
            // reset layout_gravity of toolbar layout
            toolBarCoordinatorLayoutParams.gravity = Gravity.TOP

            // reset constraint of the sources progress bar
            sourcesProgressCoordinatorLayoutParams.anchorGravity = Gravity.BOTTOM

            // reset constraint of the progress bar shield
            progressBarShieldLayoutParams.anchorGravity = Gravity.TOP

            DisplayToolbar.Gravity.TOP
        } else {
            // reset layout_gravity of toolbar layout
            toolBarCoordinatorLayoutParams.gravity = Gravity.BOTTOM

            // reset constraint of the sources progress bar
            sourcesProgressCoordinatorLayoutParams.anchorGravity = Gravity.TOP

            // reset constraint of the progress bar shield
            progressBarShieldLayoutParams.anchorGravity = Gravity.BOTTOM

            DisplayToolbar.Gravity.BOTTOM
        }

        binding.sourcesProgressBar.requestLayout()
        binding.toolbar.layoutParams = toolBarCoordinatorLayoutParams

        updateOuinetStatus()
    }

    private fun updateOuinetStatus() {
        binding.root.consumeFrom(requireComponents.appStore, viewLifecycleOwner) {
            if (ouinetStatus != it.ouinetStatus) {
                ouinetStatus = it.ouinetStatus
                activity?.applicationContext?.let { ctx ->
                    val message: String? = when (ouinetStatus) {
                        Ouinet.RunningState.Starting -> getString(R.string.ceno_ouinet_connecting)
                        Ouinet.RunningState.Started -> getString(R.string.ceno_ouinet_connected)
                        Ouinet.RunningState.Stopped -> getString(R.string.ceno_ouinet_disconnected)
                        else -> null
                    }
                    message?.let { msg ->
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG)
                            .show()
                    }
                }
            }
        }
    }

    fun showWebExtensionPopupPanel() {
        val tab = requireContext().components.core.store.state.selectedTab!!

        webExtensionActionPopupPanel = WebExtensionActionPopupPanel(
            context = requireContext(),
            lifecycleOwner = this,
            tabUrl = tab.content.url,
            isConnectionSecure = tab.content.securityInfo.isSecure,
            requireComponents.appStore.state.sourceCounts[tab.content.url]
        ).also { currentEtp -> currentEtp.show() }

        webExtensionActionPopupPanel?.setOnCancelListener {
            onCancelSourcesPopup()
        }
    }

    open fun onCancelSourcesPopup() = Unit

    private fun showTabs() {
        (activity?.supportFragmentManager?.findFragmentById(R.id.nav_host_fragment) as NavHostFragment).apply {
            navController.navigate(
                R.id.action_global_tabsTray
            )
        }
    }

    internal fun observeTabSelection(store: BrowserStore) {
        consumeFlow(store) { flow ->
            flow.ifAnyChanged {
                arrayOf(it.selectedTabId)
            }
                .mapNotNull {
                    it.selectedTab
                }
                .collect {
                    handleTabSelected(it)
                }
        }
    }

    private fun handleTabSelected(selectedTab: TabSessionState) {
        if (!this.isRemoving) {
            updateThemeForSession(selectedTab)
        }
    }

    private fun updateThemeForSession(selectedTab: TabSessionState) {
        val sessionMode = BrowsingMode.fromBoolean(selectedTab.content.private)
        if (sessionMode != browsingModeManager.mode) {
            browsingModeManager.mode = sessionMode
            //reload fragment
            val fragmentId = findNavController().currentDestination?.id
            findNavController().popBackStack(fragmentId!!, true)
            findNavController().navigate(fragmentId)
        }
    }

    private fun fullScreenChanged(enabled: Boolean) {
        if (enabled) {
            activity?.enterImmersiveMode()
            binding.toolbar.visibility = View.GONE
            binding.progressBarShield.visibility = View.GONE
            binding.sourcesProgressBar.visibility = View.GONE
            binding.engineView.setDynamicToolbarMaxHeight(0)
        } else {
            activity?.exitImmersiveMode()
            binding.toolbar.visibility = View.VISIBLE
            binding.progressBarShield.visibility = View.VISIBLE
            binding.sourcesProgressBar.visibility = View.VISIBLE
            binding.engineView.setDynamicToolbarMaxHeight(resources.getDimensionPixelSize(R.dimen.browser_toolbar_height))
        }
    }

    private fun viewportFitChanged(viewportFit: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            requireActivity().window.attributes.layoutInDisplayCutoutMode = viewportFit
        }
    }

    @CallSuper
    override fun onBackPressed(): Boolean {
        handler.removeCallbacksAndMessages(progressBarTrackerRunnable)
        handler.postDelayed(progressBarTrackerRunnable, HIDE_PROGRESS_BAR_DELAY)
        return backButtonHandler.any { it.onBackPressed() }
    }

    final override fun onHomePressed(): Boolean {
        return pictureInPictureIntegration.get()
            ?.onHomePressed() ?: false
    }

    final override fun onPictureInPictureModeChanged(enabled: Boolean) {
        val session = requireComponents.core.store.state.selectedTab
        val fullScreenMode = session?.content?.fullScreen ?: false
        // If we're exiting PIP mode and we're in fullscreen mode, then we should exit fullscreen mode as well.
        if (!enabled && fullScreenMode) {
            onBackPressed()
            fullScreenChanged(false)
        }
    }

    companion object {
        private const val SESSION_ID = "session_id"
        protected const val SOURCES_COUNT_FETCH_DELAY = 500L
        private const val HIDE_PROGRESS_BAR_DELAY = 1500L

        const val DIST_CACHE = "dist-cache"
        const val ORIGIN = "origin"
        const val INJECTOR = "injector"
        const val PROXY = "proxy"
        const val LOCAL_CACHE = "local-cache"

        const val URL = "url"
    }

    private val portDelegate: WebExtension.PortDelegate = object : WebExtension.PortDelegate {
        @Suppress("LongMethod")
        override fun onPortMessage(
            message: Any, port: WebExtension.Port
        ) {
            if (context == null)
                return

            requireContext().components.core.store.state.selectedTab?.let { tab ->
                // the percentage progress for the webpage
                val webPageLoadProgress = tab.content.progress
                val url = tab.content.url.withoutScheme()
                val sourceCounts = requireContext().components.appStore.state.sourceCounts

                // introduced this for efficiency, so that the runnable is called only as at when needed
                var isFullyLoaded = false

                // `message` returns as undefined sometimes. This check handles that
                if (!(message as String?).isNullOrEmpty() && message != "undefined" && JSONObject(
                        message
                    ).length() != 0
                ) {
                    // set sources progress bar
                    val response = JSONObject(message)

                    val isErrorPageKnown = settingsViewModel.isTabSessionErrorPage(
                        requireContext(),
                        tab.id,
                        tab.content.url
                    )

                    if (
                        tab.content.title == getString(R.string.error_page_title) &&
                        !isErrorPageKnown &&
                        response.has("html") &&
                        checkIsErrorPage(tab, response.getString("html")) &&
                        arguments?.getString("rendered") == null
                    ) {
                        settingsViewModel.storeErrorPageTab(
                            requireContext(),
                            tab.id,
                            tab.content.url
                        )
                        findNavController().navigate(
                            R.id.action_global_browser_error_page,
                            Bundle().apply {
                                putString("site", tab.content.url)
                                putBoolean("rendered", true)
                            }
                        )
                        return@let
                    }

                    val extTabUrl = if (response.has(URL)) response.getString(URL)
                        .withoutScheme() else "0"
                    if (url == extTabUrl) {
                        // Only update counts if the url included in the response matches the current tab url
                        sourceCounts[url] = response
                        requireContext().components.appStore.dispatch(
                            AppAction.SourceCountsChange(
                                sourceCounts
                            )
                        )
                    }
                    sourceCounts[url]?.let { counts ->
                        // update sources BottomSheet if the reference is not null
                        webExtensionActionPopupPanel?.onCountsFetched(counts)

                        val origin = if (counts.has(ORIGIN)) counts.getString(ORIGIN)
                            .toFloat() else 0F
                        val injector = if (counts.has(INJECTOR)) counts.getString(INJECTOR)
                            .toFloat() else 0F
                        val proxy = if (counts.has(PROXY)) counts.getString(PROXY)
                            .toFloat() else 0F
                        val distCache = if (counts.has(DIST_CACHE)) counts.getString(DIST_CACHE)
                            .toFloat() else 0F

                        if ((webPageLoadProgress == 100) || tab.content.fullScreen) {
                            isFullyLoaded = true
                            handler.removeCallbacksAndMessages(progressBarTrackerRunnable)
                            handler.postDelayed(progressBarTrackerRunnable, HIDE_PROGRESS_BAR_DELAY)
                            binding.errorPageProgressBar.isGone = true
                        } else if (webPageLoadProgress < 100) {
                            isFullyLoaded = false
                            handler.removeCallbacksAndMessages(progressBarTrackerRunnable)
                            binding.sourcesProgressBar.isGone = false

                            // reset the status icon
                            setStatusIcon()
                        }

                        val sum = distCache + origin + injector + proxy

                        binding.sourcesProgressBar.removeAllViews()

                        // Add direct-from-website source
                        if (origin > 0) binding.sourcesProgressBar.addView(
                            requireContext().createSegment(
                                origin.div(sum)
                                    .times(100)
                                    .run {
                                        if (webPageLoadProgress == 100) this else this.times(
                                            (100 - webPageLoadProgress).div(
                                                100.0F
                                            )
                                        )
                                    },
                                R.color.ceno_sources_green
                            )
                        ).also {
                            binding.errorPageProgressBar
                                .setIndicatorColor(requireContext().getColor(R.color.ceno_sources_green))
                        }

                        // Add via-ceno-network source
                        if ((proxy + injector) > 0) binding.sourcesProgressBar.addView(
                            requireContext().createSegment(
                                (proxy + injector).div(sum)
                                    .times(100)
                                    .run {
                                        if (webPageLoadProgress == 100) this else this.times(
                                            (100 - webPageLoadProgress).div(
                                                100.0F
                                            )
                                        )
                                    },
                                R.color.ceno_sources_orange
                            )
                        ).also {
                            binding.errorPageProgressBar
                                .setIndicatorColor(requireContext().getColor(R.color.ceno_sources_orange))
                        }

                        // Add via Ceno cache
                        if (distCache > 0) binding.sourcesProgressBar.addView(
                            requireContext().createSegment(
                                distCache.div(sum)
                                    .times(100)
                                    .run {
                                        if (webPageLoadProgress == 100) this else this.times(
                                            (100 - webPageLoadProgress).div(
                                                100.0F
                                            )
                                        )
                                    },
                                R.color.ceno_sources_blue
                            )
                        ).also {
                            binding.errorPageProgressBar
                                .setIndicatorColor(requireContext().getColor(R.color.ceno_sources_blue))
                        }

                        // Add progressbar if the webpage hasn't loaded completely
                        if (webPageLoadProgress < 100) binding.sourcesProgressBar.addView(
                            requireContext().createSegment(
                                (100 - webPageLoadProgress).toFloat(),
                                R.color.ceno_grey_300
                            )
                        ).also {
                            binding.errorPageProgressBar
                                .setIndicatorColor(requireContext().getColor(R.color.ceno_grey_300))
                        }
                    }
                    if (sourceCounts[url] == null) {
                        binding.sourcesProgressBar.removeAllViews()
                        binding.sourcesProgressBar.addView(
                            requireContext().createSegment(
                                webPageLoadProgress.toFloat(),
                                R.color.ceno_grey_300
                            )
                        )
                    }
                } else {
                    // The main point of this check is to make the progressBar visible (color accent) when the sources haven't been fetched yet

                    // compare the URL key in `cachedSourceCounts` with the current tab's URL.
                    // The URL key in `cachedSourceCounts` is only set when sources have been successfully fetched at least once
                    if (sourceCounts[url] == null) {
                        binding.sourcesProgressBar.removeAllViews()
                        binding.sourcesProgressBar.addView(
                            requireContext().createSegment(
                                webPageLoadProgress.toFloat(),
                                R.color.ceno_grey_300
                            )
                        )
                    }
                }
            }
        }

        override fun onDisconnect(port: WebExtension.Port) {
            if (port === context?.components?.webExtensionPort?.mPort) {
                context?.components?.webExtensionPort?.mPort = null
            }
        }
    }

    private fun determineToolbarIcon(
        directCount: Float,
        cenoNetwork: Float,
        cenoCache: Float
    ): Int {
        // if they are all zeroes, return the default icon
        if (directCount + cenoNetwork + cenoCache == 0F) return R.drawable.ic_status

        // check for highest count
        return when {
            directCount >= cenoNetwork && directCount >= cenoCache -> R.drawable.ic_status_green
            cenoNetwork >= cenoCache -> R.drawable.ic_status_orange
            else -> R.drawable.ic_status_blue
        }
    }

    private fun setStatusIcon(icon: Int? = R.drawable.ic_status) {

        val statusIcon = ContextCompat.getDrawable(
            themeManager.getContext(),
            icon!!
        )!!

        /* CENO: this replaces the shield icon in the address bar
         * with the ceno logo, regardless of tracking protection state
         */

        binding.toolbar.display.icons = DisplayToolbar.Icons(
            emptyIcon = null,
            trackingProtectionTrackersBlocked = statusIcon,
            trackingProtectionNothingBlocked = statusIcon,
            trackingProtectionException = statusIcon,
            highlight = ContextCompat.getDrawable(
                themeManager.getContext(),
                R.drawable.mozac_dot_notification
            )!!
        )
    }

    private fun setStatusIconFromCachedData() {
        val url =
            context?.components?.core?.store?.state?.selectedTab?.content?.url?.withoutScheme()
        context?.components?.appStore?.state?.sourceCounts?.let { counts ->
            counts[url]?.let {
                val distCache = if (it.has(DIST_CACHE)) it.getString(DIST_CACHE)
                    .toFloat() else 0F
                val origin = if (it.has(ORIGIN)) it.getString(ORIGIN)
                    .toFloat() else 0F
                val injector = if (it.has(INJECTOR)) it.getString(INJECTOR)
                    .toFloat() else 0F
                val proxy = if (it.has(PROXY)) it.getString(PROXY)
                    .toFloat() else 0F

                setStatusIcon(
                    determineToolbarIcon(
                        directCount = origin,
                        cenoNetwork = proxy + injector,
                        cenoCache = distCache
                    )
                )
            } ?: setStatusIcon()
        } ?: setStatusIcon()
    }

    protected fun updateStats() {

        context?.components?.webExtensionPort?.mPort?.let {
            it.setDelegate(portDelegate)
            val message = JSONObject()
            message.put("requestSources", "true")
            it.postMessage(message)
        }
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(runnable)
        handler.removeCallbacks(progressBarTrackerRunnable)

        val tabId = requireContext().components.core.store.state.selectedTab?.id ?: return
        settingsViewModel.removeErrorPageTab(
            requireContext(),
            tabId
        )
    }

    private suspend fun bookmarkTapped(sessionUrl: String, sessionTitle: String) = withContext(IO) {
        val bookmarksStorage = requireComponents.core.bookmarksStorage
        val existing =
            bookmarksStorage
                .getBookmarksWithUrl(sessionUrl)
                .getOrDefault(listOf())
                .firstOrNull {
                    it.url == sessionUrl
                }
        if (existing != null) {
            // Bookmark exists, go to edit bookmark
            withContext(Main) {
                findNavController().navigate(
                    R.id.action_global_edit_bookmark,
                    Bundle().apply {
                        putString(BookmarkFragment.BOOKMARK_GUID, existing.guid)
                    }
                )
            }
        } else {
            // Save bookmark
            try {
                Result.runCatching {
                    // This targets the App's root directory
                    val parentGuid = BookmarkRoot.Mobile.id

                    bookmarksStorage.getBookmark(parentGuid)
                    val guid = bookmarksStorage.addItem(
                        parentGuid,
                        url = sessionUrl,
                        title = sessionTitle,
                        position = null,
                    )
                        .getOrNull()

                    view?.let {
                        val snackbar = Snackbar
                            .make(it, getString(R.string.saved_in_bookmarks), Snackbar.LENGTH_LONG)
                        snackbar.setAction(getString(R.string.edit_bookmark_label)) {
                            CoroutineScope(Main).launch {
                                findNavController().navigate(
                                    R.id.action_global_edit_bookmark,
                                    Bundle().apply {
                                        putString(BookmarkFragment.BOOKMARK_GUID, guid)
                                    }
                                )
                            }
                        }
                        val view = snackbar.view
                        val params = view.layoutParams as ViewGroup.MarginLayoutParams
                        params.setMargins(32, 0, 32, 32)
                        view.layoutParams = params
                        snackbar.show()
                    }
                }
                    .getOrElse {
                        throw PlacesApiException.UrlParseFailed(reason = "no parent node")
                    }
            } catch (_: PlacesApiException.UrlParseFailed) {
                withContext(Main) {
                    view?.let {
                        Toast.makeText(requireContext(), "Invalid URL", Toast.LENGTH_SHORT)
                            .show()
                    }
                }
            }
        }
    }

    private fun checkIsErrorPage(
        tab: TabSessionState,
        rawDom: String,
        reloadOnly: Boolean = false
    ): Boolean {
        if (!tab.content.securityInfo.isSecure)
            return false

        val tabCert = tab.content.securityInfo.certificate ?: return false

        val pem = File(requireComponents.ouinet.config.caRootCertPath).readText()
        val trusted = CertificateFactory.getInstance("X.509")
            .generateCertificate(pem.byteInputStream()) as X509Certificate

        try {
            tabCert.checkValidity()
            tabCert.verify(trusted.publicKey)
        } catch (e: Exception) {
            return false
        }

        if (reloadOnly) return true

        val dom = rawDom.split("\n")
            .also {
                if (it.size < 2) return false
            }

        val injectedData = try {
            Base64.decode(dom[dom.size - 3].encodeToByteArray(), Base64.NO_WRAP)
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }

        val injectedSignature = dom[dom.size - 2].encodeToByteArray()
        return settingsViewModel
            .verifyWithAndroidKeystore(injectedData, injectedSignature)
    }
}
