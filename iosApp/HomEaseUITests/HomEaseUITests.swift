import XCTest

final class HomEaseUITests: XCTestCase {
    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    func testGuestBrowsingVisitPlanAndTabsFlow() throws {
        let app = XCUIApplication()
        app.launchArguments = ["-ApplePersistenceIgnoreState", "YES", "-UITestResetOnboarding"]
        app.launch()

        // 1. Language Selection -> Continue
        let continueBtn = app.buttons["Continue"]
        XCTAssertTrue(continueBtn.waitForExistence(timeout: 10), "Language selection should appear after splash")
        saveScreenshot(app, name: "ui_01_language")
        continueBtn.tap()

        // 2. Role Selection -> Continue
        XCTAssertTrue(app.staticTexts["How do you want to use HomEase?"].waitForExistence(timeout: 5))
        saveScreenshot(app, name: "ui_02_role")
        app.buttons["Continue"].tap()

        // 3. Auth Choice -> Browse services as Guest
        let guestBtn = app.buttons["Browse services as Guest"]
        XCTAssertTrue(guestBtn.waitForExistence(timeout: 5))
        saveScreenshot(app, name: "ui_03_auth_choice")
        guestBtn.tap()

        // 4. Customer Home (Guest Mode)
        let composer = app.textViews["home_composer_input"].exists
            ? app.textViews["home_composer_input"]
            : app.textFields["home_composer_input"]
        _ = composer.waitForExistence(timeout: 6)
        saveScreenshot(app, name: "ui_04_customer_home")
        XCTAssertTrue(app.staticTexts["What needs care at home?"].waitForExistence(timeout: 6))

        // 5. Enter natural-language Roman Urdu request -> Visit Plan
        if composer.waitForExistence(timeout: 3) {
            composer.tap()
            composer.typeText("Bedroom ka AC thanda nahi kar raha, Rs 1800")
            app.buttons["home_composer_send"].tap()
        } else {
            // Fallback tap on vertical shortcut
            app.buttons.matching(NSPredicate(format: "label CONTAINS 'AC'")).firstMatch.tap()
        }

        // Monitor system Location permission alert on physical device / simulator
        let monitor = addUIInterruptionMonitor(withDescription: "Location Permission") { alert in
            for label in ["Allow While Using App", "Allow Once", "Allow"] {
                let btn = alert.buttons[label]
                if btn.exists {
                    btn.tap()
                    return true
                }
            }
            return false
        }

        XCTAssertTrue(app.staticTexts["Here’s the plan."].waitForExistence(timeout: 8))
        saveScreenshot(app, name: "ui_05_visit_plan")

        let locBtn = app.buttons["visit_plan_location_btn"]
        if locBtn.waitForExistence(timeout: 3) {
            locBtn.tap()
            let gpsBtn = app.buttons["gps_locate_btn"]
            XCTAssertTrue(gpsBtn.waitForExistence(timeout: 5), "Location Picker GPS button should appear")
            gpsBtn.tap()
            // Trigger interruption monitor if system dialog appears, then allow time for GPS + Geoapify fix
            _ = app.navigationBars.firstMatch.waitForExistence(timeout: 2)
            app.tap()
            sleep(4)
            saveScreenshot(app, name: "ui_05b_gps_picker")
            let cancelBtn = app.buttons["Cancel"]
            if cancelBtn.exists {
                cancelBtn.tap()
            }
        }
        removeUIInterruptionMonitor(monitor)

        app.buttons["Close"].tap()

        // 6. Activity Tab
        app.tabBars.buttons["Activity"].tap()
        XCTAssertTrue(app.staticTexts["No active requests"].waitForExistence(timeout: 5))
        saveScreenshot(app, name: "ui_06_activity")

        // 7. My Home Tab
        app.tabBars.buttons["My Home"].tap()
        XCTAssertTrue(app.staticTexts["Your home log starts with your first completed visit"].waitForExistence(timeout: 5))
        saveScreenshot(app, name: "ui_07_my_home")

        // 8. Profile Tab + Urdu RTL toggle + Phone Entry gate
        app.tabBars.buttons["Profile"].tap()
        let langBtn = app.buttons.matching(NSPredicate(format: "label CONTAINS 'App Language'")).firstMatch
        XCTAssertTrue(langBtn.waitForExistence(timeout: 5))
        saveScreenshot(app, name: "ui_08_profile_en")

        langBtn.tap()
        XCTAssertTrue(app.staticTexts["پروفائل"].waitForExistence(timeout: 5))
        saveScreenshot(app, name: "ui_09_profile_ur_rtl")

        // Switch back to EN and tap Provider Mode -> WhatsApp Phone Entry
        app.buttons.matching(NSPredicate(format: "label CONTAINS 'زبان'")).firstMatch.tap()
        let providerModeBtn = app.buttons.matching(NSPredicate(format: "label CONTAINS 'Provider Mode'")).firstMatch
        XCTAssertTrue(providerModeBtn.waitForExistence(timeout: 5))
        providerModeBtn.tap()
        XCTAssertTrue(app.staticTexts["Enter your WhatsApp number"].waitForExistence(timeout: 5))
        saveScreenshot(app, name: "ui_10_phone_entry")

        // 9. P2 Auth resilience: OTP.com sends code cleanly OR hides infra jargon on failure, preserves number
        let phoneField = app.textFields["auth_phone_input"]
        if phoneField.waitForExistence(timeout: 3) {
            phoneField.tap()
            phoneField.typeText("3325973916")
            app.buttons["auth_send_code_btn"].tap()

            let verifyTitle = app.staticTexts["Verify your number"]
            let unavailableTitle = app.staticTexts["WhatsApp verification unavailable"]
            let offlineTitle = app.staticTexts["No internet connection"]
            let rateLimitTitle = app.staticTexts["Too many code requests"]

            let reachedVerify = verifyTitle.waitForExistence(timeout: 12)
            let gotFriendlyError = unavailableTitle.exists || offlineTitle.exists || rateLimitTitle.exists
            XCTAssertTrue(reachedVerify || gotFriendlyError, "Expected OTP verification screen or friendly localized error card")
            XCTAssertFalse(app.staticTexts.matching(NSPredicate(format: "label CONTAINS[c] 'hook' OR label CONTAINS[c] 'unexpected_failure'")).firstMatch.exists)
            if reachedVerify {
                XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label CONTAINS '+923325973916'")).firstMatch.exists)
                saveScreenshot(app, name: "ui_11_otp_verification")
            } else {
                XCTAssertTrue((phoneField.value as? String)?.contains("3325973916") == true, "Entered phone number must be preserved")
                saveScreenshot(app, name: "ui_11_auth_error_preserved")
            }
        }
    }

    private func saveScreenshot(_ app: XCUIApplication, name: String) {
        let attachment = XCTAttachment(screenshot: app.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
