package com.cookiegram.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.math.BigDecimal;
import org.openqa.selenium.support.ui.ExpectedConditions;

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
    static BigDecimal unitPrice;

	@BeforeAll
	static void setUpDriver() {

		browser = new ChromeDriver();
        browser.get("http://localhost:8080");
        var product = LocalBrowserSupport.product(browser);
        unitPrice = LocalBrowserSupport.price(product);
        browser.get("http://localhost:8080/cookie-details?productId=" + product.get("id"));
        LocalBrowserSupport.waitFor(browser).until(ExpectedConditions.elementToBeClickable(By.id("increase-quantity")));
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
		assertEquals(LocalBrowserSupport.money(unitPrice.multiply(BigDecimal.valueOf(3))), total.getText());

		// Add cookie to cart
		WebElement addToCart = browser.findElement(By.cssSelector(".details-add-cart-button"));

		js.executeScript("arguments[0].click();", addToCart);

		LocalBrowserSupport.waitFor(browser).until(ExpectedConditions.urlContains("/cart"));
        LocalBrowserSupport.waitFor(browser).until(ExpectedConditions.textToBe(By.id("cart-icing"), "Blue"));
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