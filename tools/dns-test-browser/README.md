# DNS test browser

The Android TV emulator images have no web browser, so there's no easy way to make the TV look up
ad and tracker domains. This module is a very small WebView browser for exactly that.

1. Connect ControlD Companion on the emulator.
2. In Android Studio pick the **dns-test-browser** run configuration and run it.
3. It opens an ad-block test page (adblock-tester.com) (shortcuts: ad block test, a news site with ads, Wikipedia).
4. Back in ControlD Companion, open ⚙ → **Recent DNS activity**: ad and tracker domains show as **Blocked**.

Use the D-pad to move between the address bar, the shortcuts and the page. Back goes back a page.

It isn't part of the app, isn't released, and needs no permissions other than internet.
