package com.cookiegram.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.math.BigDecimal;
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
    static String pickupTotal;
    static String deliveryTotal;

	@BeforeAll
	static void setUpDriver() {

		browser = new ChromeDriver();
		browser.get("http://localhost:8080");

        var product = LocalBrowserSupport.product(browser);
        BigDecimal subtotal = LocalBrowserSupport.price(product).multiply(BigDecimal.valueOf(2));
        pickupTotal = LocalBrowserSupport.money(subtotal);
        deliveryTotal = LocalBrowserSupport.money(subtotal.add(LocalBrowserSupport.deliveryFee(browser)));
        LocalBrowserSupport.seed(browser, product, "Green", "Enjoy!", 2);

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
		LocalBrowserSupport.click(browser, By.id("delivery-option"));
		LocalBrowserSupport.total(browser, By.id("pickup-delivery-total"), deliveryTotal);
		assertTrue(deliveryFeeRow.isDisplayed());

		// Change to Pickup
		LocalBrowserSupport.click(browser, By.id("pickup-option"));
		LocalBrowserSupport.total(browser, By.id("pickup-delivery-total"), pickupTotal);
		assertFalse(deliveryFeeRow.isDisplayed());

		// Change back to Delivery
		LocalBrowserSupport.click(browser, By.id("delivery-option"));
		LocalBrowserSupport.total(browser, By.id("pickup-delivery-total"), deliveryTotal);
		assertTrue(deliveryFeeRow.isDisplayed());
	}

	@AfterAll
	static void stopDriver() {
		if (browser != null) {
			browser.quit();
		}
	}
}