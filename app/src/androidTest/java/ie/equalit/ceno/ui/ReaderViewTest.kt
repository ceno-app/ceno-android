package ie.equalit.ceno.ui

import ie.equalit.ceno.helpers.AndroidAssetDispatcher
import ie.equalit.ceno.helpers.BrowserActivityTestRule
import ie.equalit.ceno.helpers.RetryTestRule
import ie.equalit.ceno.helpers.TestAssetHelper
import ie.equalit.ceno.ui.robots.mDevice
import ie.equalit.ceno.ui.robots.navigationToolbar
import ie.equalit.ceno.ui.robots.onboarding
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ReaderViewTest {

    private lateinit var mockWebServer: MockWebServer

    @get:Rule
    val activityTestRule = BrowserActivityTestRule()

    @Rule
    @JvmField
    val retryTestRule = RetryTestRule(3)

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
    fun verifyReaderViewDetectionTest() {
        val readerViewPage = TestAssetHelper.getLoremIpsumAsset(mockWebServer)

        navigationToolbar {
        }.enterUrlAndEnterToBrowser(readerViewPage.url) {
        }
        mDevice.waitForIdle(5000)
        navigationToolbar {
        }.openThreeDotMenu {
            mDevice.waitForIdle(5000)
            verifyEnableReaderViewButton()
        }
            .clickReaderViewButton {
                verifyAppearanceButtonExists()
                clickAppearanceButton()
                verifyAppearanceMenuExists()
            }
            .dismissAppearanceMenu {
            }
        navigationToolbar {
        }.openThreeDotMenu {
            mDevice.waitForIdle(5000)
            verifyDisableReaderViewButton()
        }
            .clickDisableReaderViewButton {
                verifyAppearanceButtonDoesntExists()
            }
    }

    @Test
    fun readerViewFontChangeTest() {
        val readerViewPage = TestAssetHelper.getLoremIpsumAsset(mockWebServer)

        navigationToolbar {
        }.enterUrlAndEnterToBrowser(readerViewPage.url) {
        }
        mDevice.waitForIdle(5000)
        navigationToolbar {
        }.openThreeDotMenu {
            mDevice.waitForIdle(5000)
            verifyEnableReaderViewButton()
        }
            .clickReaderViewButton {
                verifyAppearanceButtonExists()
                clickAppearanceButton()
                verifyAppearanceMenuExists()
                verifyFontGroupButtons()
                clickSansSerifButton()
                verifyActiveAppearanceFont("SANSSERIF")
                clickSerifButton()
                verifyActiveAppearanceFont("SERIF")
            }
    }

    @Test
    fun readerViewFontSizeChangeTest() {
        val readerViewPage = TestAssetHelper.getLoremIpsumAsset(mockWebServer)

        navigationToolbar {
        }.enterUrlAndEnterToBrowser(readerViewPage.url) {
        }
        mDevice.waitForIdle(5000)
        navigationToolbar {
        }.openThreeDotMenu {
            mDevice.waitForIdle(5000)
            verifyEnableReaderViewButton()
        }
            .clickReaderViewButton {
                verifyAppearanceButtonExists()
                clickAppearanceButton()
                verifyAppearanceMenuExists()
                verifyIncreaseFontSizeButton()
                verifyDecreaseFontSizeButton()
                verifyAppearanceFontSize(3)
                clickIncreaseFontSizeButton()
                verifyAppearanceFontSize(4)
                clickDecreaseFontSizeButton()
                verifyAppearanceFontSize(3)
            }
    }

    @Test
    fun readerViewColorSchemeChangeTest() {
        val readerViewPage = TestAssetHelper.getLoremIpsumAsset(mockWebServer)

        navigationToolbar {
        }.enterUrlAndEnterToBrowser(readerViewPage.url) {
        }
        mDevice.waitForIdle(5000)
        navigationToolbar {
        }.openThreeDotMenu {
            mDevice.waitForIdle(5000)
            verifyEnableReaderViewButton()
        }
            .clickReaderViewButton {
                verifyAppearanceButtonExists()
                clickAppearanceButton()
                verifyAppearanceMenuExists()
                verifyColorSchemeGroupButtons()
                clickSepiaColorButton()
                verifyAppearanceColorScheme("SEPIA")
                clickDarkColorButton()
                verifyAppearanceColorScheme("DARK")
                clickLightColorButton()
                verifyAppearanceColorScheme("LIGHT")
            }
    }
}
