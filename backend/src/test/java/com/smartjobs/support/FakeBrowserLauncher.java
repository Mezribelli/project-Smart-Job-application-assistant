package com.smartjobs.support;

import com.smartjobs.automation.BrowserLauncher;
import com.smartjobs.automation.SeleniumManagerBrowserLauncher;
import org.openqa.selenium.WebDriver;

/**
 * No browser by default, so automation tests never open one by accident. {@link #useRealBrowser()}
 * switches to a real headless browser for tests that drive a local test page.
 */
public class FakeBrowserLauncher implements BrowserLauncher {

    private BrowserLauncher delegate;

    public void useRealBrowser() {
        delegate = new SeleniumManagerBrowserLauncher("auto", true);
    }

    public void reset() {
        delegate = null;
    }

    @Override
    public WebDriver launch() {
        if (delegate == null) {
            throw new BrowserUnavailableException("No browser could be started (test: browser disabled)");
        }
        return delegate.launch();
    }
}
