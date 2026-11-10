package com.cookiegram.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;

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

		// Increase quantity from 1 to 3
		WebElement increaseButton = browser.findElement(By.id("increase-quantity"));

		js.executeScript("arguments[0].click();", increaseButton);

		js.executeScript("arguments[0].click();", increaseButton);

		// Check quantity
		WebElement quantity = browser.findElement(By.id("cookie-quantity"));

		assertEquals("3", quantity.getAttribute("value"));

		// Check total price
		WebElement total = browser.findElement(By.id("cookie-total-price"));

		assertEquals("$74.97", total.getText());

		// Add cookie to cart
		WebElement addToCart = browser.findElement(By.cssSelector(".details-add-cart-button"));

		js.executeScript("arguments[0].click();", addToCart);

		// Check icing in cart
		WebElement cartIcing = browser.findElement(By.id("cart-icing"));

		assertEquals("Blue", cartIcing.getText());

		// Check message in cart
		WebElement cartMessage = browser.findElement(By.id("cart-message"));

		assertEquals("Congratulations!", cartMessage.getText());

		// Check quantity in cart
		WebElement cartQuantity = browser.findElement(By.id("cart-quantity"));

		assertEquals("3", cartQuantity.getAttribute("value"));
	}

	@AfterAll
	static void stopDriver() {

		if (browser != null) {
			browser.quit();
		}
	}
}