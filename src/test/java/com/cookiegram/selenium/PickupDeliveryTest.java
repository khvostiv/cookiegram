package com.cookiegram.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfEnvironmentVariable;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;

// Runs locally in Eclipse, but is skipped in GitHub Actions.
@DisabledIfEnvironmentVariable(named = "CI", matches = "true")
public class PickupDeliveryTest {

	static WebDriver browser;

	@BeforeAll
	static void setUpDriver() {

		browser = new ChromeDriver();
		browser.get("http://localhost:8080");

		JavascriptExecutor js = (JavascriptExecutor) browser;

		js.executeScript("sessionStorage.setItem('cookiegramIcing', 'Green');"
				+ "sessionStorage.setItem('cookiegramMessage', 'Enjoy!');"
				+ "sessionStorage.setItem('cookiegramQuantity', '2');");

		browser.get("http://localhost:8080/pickup-delivery");
	}

	@Test
	public void testPickupAndDelivery() {

		JavascriptExecutor js = (JavascriptExecutor) browser;

		WebElement pickupOption = browser.findElement(By.id("pickup-option"));
		WebElement deliveryOption = browser.findElement(By.id("delivery-option"));
		WebElement total = browser.findElement(By.id("pickup-delivery-total"));
		WebElement deliveryFeeRow = browser.findElement(By.id("delivery-fee-row"));

		// Select GTA Delivery
		js.executeScript("arguments[0].click();", deliveryOption);
		assertEquals("$59.98", total.getText());
		assertTrue(deliveryFeeRow.isDisplayed());

		// Change to Pickup
		js.executeScript("arguments[0].click();", pickupOption);
		assertEquals("$49.98", total.getText());
		assertFalse(deliveryFeeRow.isDisplayed());

		// Change back to Delivery
		js.executeScript("arguments[0].click();", deliveryOption);
		assertEquals("$59.98", total.getText());
		assertTrue(deliveryFeeRow.isDisplayed());
	}

	@AfterAll
	static void stopDriver() {
		if (browser != null) {
			browser.quit();
		}
	}
}