package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.AppSettings
import com.example.data.model.GeneratedIdentity
import com.example.service.AutomationScriptBuilder
import com.example.service.TempMailDomain
import com.example.service.TempMailInbox
import com.example.service.TempMailMessage
import com.example.service.TempMailProvider
import com.example.service.TempMailService
import com.example.service.TempMailUiState
import com.example.ui.ScreenTab
import com.example.ui.components.MainNavigation
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TempMailScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TempMailAndSmartFillTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun generateProfessionalLocalPart_usesSanitizedFirstAndLastName() {
        val local = TempMailService.generateProfessionalLocalPart("John-Paul", "O'Connor", attempt = 0)
        assertTrue("Expected non-blank email local part", local.isNotBlank())
        assertTrue("Expected local part to stay compact (<=28 chars), got $local", local.length <= 28)
        assertTrue(
            "Expected local part to contain sanitized name stem, got $local",
            local.contains("johnpaul") || local.contains("oconnor")
        )
        assertTrue(
            "Expected local part to contain only safe chars, got $local",
            local.matches(Regex("^[a-z0-9._-]+$"))
        )
    }

    @Test
    fun generateProfessionalLocalPart_fallsBackWhenNamesBlank() {
        val local = TempMailService.generateProfessionalLocalPart("", "   ", attempt = 1)
        assertTrue(
            "Expected fallback stem alex/morgan, got $local",
            local.contains("alex") || local.contains("morgan")
        )
    }

    @Test
    fun extractOtpCodes_extractsEnglishAndArabicAndSkipsYears() {
        val enCodes = TempMailService.extractOtpCodes(
            subject = "Your verification code",
            body = "Copyright 2026 Example Inc. Use OTP code: 482910 to verify your account."
        )
        assertEquals(listOf("482910"), enCodes)
        assertFalse("Should not treat year 2026 as OTP", enCodes.contains("2026"))

        val reverseCodes = TempMailService.extractOtpCodes(
            subject = "Sign in",
            body = "739154 is your verification code for login."
        )
        assertTrue("Expected 739154 in $reverseCodes", reverseCodes.contains("739154"))

        val arCodes = TempMailService.extractOtpCodes(
            subject = "رمز التحقق",
            body = "كود التفعيل الخاص بك هو 558241"
        )
        assertTrue("Expected Arabic OTP 558241 in $arCodes", arCodes.contains("558241"))
    }

    @Test
    fun extractActivationLinks_prioritizesVerifyUrlsAndSkipsNoise() {
        val html = """
            <a href="https://example.com/unsubscribe?id=1">Unsubscribe</a>
            <a href="https://example.com/logo.png">Logo</a>
            <a href="https://facebook.com/example">FB</a>
            <a href="https://example.com/auth/verify?token=abc123xyz">Verify Email</a>
            <a href="https://example.com/privacy">Privacy</a>
        """.trimIndent()
        val links = TempMailService.extractActivationLinks("", html)
        assertEquals(1, links.size)
        assertTrue(links.first().contains("/auth/verify?token=abc123xyz"))
    }

    @Test
    fun smartFormFillScript_includesUpgradedScrollAndFieldHandlers() {
        val id = GeneratedIdentity(
            firstName = "Daniel",
            lastName = "Carter",
            email = "daniel.carter@mail.tm"
        )
        val js = AutomationScriptBuilder.buildSmartFormFillScript(identity = id)
        assertTrue(js.contains("function smartHumanScrollTo(el)"))
        assertTrue(js.contains("function normalizeValueForInput("))
        assertTrue(js.contains("function selectSmartOption("))
        assertTrue(js.contains("isContentEditable") || js.contains("contenteditable"))
        assertTrue(js.contains("setNativeValue"))
    }

    @Test
    fun otpAutoFillScript_handlesSplitSingleAndEscapesQuotes() {
        val jsSubmit = AutomationScriptBuilder.buildOtpAutoFillScript("482910\"test", autoSubmit = true)
        assertTrue(jsSubmit.contains("splitBoxes"))
        assertTrue(jsSubmit.contains("one-time-code"))
        assertTrue(jsSubmit.contains("var autoSubmit = true;"))
        assertTrue(jsSubmit.contains("482910\\\"test"))

        val jsNoSubmit = AutomationScriptBuilder.buildOtpAutoFillScript("123456", autoSubmit = false)
        assertTrue(jsNoSubmit.contains("var autoSubmit = false;"))
    }

    @Test
    fun tempMailScreen_displaysIdentityDomainsInboxOtpAndTriggersActions() {
        val domains = listOf(
            TempMailDomain("mail.tm", TempMailProvider.MAIL_TM),
            TempMailDomain("1secmail.com", TempMailProvider.ONE_SEC_MAIL)
        )
        val inbox = TempMailInbox(
            address = "daniel.carter42@mail.tm",
            password = "secret",
            domain = "mail.tm",
            provider = TempMailProvider.MAIL_TM,
            token = "jwt"
        )
        val msg = TempMailMessage(
            id = "msg_1",
            from = "noreply@service.test",
            subject = "Verify your email",
            intro = "Your verification code is 654321",
            textBody = "Use code 654321 or click https://service.test/verify?token=ok123",
            htmlBody = "",
            receivedAt = "2026-12-30",
            otpCodes = listOf("654321"),
            activationLinks = listOf("https://service.test/verify?token=ok123")
        )
        var created = false
        var filledOtp = ""
        var activatedUrl = ""
        var openedInBrowser = false

        composeRule.setContent {
            MyApplicationTheme {
                TempMailScreen(
                    state = TempMailUiState(
                        domains = domains,
                        selectedDomain = domains.first(),
                        activeInbox = inbox,
                        messages = listOf(msg)
                    ),
                    identity = GeneratedIdentity(firstName = "Daniel", lastName = "Carter", email = inbox.address),
                    onRefreshDomains = {},
                    onSelectDomain = {},
                    onCreateInbox = { created = true },
                    onCheckInbox = {},
                    onSyncEmailToIdentity = {},
                    onFillOtpInBrowser = { filledOtp = it },
                    onActivateLink = { url, open ->
                        activatedUrl = url
                        openedInBrowser = open
                    },
                    onToggleAutoPoll = {},
                    onToggleAutoFillOtp = {},
                    onToggleAutoActivate = {}
                )
            }
        }

        composeRule.onNodeWithTag("temp_mail_create_button").assertIsDisplayed().performClick()
        assertTrue(created)

        composeRule.onNodeWithTag("temp_mail_list")
            .performScrollToNode(hasTestTag("temp_mail_check_inbox"))
        composeRule.onNodeWithTag("temp_mail_copy_address").assertIsDisplayed()
        composeRule.onNodeWithText("daniel.carter42@mail.tm").assertIsDisplayed()

        composeRule.onNodeWithTag("temp_mail_list")
            .performScrollToNode(hasText("ملء في المتصفح"))
        composeRule.onNodeWithText("ملء في المتصفح").performClick()
        assertEquals("654321", filledOtp)

        composeRule.onNodeWithTag("temp_mail_list")
            .performScrollToNode(hasText("تفعيل"))
        composeRule.onNodeWithText("تفعيل").performClick()
        assertEquals("https://service.test/verify?token=ok123", activatedUrl)
        assertFalse(openedInBrowser)
    }

    @Test
    fun mainNavigation_displaysTempMailTabWithMessageBadge() {
        var selected: ScreenTab? = null
        composeRule.setContent {
            MyApplicationTheme {
                MainNavigation(
                    selectedTab = ScreenTab.TASKS,
                    onTabSelected = { selected = it },
                    tempMailCount = 3
                )
            }
        }

        composeRule.onNodeWithTag("nav_tab_temp_mail").performScrollTo().performClick()
        assertEquals(ScreenTab.TEMP_MAIL, selected)
        composeRule.onNodeWithText("3").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_emailSourceModeSelector_updatesSettings() {
        var saved = AppSettings()
        assertEquals("pool", saved.emailSourceMode)

        composeRule.setContent {
            MyApplicationTheme {
                SettingsScreen(
                    currentSettings = saved,
                    onSaveSettings = { saved = it },
                    onTestCpa = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("email_source_temp_mail"))
        composeRule.onNodeWithTag("email_source_temp_mail").performClick()
        assertEquals("temp_mail", saved.emailSourceMode)

        composeRule.onNodeWithTag("email_source_random").performClick()
        assertEquals("random", saved.emailSourceMode)

        composeRule.onNodeWithTag("email_source_pool").performClick()
        assertEquals("pool", saved.emailSourceMode)
    }

    @Test
    fun smartScrollSeek_scansDownAndBackUpForRequiredFieldsAndButtons() {
        val js = AutomationScriptBuilder.buildSmartFormFillScript(
            identity = GeneratedIdentity(firstName = "Sara", lastName = "Ali", email = "sara.ali@mail.tm")
        )
        assertTrue(js.contains("function findNextUnfilledFieldInDom()"))
        assertTrue(js.contains("function findRequiredActionButtonInDom()"))
        assertTrue(js.contains("function smartScrollSeekTargets()"))
        assertTrue(js.contains("st.direction = 'up'"))
        assertTrue(js.contains("st.direction = 'down'"))

        val awareJs = AutomationScriptBuilder.buildAwareHumanSimulationScript()
        assertTrue(awareJs.contains("function locateRequiredTargetAfterScroll()"))
    }
}
