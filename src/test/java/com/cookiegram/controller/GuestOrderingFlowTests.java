package com.cookiegram.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;

import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.datasource.url=jdbc:h2:mem:seleniumdb;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop" })
class GuestOrderingFlowTests {

	@LocalServerPort
	private int port;

	private WebDriver driver;
	private WebDriverWait wait;
	private String baseUrl;

	@BeforeEach
	void setUp() {

		ChromeOptions options = new ChromeOptions();

		// GitHub Actions runs Selenium without opening a visible browser.
		if ("true".equalsIgnoreCase(System.getenv("CI"))) {

			options.addArguments("--headless=new");
			options.addArguments("--no-sandbox");
			options.addArguments("--disable-dev-shm-usage");
		}

		options.addArguments("--window-size=1920,1080");

		driver = new ChromeDriver(options);

		wait = new WebDriverWait(driver, Duration.ofSeconds(10));

		baseUrl = "http://localhost:" + port;

		open("/");

		((JavascriptExecutor) driver).executeScript("sessionStorage.clear();");
	}

	@AfterEach
	void tearDown() {

		if (driver != null) {
			driver.quit();
		}
	}

	// =====================================================
	// 1. COOKIE PERSONALIZATION
	// =====================================================

	@Test
	@DisplayName("Cookie Personalization - icing, message and quantity should be saved")
	void cookiePersonalizationShouldWork() {

		open("/cookie-details");

		// Select BLUE icing
		jsClick(By.cssSelector("input[name='icingColor'][value='Blue']"));

		// Enter personalized message
		WebElement message = driver.findElement(By.id("cookie-message"));

		message.clear();

		message.sendKeys("Congratulations!");

		// Increase quantity from 1 to 3
		driver.findElement(By.id("increase-quantity")).click();

		driver.findElement(By.id("increase-quantity")).click();

		wait.until(ExpectedConditions.attributeToBe(By.id("cookie-quantity"), "value", "3"));

		// Verify personalization page
		assertEquals("3", driver.findElement(By.id("cookie-quantity")).getAttribute("value"));

		assertEquals("Congratulations!", driver.findElement(By.id("cookie-preview-message")).getText());

		assertEquals("$74.97", driver.findElement(By.id("cookie-total-price")).getText());

		// Add personalized cookie to cart
		driver.findElement(By.cssSelector("button.details-add-cart-button")).click();

		wait.until(ExpectedConditions.urlContains("/cart"));

		// Verify personalization reached the cart
		assertEquals("Blue", driver.findElement(By.id("cart-icing")).getText());

		assertEquals("Congratulations!", driver.findElement(By.id("cart-message")).getText());

		assertEquals("3", driver.findElement(By.id("cart-quantity")).getAttribute("value"));
	}

	// =====================================================
	// 2. SHOPPING CART MANAGEMENT
	// =====================================================

	@Test
	@DisplayName("Shopping Cart - quantity, total and remove should work")
	void shoppingCartShouldManageItems() {

		seedCart("Pink", "Happy Birthday!", 2);

		open("/cart");

		// Starting quantity = 2
		assertEquals("2", driver.findElement(By.id("cart-quantity")).getAttribute("value"));

		assertEquals("$49.98", driver.findElement(By.id("cart-total")).getText());

		// Increase quantity to 3
		driver.findElement(By.id("cart-increase")).click();

		wait.until(ExpectedConditions.attributeToBe(By.id("cart-quantity"), "value", "3"));

		assertEquals("$74.97", driver.findElement(By.id("cart-total")).getText());

		// Decrease quantity back to 2
		driver.findElement(By.id("cart-decrease")).click();

		wait.until(ExpectedConditions.attributeToBe(By.id("cart-quantity"), "value", "2"));

		assertEquals("$49.98", driver.findElement(By.id("cart-total")).getText());

		// Remove item
		driver.findElement(By.id("remove-cart-item")).click();

		wait.until(driver -> driver.findElement(By.id("cart-empty-state")).isDisplayed());

		assertTrue(driver.findElement(By.id("cart-empty-state")).isDisplayed());

		assertFalse(driver.findElement(By.id("cart-item-card")).isDisplayed());

		assertEquals("0", driver.findElement(By.id("header-cart-count")).getText());

		assertEquals("$0.00", driver.findElement(By.id("cart-total")).getText());

		assertEquals("true", driver.findElement(By.id("checkout-button")).getAttribute("aria-disabled"));
	}

	// =====================================================
	// 3. ORDER DATE SELECTION
	// =====================================================

