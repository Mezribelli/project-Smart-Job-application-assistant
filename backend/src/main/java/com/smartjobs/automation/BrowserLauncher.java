package com.smartjobs.automation;

import org.openqa.selenium.WebDriver;

/** Starts a real browser for form filling. */
public interface BrowserLauncher {

    /** @throws BrowserUnavailableException when no browser or driver can be started, with the reason */
    WebDriver launch();

    class BrowserUnavailableException extends RuntimeException {
        public BrowserUnavailableException(String message) {
            super(message);
        }
    }
}
