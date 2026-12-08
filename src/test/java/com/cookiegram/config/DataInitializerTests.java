package com.cookiegram.config;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import com.cookiegram.repository.BusinessSettingsRepository;
import com.cookiegram.repository.BusinessHoursRepository;
import com.cookiegram.repository.ProductRepository;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Transactional
class DataInitializerTests {
    @Autowired private DataInitializer initializer;
    @Autowired private BusinessSettingsRepository settings;
    @Autowired private BusinessHoursRepository hours;
    @Autowired private ProductRepository products;

    @Test
    void initializationIsIdempotentAndPreservesOwnerEdits() throws Exception {
        assertEquals(1, settings.count());
        assertEquals(7, hours.count());
        var product = products.findByNameIgnoreCase("Chocolate Chip Cookie Pizza").orElseThrow();
        product.setPrice(new BigDecimal("26.00"));
        products.saveAndFlush(product);
        var business = settings.findAll().get(0);
        business.setDeliveryFee(new BigDecimal("12.00"));
        settings.saveAndFlush(business);
        long productCount = products.count();
        initializer.run();
        initializer.run();
        assertEquals(1, settings.count());
        assertEquals(7, hours.count());
        assertEquals(productCount, products.count());
        assertEquals(new BigDecimal("26.00"), products.findById(product.getId()).orElseThrow().getPrice());
        assertEquals(new BigDecimal("12.00"), settings.findById(business.getId()).orElseThrow().getDeliveryFee());
    }
}
