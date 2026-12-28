package ie.equalit.ceno.ui

import ie.equalit.ceno.helpers.AndroidAssetDispatcher
import ie.equalit.ceno.helpers.BrowserActivityTestRule
import ie.equalit.ceno.helpers.RetryTestRule
import ie.equalit.ceno.helpers.TestAssetHelper
import ie.equalit.ceno.ui.robots.homepage
import ie.equalit.ceno.ui.robots.navigationToolbar
import ie.equalit.ceno.ui.robots.onboarding
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class HomepageTest {
    private lateinit var mockWebServer: MockWebServer

    @get:Rule
    val activityTestRule = BrowserActivityTestRule()

    @Rule
    @JvmField
    val retryTestRule = RetryTestRule(1)

    @Before
    fun setUp() {
        mockWebServer = MockWebServer().apply {
            dispatcher = AndroidAssetDispatcher()
            start()
        }
        onboarding {
        }.skipOnboardingIfNeeded()
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun cenoNetworkStatusIconTest() {
        homepage {
            verifyCenoNetworkStatusIcon()
            openCenoNetworkStatusDialog()
            verifyCenoNetworkStatusDialog()
        }
    }

    @Test
    fun backButtonTest() {
        val pageLinks = TestAssetHelper.getGenericAssets(mockWebServer)

        navigationToolbar {
        }.enterUrlAndEnterToBrowser(pageLinks[3].url) {
            clickMatchingText("Link 3")
            verifyPageContent("Page content: 3")
            clickMatchingText("Link 2")
            verifyPageContent("Page content: 2")
            clickMatchingText("Link 1")
            verifyPageContent("Page content: 1")
        }
        navigationToolbar {
            // Open text entry for address bar
        }.clickToolbar {
            // Close text entry keyboard
        }.goBack {
            // Close text entry pop-up
        }.goBack {
            verifyPageContent("Page content: 1")
        }.goBack {
            verifyPageContent("Page content: 2")
        }
        navigationToolbar {
            // Open text entry for address bar
        }.clickToolbar {
            // Close text entry keyboard
        }.goBack {
            // Close text entry pop-up
        }.goBack {
            verifyPageContent("Page content: 2")
        }.goBack {
            verifyPageContent("Page content: 3")
        }.goBack {
            verifyPageContent("Page content: 4")
        }.goBack {
            // Back to homepage
        }
        cenoNetworkStatusIconTest()
    }
}
