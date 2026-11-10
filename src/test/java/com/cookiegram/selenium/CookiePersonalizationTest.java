package com.cookiegram.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
public class CookiePersonalizationTest {

	static WebDriver browser;

	@BeforeAll
	static void setUpDriver() {

		browser = new ChromeDriver();
		browser.get("http://localhost:8080/cookie-details");
	}

	@Test
	public void testCookiePersonalization() {

		JavascriptExecutor js = (JavascriptExecutor) browser;

		// Select Blue icing
		WebElement blueIcing = browser.findElement(By.cssSelector("input[name='icingColor'][value='Blue']"));
		js.executeScript("arguments[0].click();", blueIcing);

		// Change cookie message
		WebElement message = browser.findElement(By.id("cookie-message"));

		message.clear();
		message.sendKeys("Congratulations!");

		// Increase quantity
		WebElement increaseButton = browser.findElement(By.id("increase-quantity"));

		js.executeScript("arguments[0].click();", increaseButton);
		js.executeScript("arguments[0].click();", increaseButton);

		WebElement quantity = browser.findElement(By.id("cookie-quantity"));
		WebElement total = browser.findElement(By.id("cookie-total-price"));

		assertEquals("3", quantity.getAttribute("value"));
		assertEquals("$74.97", total.getText());

		// Add cookie to cart
		WebElement addToCart = browser.findElement(By.cssSelector(".details-add-cart-button"));

		js.executeScript("arguments[0].click();", addToCart);

		// Verify personalization in cart
		WebElement cartIcing = browser.findElement(By.id("cart-icing"));

		WebElement cartMessage = browser.findElement(By.id("cart-message"));

		WebElement cartQuantity = browser.findElement(By.id("cart-quantity"));

		assertEquals("Blue", cartIcing.getText());
		assertEquals("Congratulations!", cartMessage.getText());
		assertEquals("3", cartQuantity.getAttribute("value"));
	}

	@AfterAll
	static void stopDriver() {
		if (browser != null) {
			browser.quit();
		}
	}
}