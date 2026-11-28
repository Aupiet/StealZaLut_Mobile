package com.stealzalut.mobile.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.theme.StealZaLut_MobileTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainColorGradingScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun szlHeaderPillButton_displaysLabel() {
        composeTestRule.setContent {
            StealZaLut_MobileTheme {
                SzlHeaderPillButton(
                    label = "Export",
                    onClick = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Export").assertIsDisplayed()
    }
}
