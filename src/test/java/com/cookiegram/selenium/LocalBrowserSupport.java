package com.cookiegram.selenium;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import static org.junit.jupiter.api.Assertions.assertNotNull;

final class LocalBrowserSupport {
    private LocalBrowserSupport() {}

    static WebDriverWait waitFor(WebDriver browser) {
        return new WebDriverWait(browser, Duration.ofSeconds(20));
    }

    // Read the actual configured product instead of assuming the database ID or price.
    @SuppressWarnings("unchecked")
    static Map<String, Object> product(WebDriver browser) {
        Object result = ((JavascriptExecutor) browser).executeAsyncScript(
            "const done=arguments[arguments.length-1];"
            + "fetch('/customer/api/products').then(r=>r.json()).then(p=>done("
            + "p.find(x=>x.available && x.name==='Chocolate Chip Cookie Pizza') || p.find(x=>x.available) || null"
            + ")).catch(()=>done(null));");
        assertNotNull(result, "A configured, available product is required for the local browser test.");
        return (Map<String, Object>) result;
    }

    static BigDecimal price(Map<String, Object> product) {
        return new BigDecimal(product.get("price").toString());
    }

    static BigDecimal deliveryFee(WebDriver browser) {
        Object result = ((JavascriptExecutor) browser).executeAsyncScript(
            "const done=arguments[arguments.length-1];"
            + "fetch('/api/business/information').then(r=>r.json()).then(x=>done(x.deliveryFee)).catch(()=>done(null));");
        assertNotNull(result, "Business delivery fee is unavailable.");
        return new BigDecimal(result.toString());
    }

    static void seed(WebDriver browser, Map<String, Object> product, String icing, String message, int quantity) {
        ((JavascriptExecutor) browser).executeScript(
            "sessionStorage.clear();"
            + "sessionStorage.setItem('cookiegramProductId', arguments[0]);"
            + "sessionStorage.setItem('cookiegramIcing', arguments[1]);"
            + "sessionStorage.setItem('cookiegramMessage', arguments[2]);"
            + "sessionStorage.setItem('cookiegramQuantity', arguments[3]);"
            + "sessionStorage.setItem('cookiegramOccasion', 'General');",
            product.get("id").toString(), icing, message, String.valueOf(quantity));
    }

    static String money(BigDecimal value) {
        return "$" + value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    static void click(WebDriver browser, By locator) {
        waitFor(browser).until(d -> d.findElement(locator).isEnabled());
        ((JavascriptExecutor) browser).executeScript("arguments[0].click();", browser.findElement(locator));
    }

    static void total(WebDriver browser, By locator, String expected) {
        waitFor(browser).until(ExpectedConditions.textToBe(locator, expected));
    }

    static String futureWeekday() {
        LocalDate date = LocalDate.now(ZoneId.of("America/Toronto")).plusDays(3);
        while (date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            date = date.plusDays(1);
        }
        return date.toString();
    }
}
