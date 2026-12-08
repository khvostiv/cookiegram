package com.cookiegram.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
public class ShoppingCartTest {

	static WebDriver browser;
    static BigDecimal unitPrice;

	@BeforeAll
	static void setUpDriver() {

		browser = new ChromeDriver();
		browser.get("http://localhost:8080");

        var product = LocalBrowserSupport.product(browser);
        unitPrice = LocalBrowserSupport.price(product);
        LocalBrowserSupport.seed(browser, product, "Pink", "Happy Birthday!", 2);

		browser.get("http://localhost:8080/cart");
	}

	@Test
	public void testShoppingCartManagement() {

		JavascriptExecutor js = (JavascriptExecutor) browser;

		WebElement quantity = browser.findElement(By.id("cart-quantity"));
		WebElement increaseButton = browser.findElement(By.id("cart-increase"));
		WebElement decreaseButton = browser.findElement(By.id("cart-decrease"));
		WebElement total = browser.findElement(By.id("cart-total"));

		LocalBrowserSupport.total(browser, By.id("cart-total"), LocalBrowserSupport.money(unitPrice.multiply(BigDecimal.valueOf(2))));
		// Verify initial cart
		assertEquals("2", quantity.getAttribute("value"));
		LocalBrowserSupport.total(browser, By.id("cart-total"), LocalBrowserSupport.money(unitPrice.multiply(BigDecimal.valueOf(2))));

		// Increase quantity
		LocalBrowserSupport.click(browser, By.id("cart-increase"));
        LocalBrowserSupport.waitFor(browser).until(ExpectedConditions.attributeToBe(By.id("cart-quantity"), "value", "3"));
		assertEquals("3", quantity.getAttribute("value"));
		LocalBrowserSupport.total(browser, By.id("cart-total"), LocalBrowserSupport.money(unitPrice.multiply(BigDecimal.valueOf(3))));

		// Decrease quantity
		LocalBrowserSupport.click(browser, By.id("cart-decrease"));
        LocalBrowserSupport.waitFor(browser).until(ExpectedConditions.attributeToBe(By.id("cart-quantity"), "value", "2"));
		assertEquals("2", quantity.getAttribute("value"));
		LocalBrowserSupport.total(browser, By.id("cart-total"), LocalBrowserSupport.money(unitPrice.multiply(BigDecimal.valueOf(2))));

		// Remove item
		WebElement removeButton = browser.findElement(By.id("remove-cart-item"));
		js.executeScript("arguments[0].click();", removeButton);

		WebElement emptyCart = browser.findElement(By.id("cart-empty-state"));

		LocalBrowserSupport.waitFor(browser).until(ExpectedConditions.visibilityOf(emptyCart));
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