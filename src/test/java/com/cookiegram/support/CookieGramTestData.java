package com.cookiegram.support;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import com.cookiegram.model.BusinessHours;
import com.cookiegram.model.BusinessSettings;
import com.cookiegram.model.Product;
import com.cookiegram.repository.BusinessHoursRepository;
import com.cookiegram.repository.BusinessSettingsRepository;
import com.cookiegram.repository.ProductRepository;

/**
 * Small, deterministic test-only catalogue and business setup.
 * Production data is still managed through the database and owner UI.
 */
@TestConfiguration(proxyBeanMethods = false)
public class CookieGramTestData {

    @Bean
    ApplicationRunner seedCookieGramTests(
            BusinessSettingsRepository settings,
            ProductRepository products,
            BusinessHoursRepository hours) {

        return args -> {
            if (settings.count() == 0) {
                settings.save(new BusinessSettings(
                        null, new BigDecimal("10.00"),
                        new BigDecimal("0.1300")));
            }

            if (products.findByNameIgnoreCase(
                    "Chocolate Chip Cookie Pizza").isEmpty()) {
                Product product = new Product(
                        null, "Chocolate Chip Cookie Pizza",
                        "CookieGram integration test product.",
                        new BigDecimal("24.99"), true);
                product.setCategory("Cookie Pizza");
                products.save(product);
            }

            for (DayOfWeek day : DayOfWeek.values()) {
                if (hours.findByDayOfWeek(day).isEmpty()) {
                    hours.save(new BusinessHours(
                            day, LocalTime.of(9, 0),
                            LocalTime.of(18, 0), false));
                }
            }
        };
    }
}
