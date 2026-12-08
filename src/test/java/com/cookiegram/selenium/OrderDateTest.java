package com.cookiegram.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.openqa.selenium.support.ui.ExpectedConditions;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.support.ui.Select;

// Runs locally in Eclipse, but is skipped in GitHub Actions.
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
public class OrderDateTest {

	static WebDriver browser;

	@BeforeAll
	static void setUpDriver() {

		browser = new ChromeDriver();
		browser.get("http://localhost:8080");

        var product = LocalBrowserSupport.product(browser);
        LocalBrowserSupport.seed(browser, product, "Blue", "Test Order", 1);

		browser.get("http://localhost:8080/pickup-delivery");
	}

	@Test
	public void testOrderDateSelection() {

		JavascriptExecutor js = (JavascriptExecutor) browser;

		WebElement pickupOption = browser.findElement(By.id("pickup-option"));
		WebElement dateInput = browser.findElement(By.id("required-date"));
		WebElement continueButton = browser.findElement(By.cssSelector(".pickup-delivery-continue-button"));

		// Select Pickup
		LocalBrowserSupport.click(browser, By.id("pickup-option"));
        LocalBrowserSupport.waitFor(browser).until(ExpectedConditions.elementToBeClickable(By.id("required-date")));

		
		// Verify date is required
		assertFalse(continueButton.isEnabled());

		// Select a future date
		String futureDate = LocalBrowserSupport.futureWeekday();

		js.executeScript("arguments[0].value = arguments[1];"
				+ "arguments[0].dispatchEvent(new Event('change', {bubbles:true}));", dateInput, futureDate);

		LocalBrowserSupport.waitFor(browser).until(d -> {
            var dropdown = d.findElement(By.id("required-time"));
            return dropdown.isEnabled() && new Select(dropdown).getOptions().size() > 1;
        });
        new Select(browser.findElement(By.id("required-time"))).selectByIndex(1);
		
		// Continue with selected date
		LocalBrowserSupport.click(browser, By.cssSelector(".pickup-delivery-continue-button"));
        LocalBrowserSupport.waitFor(browser).until(ExpectedConditions.urlContains("/customer-information"));
		String savedDate = (String) js.executeScript("return sessionStorage.getItem('cookiegramRequiredDate');");
		assertEquals(futureDate, savedDate);
		assertTrue(browser.getCurrentUrl().contains("/customer-information"));
	}

	@AfterAll
	static void stopDriver() {
		if (browser != null) {
			browser.quit();
		}
	}
}