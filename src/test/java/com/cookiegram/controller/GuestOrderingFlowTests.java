package com.cookiegram.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.Duration;
import java.time.LocalDate;
import com.cookiegram.TestFixtures;
import com.cookiegram.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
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
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.datasource.url=jdbc:h2:mem:seleniumdb;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop" })
class GuestOrderingFlowTests {

	@LocalServerPort
	private int port;
    @Autowired private ProductRepository productRepository;
	private WebDriver driver;
	private WebDriverWait wait;
	private String baseUrl;

	@BeforeEach
	void setUp() {
		ChromeOptions options = new ChromeOptions();

		// GitHub Actions requires Chrome to run without a visible browser.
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

	@Test
	@DisplayName("Cookie Personalization - icing, message and quantity should be saved")
	void cookiePersonalizationShouldWork() {
		open("/cookie-details");

		wait.until(ExpectedConditions.elementToBeClickable(By.id("increase-quantity")));
		// Personalize cookie
		jsClick(By.cssSelector("input[name='icingColor'][value='Blue']"));

		WebElement message = driver.findElement(By.id("cookie-message"));
		message.clear();
		message.sendKeys("Congratulations!");

		jsClick(By.id("increase-quantity"));
		jsClick(By.id("increase-quantity"));
		wait.until(ExpectedConditions.attributeToBe(By.id("cookie-quantity"), "value", "3"));

		// Verify personalization
		assertEquals("3", driver.findElement(By.id("cookie-quantity")).getAttribute("value"));
		assertEquals("Congratulations!", driver.findElement(By.id("cookie-preview-message")).getText());
		assertEquals("$74.97", driver.findElement(By.id("cookie-total-price")).getText());

		// Add cookie to cart and verify saved choices
		jsClick(By.cssSelector("button.details-add-cart-button"));
		wait.until(ExpectedConditions.urlContains("/cart"));
        wait.until(ExpectedConditions.textToBe(By.id("cart-icing"), "Blue"));

		assertEquals("Blue", driver.findElement(By.id("cart-icing")).getText());
		assertEquals("Congratulations!", driver.findElement(By.id("cart-message")).getText());
		assertEquals("3", driver.findElement(By.id("cart-quantity")).getAttribute("value"));
	}

	@Test
	@DisplayName("Shopping Cart - quantity, total and remove should work")
	void shoppingCartShouldManageItems() {
		seedCart("Pink", "Happy Birthday!", 2);
		open("/cart");

		wait.until(ExpectedConditions.textToBe(By.id("cart-total"), "$49.98"));
		// Verify initial cart
		assertEquals("2", driver.findElement(By.id("cart-quantity")).getAttribute("value"));
		assertEquals("$49.98", driver.findElement(By.id("cart-total")).getText());

		// Increase quantity
		jsClick(By.id("cart-increase"));
		wait.until(ExpectedConditions.attributeToBe(By.id("cart-quantity"), "value", "3"));

		assertEquals("$74.97", driver.findElement(By.id("cart-total")).getText());

		// Decrease quantity
		jsClick(By.id("cart-decrease"));
		wait.until(ExpectedConditions.attributeToBe(By.id("cart-quantity"), "value", "2"));
		assertEquals("$49.98", driver.findElement(By.id("cart-total")).getText());

		// Remove item and verify empty cart
		jsClick(By.id("remove-cart-item"));
		wait.until(driver -> driver.findElement(By.id("cart-empty-state")).isDisplayed());

		assertTrue(driver.findElement(By.id("cart-empty-state")).isDisplayed());
		assertFalse(driver.findElement(By.id("cart-item-card")).isDisplayed());
		assertEquals("0", driver.findElement(By.id("header-cart-count")).getText());
		assertEquals("$0.00", driver.findElement(By.id("cart-total")).getText());
		assertEquals("true", driver.findElement(By.id("checkout-button")).getAttribute("aria-disabled"));
	}
	
	private void setTime() {
		
        wait.until(driver -> {
            WebElement dropdown = driver.findElement(By.id("required-time"));
            return dropdown.isEnabled() && new Select(dropdown).getOptions().size() > 1;
        });
        new Select(driver.findElement(By.id("required-time"))).selectByIndex(1);
	}

	@Test
	@DisplayName("Order Date - date should be required and saved")
	void orderDateShouldBeRequiredAndSaved() {
		seedCart("Blue", "Test Date", 1);
		open("/pickup-delivery");

		// The current UI disables Continue until a valid date and time are selected.
        wait.until(d -> d.findElement(By.id("pickup-option")).isEnabled());
		jsClick(By.id("pickup-option"));
        wait.until(ExpectedConditions.elementToBeClickable(By.id("required-date")));
		assertFalse(driver.findElement(By.cssSelector("button.pickup-delivery-continue-button")).isEnabled());
		assertTrue(driver.getCurrentUrl().contains("/pickup-delivery"));

		// Select future date and continue
		String futureDate = TestFixtures.futureDate().toString();

		setDate(futureDate);
		setTime();
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("button.pickup-delivery-continue-button")));
		jsClick(By.cssSelector("button.pickup-delivery-continue-button"));
		
		
		wait.until(ExpectedConditions.urlContains("/customer-information"));
		assertEquals(futureDate, getSessionValue("cookiegramRequiredDate"));
	}

	@Test
	@DisplayName("Pickup and Delivery - delivery fee and total should update")
	void pickupAndDeliveryShouldUpdateTotal() {
		seedCart("Green", "Enjoy!", 2);
		open("/pickup-delivery");

		// Verify delivery fee
        wait.until(d -> d.findElement(By.id("delivery-option")).isEnabled());
		jsClick(By.id("delivery-option"));
		wait.until(ExpectedConditions.textToBe(By.id("pickup-delivery-total"), "$59.98"));

		assertEquals("$59.98", driver.findElement(By.id("pickup-delivery-total")).getText());
		assertTrue(driver.findElement(By.id("delivery-fee-row")).isDisplayed());

		// Verify pickup removes delivery fee
		jsClick(By.id("pickup-option"));
		wait.until(ExpectedConditions.textToBe(By.id("pickup-delivery-total"), "$49.98"));

		assertEquals("$49.98", driver.findElement(By.id("pickup-delivery-total")).getText());
		assertFalse(driver.findElement(By.id("delivery-fee-row")).isDisplayed());

		// Select delivery again and continue
		jsClick(By.id("delivery-option"));

		String futureDate = TestFixtures.futureDate().toString();

		setDate(futureDate);
		setTime();
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("button.pickup-delivery-continue-button")));
		jsClick(By.cssSelector("button.pickup-delivery-continue-button"));
		wait.until(ExpectedConditions.urlContains("/customer-information"));
		assertEquals("GTA Delivery", getSessionValue("cookiegramOrderMethod"));
		assertEquals("10.00", getSessionValue("cookiegramDeliveryFee"));
		assertEquals("59.98", getSessionValue("cookiegramOrderTotal"));
	}

	private void open(String path) {
		driver.get(baseUrl + path);
		wait.until(
				driver -> "complete".equals(((JavascriptExecutor) driver).executeScript("return document.readyState")));
	}

	// JavaScript click avoids intercepted clicks on styled page elements.
	private void jsClick(By locator) {
		WebElement element = wait.until(ExpectedConditions.presenceOfElementLocated(locator));
		((JavascriptExecutor) driver).executeScript("arguments[0].click();", element);
	}

	private void seedCart(String icing, String message, int quantity) {
		open("/");

		JavascriptExecutor js = (JavascriptExecutor) driver;
		js.executeScript(
				"sessionStorage.clear();" + "sessionStorage.setItem('cookiegramIcing', arguments[0]);"
						+ "sessionStorage.setItem('cookiegramMessage', arguments[1]);"
						+ "sessionStorage.setItem('cookiegramQuantity', arguments[2]);"
						+ "sessionStorage.setItem('cookiegramOccasion', 'General');"
                        + "sessionStorage.setItem('cookiegramProductId', arguments[3]);",
				icing, message, String.valueOf(quantity),
                productRepository.findByNameIgnoreCase("Chocolate Chip Cookie Pizza").orElseThrow().getId().toString());
	}

	private void setDate(String date) {
		WebElement dateInput = driver.findElement(By.id("required-date"));

		((JavascriptExecutor) driver).executeScript("arguments[0].value = arguments[1];" + "arguments[0].dispatchEvent("
				+ "new Event('change', {bubbles:true}));", dateInput, date);
	}

	private String getSessionValue(String key) {
		Object result = ((JavascriptExecutor) driver).executeScript("return sessionStorage.getItem(arguments[0]);",
				key);
		return result == null ? null : result.toString();
	}
}