	@Test
	@DisplayName("Order Date - date should be required and saved")
	void orderDateShouldBeRequiredAndSaved() {

		seedCart("Blue", "Test Date", 1);

		open("/pickup-delivery");

		// Select Pickup
		jsClick(By.id("pickup-option"));

		// Try to continue WITHOUT selecting date
		driver.findElement(By.cssSelector("button.pickup-delivery-continue-button")).click();

		wait.until(driver -> driver.findElement(By.id("date-error")).isDisplayed());

		// Error should appear
		assertTrue(driver.findElement(By.id("date-error")).isDisplayed());

		// Should still be on Pickup / Delivery page
		assertTrue(driver.getCurrentUrl().contains("/pickup-delivery"));

		// Select a future date
		String futureDate = LocalDate.now().plusDays(7).toString();

		setDate(futureDate);

		// Continue again
		driver.findElement(By.cssSelector("button.pickup-delivery-continue-button")).click();

		wait.until(ExpectedConditions.urlContains("/customer-information"));

		// Verify selected date was stored
		assertEquals(futureDate, getSessionValue("cookiegramRequiredDate"));
	}

	// =====================================================
	// 4. PICKUP / DELIVERY
	// =====================================================

	@Test
	@DisplayName("Pickup and Delivery - delivery fee and total should update")
	void pickupAndDeliveryShouldUpdateTotal() {

		seedCart("Green", "Enjoy!", 2);

		open("/pickup-delivery");

		// Product subtotal:
		// $24.99 x 2 = $49.98

		// Select GTA Delivery
		jsClick(By.id("delivery-option"));

		wait.until(ExpectedConditions.textToBe(By.id("pickup-delivery-total"), "$59.98"));

		// Delivery should add $10
		assertEquals("$59.98", driver.findElement(By.id("pickup-delivery-total")).getText());

		assertTrue(driver.findElement(By.id("delivery-fee-row")).isDisplayed());

		// Change to Pickup
		jsClick(By.id("pickup-option"));

		wait.until(ExpectedConditions.textToBe(By.id("pickup-delivery-total"), "$49.98"));

		// Pickup should remove delivery fee
		assertEquals("$49.98", driver.findElement(By.id("pickup-delivery-total")).getText());

		assertFalse(driver.findElement(By.id("delivery-fee-row")).isDisplayed());

		// Select Delivery again and submit
		jsClick(By.id("delivery-option"));

		String futureDate = LocalDate.now().plusDays(7).toString();

		setDate(futureDate);

		driver.findElement(By.cssSelector("button.pickup-delivery-continue-button")).click();

		wait.until(ExpectedConditions.urlContains("/customer-information"));

		// Verify Delivery information was stored
		assertEquals("GTA Delivery", getSessionValue("cookiegramOrderMethod"));

		assertEquals("10.00", getSessionValue("cookiegramDeliveryFee"));

		assertEquals("$59.98".replace("$", ""), getSessionValue("cookiegramOrderTotal"));
	}

	// =====================================================
	// HELPERS
	// =====================================================

	private void open(String path) {

		driver.get(baseUrl + path);

		wait.until(
				driver -> "complete".equals(((JavascriptExecutor) driver).executeScript("return document.readyState")));
	}

	private void jsClick(By locator) {

		WebElement element = wait.until(ExpectedConditions.presenceOfElementLocated(locator));

		((JavascriptExecutor) driver).executeScript("arguments[0].click();", element);
	}

	private void seedCart(String icing, String message, int quantity) {

		open("/");

		JavascriptExecutor js = (JavascriptExecutor) driver;

		js.executeScript("sessionStorage.clear();" +

				"sessionStorage.setItem(" + "'cookiegramIcing', arguments[0]);" +

				"sessionStorage.setItem(" + "'cookiegramMessage', arguments[1]);" +

				"sessionStorage.setItem(" + "'cookiegramQuantity', arguments[2]);" +

				"sessionStorage.setItem(" + "'cookiegramOccasion', 'General');",

				icing, message, String.valueOf(quantity));
	}

	private void setDate(String date) {

		WebElement dateInput = driver.findElement(By.id("required-date"));

		((JavascriptExecutor) driver).executeScript(
				"arguments[0].value = arguments[1];" + "arguments[0].dispatchEvent("
						+ "new Event('change', {bubbles:true}));",

				dateInput, date);
	}

	private String getSessionValue(String key) {

		Object result = ((JavascriptExecutor) driver).executeScript("return sessionStorage.getItem(arguments[0]);",
				key);

		return result == null ? null : result.toString();
	}
}