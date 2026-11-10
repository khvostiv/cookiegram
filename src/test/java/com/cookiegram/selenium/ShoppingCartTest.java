package com.cookiegram.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
public class ShoppingCartTest {

	static WebDriver browser;

	@BeforeAll
	static void setUpDriver() {

		browser = new ChromeDriver();
		browser.get("http://localhost:8080");

		JavascriptExecutor js = (JavascriptExecutor) browser;

		js.executeScript("sessionStorage.setItem('cookiegramIcing', 'Pink');"
				+ "sessionStorage.setItem('cookiegramMessage', 'Happy Birthday!');"
				+ "sessionStorage.setItem('cookiegramQuantity', '2');"
				+ "sessionStorage.setItem('cookiegramOccasion', 'Birthday');");

		browser.get("http://localhost:8080/cart");
	}

	@Test
	public void testShoppingCartManagement() {

		JavascriptExecutor js = (JavascriptExecutor) browser;

		WebElement quantity = browser.findElement(By.id("cart-quantity"));
		WebElement increaseButton = browser.findElement(By.id("cart-increase"));
		WebElement decreaseButton = browser.findElement(By.id("cart-decrease"));
		WebElement total = browser.findElement(By.id("cart-total"));

		// Verify initial cart
		assertEquals("2", quantity.getAttribute("value"));
		assertEquals("$49.98", total.getText());

		// Increase quantity
		js.executeScript("arguments[0].click();", increaseButton);
		assertEquals("3", quantity.getAttribute("value"));
		assertEquals("$74.97", total.getText());

		// Decrease quantity
		js.executeScript("arguments[0].click();", decreaseButton);
		assertEquals("2", quantity.getAttribute("value"));
		assertEquals("$49.98", total.getText());

		// Remove item
		WebElement removeButton = browser.findElement(By.id("remove-cart-item"));
		js.executeScript("arguments[0].click();", removeButton);

		WebElement emptyCart = browser.findElement(By.id("cart-empty-state"));

		assertTrue(emptyCart.isDisplayed());
		assertEquals("$0.00", browser.findElement(By.id("cart-total")).getText());
		assertEquals("0", browser.findElement(By.id("header-cart-count")).getText());
	}

	@AfterAll
	static void stopDriver() {
		if (browser != null) {
			browser.quit();
		}
	}
}