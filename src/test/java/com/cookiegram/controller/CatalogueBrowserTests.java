package com.cookiegram.controller;

import com.cookiegram.model.Product;
import com.cookiegram.repository.ProductRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.openqa.selenium.support.ui.ExpectedConditions;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:cataloguebrowser;DB_CLOSE_DELAY=-1",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class CatalogueBrowserTests {
    @LocalServerPort private int port;
    @Autowired private ProductRepository products;
    private WebDriver browser;

    private Product product(String name, String price, boolean available) {
        Product p = new Product(null, name, "Regression fixture", new BigDecimal(price), available);
        p.setCategory("Cookie");
        return p;
    }

    @AfterEach
    void closeBrowser() {
        if (browser != null) browser.quit();
    }

    @Test
    void customerCanSearchFilterByOccasionAndAvailabilityAndSortByPrice() {
        var fixtures = products.saveAllAndFlush(List.of(
                product("Regression Birthday A", "15.00", true),
                product("Regression Birthday B", "30.00", true),
                product("Regression Birthday C", "10.00", false),
                product("Regression Wedding D", "25.00", true)));
        try {
            ChromeOptions options = new ChromeOptions();
            if ("true".equalsIgnoreCase(System.getenv("CI"))) {
                options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage");
            }
            options.addArguments("--window-size=1920,1080");
            browser = new ChromeDriver(options);
            WebDriverWait wait = new WebDriverWait(browser, Duration.ofSeconds(20));
            browser.get("http://localhost:" + port + "/products");
            wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector("#productGrid article")));
            browser.findElement(By.id("search")).sendKeys("Regression");
            wait.until(ExpectedConditions.textToBe(By.id("resultCount"), "4 products found"));
            new Select(browser.findElement(By.id("occasion"))).selectByVisibleText("Birthday");
            wait.until(ExpectedConditions.textToBe(By.id("resultCount"), "3 products found"));
            new Select(browser.findElement(By.id("availability"))).selectByValue("true");
            wait.until(ExpectedConditions.textToBe(By.id("resultCount"), "2 products found"));
            new Select(browser.findElement(By.id("sort"))).selectByValue("high");
            assertEquals(List.of("Regression Birthday B", "Regression Birthday A"),
                    browser.findElements(By.cssSelector("#productGrid article h2")).stream().map(e -> e.getText()).toList());
            browser.findElement(By.id("search")).clear();
            browser.findElement(By.id("search")).sendKeys("No matching regression cookie");
            wait.until(ExpectedConditions.textToBe(By.id("resultCount"), "0 products found"));
            assertTrue(browser.findElement(By.id("productGrid")).getText().contains("No matching cookies"));
        } finally {
            products.deleteAll(fixtures);
        }
    }
}
