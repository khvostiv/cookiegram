package com.cookiegram.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

		JavascriptExecutor js = (JavascriptExecutor) browser;

		js.executeScript("sessionStorage.setItem('cookiegramIcing', 'Blue');"
				+ "sessionStorage.setItem('cookiegramMessage', 'Test Order');"
				+ "sessionStorage.setItem('cookiegramQuantity', '1');");

		browser.get("http://localhost:8080/pickup-delivery");
	}

	@Test
	public void testOrderDateSelection() {

		JavascriptExecutor js = (JavascriptExecutor) browser;

		WebElement pickupOption = browser.findElement(By.id("pickup-option"));
		WebElement dateInput = browser.findElement(By.id("required-date"));
		WebElement continueButton = browser.findElement(By.cssSelector(".pickup-delivery-continue-button"));

		// Select Pickup
		js.executeScript("arguments[0].click();", pickupOption);

		
		// Verify date is required
		js.executeScript("arguments[0].click();", continueButton);
		WebElement dateError = browser.findElement(By.id("date-error"));
		assertTrue(dateError.isDisplayed());

		// Select a future date
		String futureDate = LocalDate.now().plusDays(7).toString();

		js.executeScript("arguments[0].value = arguments[1];"
				+ "arguments[0].dispatchEvent(new Event('change', {bubbles:true}));", dateInput, futureDate);

		WebElement timeDropdown = browser.findElement(By.id("required-time"));
		Select timeSelect = new Select(timeDropdown);
		timeSelect.selectByIndex(1);
		
		// Continue with selected date
		js.executeScript("arguments[0].click();", continueButton);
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