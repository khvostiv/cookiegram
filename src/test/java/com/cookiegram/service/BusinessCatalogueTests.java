package com.cookiegram.service;

import com.cookiegram.TestFixtures;
import com.cookiegram.model.*;
import com.cookiegram.repository.*;
import com.cookiegram.controller.ProductController;
import com.cookiegram.controller.PublicProductController;
import java.math.BigDecimal;
import java.time.*;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:businessregression;DB_CLOSE_DELAY=-1")
@Transactional
class BusinessCatalogueTests {
    @Autowired private ProductService products;
    @Autowired private ProductRepository productRepository;
    @Autowired private PublicProductController publicCatalogue;
    @Autowired private ProductController ownerCatalogue;
    @Autowired private BusinessSettingsService business;
    @Autowired private InventoryService inventory;
    @Autowired private ProductIngredientService ingredients;
    @Autowired private PromotionService promotions;
    @Autowired private OrderService orders;
    @Autowired private OrderRepository orderRepository;

    private Product product(String name, String category, String price) {
        Product p = new Product(null, name, "Test description", new BigDecimal(price), true);
        p.setCategory(category);
        return p;
    }

    private InventoryItem ingredient() {
        InventoryItem item = new InventoryItem();
        item.setName("Test flour");
        item.setCategory("Ingredient");
        item.setUnit("kg");
        item.setQuantity(new BigDecimal("10"));
        item.setLowStockThreshold(new BigDecimal("3"));
        return inventory.addItem(item);
    }

    @Test
    void ownerPriceAndPhotoUpdateAppearInPublicCatalogue() {
        Product p = products.addProduct(product("Test Birthday", "Birthday", "20.00"));
        Product update = product("Test Birthday", "Birthday", "23.50");
        update.setPhotoUrl("/images/products/test.png");
        update.setAltText("Test cookie");
        products.updateProduct(p.getId(), update);
        var view = publicCatalogue.getProducts(false).stream().filter(x -> x.id().equals(p.getId())).findFirst().orElseThrow();
        assertEquals(new BigDecimal("23.50"), view.price());
        assertEquals("/images/products/test.png", view.imageUrl());
        assertEquals("Birthday", view.category());
    }

    @Test
    void productSearchCombinesFiltersAndSortsPrices() {
        Product low = products.addProduct(product("Test Birthday A", "Birthday", "15.00"));
        Product high = products.addProduct(product("Test Birthday B", "Birthday", "30.00"));
        products.addProduct(product("Test Wedding", "Wedding", "25.00"));
        Product disabled = products.addProduct(product("Test Birthday C", "Birthday", "10.00"));
        products.updateAvailability(disabled.getId(), false, "Not available");
        var result = ownerCatalogue.searchProducts("test", "Birthday", true, "priceDesc");
        assertEquals(java.util.List.of(high.getId(), low.getId()), result.stream().map(Product::getId).toList());
        assertTrue(ownerCatalogue.searchProducts("not found", null, null, null).isEmpty());
    }

    @Test
    void productAvailabilityAndArchivalAreReflectedInCatalogue() {
        Product p = products.addProduct(product("Temporary cookie", "Cookie", "20.00"));
        products.updateAvailability(p.getId(), false, "Sold out");
        assertTrue(publicCatalogue.getProducts(false).stream().anyMatch(x -> x.id().equals(p.getId()) && !x.available()));
        assertFalse(publicCatalogue.getProducts(true).stream().anyMatch(x -> x.id().equals(p.getId())));
        products.removeProduct(p.getId());
        assertTrue(productRepository.findById(p.getId()).orElseThrow().isArchived());
        assertFalse(publicCatalogue.getProducts(false).stream().anyMatch(x -> x.id().equals(p.getId())));
    }

    @Test
    void rejectsNegativeProductPrice() {
        assertThrows(IllegalArgumentException.class, () -> products.addProduct(product("Invalid", "Cookie", "-1.00")));
    }

    @Test
    void rejectsDuplicateProductName() {
        products.addProduct(product("Unique test cookie", "Cookie", "20.00"));
        assertThrows(IllegalArgumentException.class, () -> products.addProduct(product("UNIQUE TEST COOKIE", "Cookie", "21.00")));
    }

    @Test
    void storeOffPreventsNewOrders() {
        long before = orderRepository.count();
        business.updateOrderingStatus(false, "Closed for testing");
        assertEquals(false, business.getBusinessStatus().get("acceptingOrders"));
        assertThrows(IllegalArgumentException.class, () -> TestFixtures.pickup(orders));
        assertEquals(before, orderRepository.count());
    }

    @Test
    void businessNameUpdateIsPublic() {
        business.updateBusinessName("Test CookieGram");
        assertEquals("Test CookieGram", business.getPublicInformation().get("businessName"));
    }

    @Test
    void closedDayRejectsScheduledPickup() {
        LocalDate date = TestFixtures.futureDate();
        BusinessHours hours = new BusinessHours();
        hours.setClosed(true);
        business.updateHours(date.getDayOfWeek(), hours);
        assertFalse(business.isFulfilmentAvailable(date, LocalTime.NOON, "Pickup"));
    }

    @Test
    void invalidBusinessHoursAreRejected() {
        BusinessHours hours = new BusinessHours();
        hours.setClosed(false);
        hours.setOpeningTime(LocalTime.of(18, 0));
        hours.setClosingTime(LocalTime.of(9, 0));
        assertThrows(IllegalArgumentException.class, () -> business.updateHours(DayOfWeek.MONDAY, hours));
    }

    @Test
    void brandingRejectsInvalidColour() {
        assertThrows(IllegalArgumentException.class,
                () -> business.updateBrandingSettings(Map.of("primaryColour", "not-a-colour")));
    }

    @Test
    void businessAboutContentIsSaved() {
        var result = business.updateAboutContent(Map.of("ownerName", "Test Owner"));
        assertEquals("Test Owner", result.getOwnerName());
        assertEquals("Test Owner", business.getSettings().getOwnerName());
    }

    @Test
    void atLeastOnePaymentMethodMustRemainEnabled() {
        assertThrows(IllegalArgumentException.class, () -> business.updatePaymentMethods(false, false));
    }

    @Test
    void inventoryRestockAndAdjustCreateHistory() {
        InventoryItem item = ingredient();
        assertEquals(0, new BigDecimal("15").compareTo(inventory.restockItem(item.getId(), new BigDecimal("5")).getQuantity()));
        assertEquals(0, new BigDecimal("2").compareTo(inventory.adjustStock(item.getId(), new BigDecimal("-13")).getQuantity()));
        assertEquals("LOW_STOCK", inventory.getItemById(item.getId()).getStockStatus());
        assertEquals(3, inventory.getItemHistory(item.getId()).size());
        assertTrue(inventory.getStockAlerts().stream().anyMatch(x -> x.getId().equals(item.getId())));
    }

    @Test
    void negativeInventoryAdjustmentCannotOverdrawStock() {
        InventoryItem item = ingredient();
        assertThrows(IllegalArgumentException.class, () -> inventory.adjustStock(item.getId(), new BigDecimal("-11")));
        assertEquals(0, new BigDecimal("10").compareTo(item.getQuantity()));
    }

    @Test
    void ingredientsRestrictProductAvailabilityByQuantity() {
        InventoryItem item = ingredient();
        Product p = products.addProduct(product("Flour cookie", "Cookie", "20.00"));
        ingredients.saveIngredient(p.getId(), item.getId(), new BigDecimal("2"));
        assertTrue(ingredients.hasSufficientStock(p.getId(), 5));
        assertFalse(ingredients.hasSufficientStock(p.getId(), 6));
        inventory.adjustStock(item.getId(), new BigDecimal("-9"));
        assertFalse(publicCatalogue.getProducts(false).stream().filter(x -> x.id().equals(p.getId())).findFirst().orElseThrow().available());
    }

    private Promotion promotion(Long productId, String value) {
        Promotion p = new Promotion();
        p.setName("Test promotion");
        p.setPromotionType("PROMOTION");
        p.setDiscountType("PERCENTAGE");
        p.setDiscountValue(new BigDecimal(value));
        LocalDateTime now = LocalDateTime.now(ZoneId.of("America/Toronto"));
        p.setStartDateTime(now.minusHours(1));
        p.setEndDateTime(now.plusHours(2));
        p.setProductIds(new java.util.HashSet<>(Set.of(productId)));
        p.setActive(true);
        return p;
    }

    @Test
    void activePromotionChangesPublicPriceAndDeactivationRestoresIt() {
        Product p = products.addProduct(product("Promotion cookie", "Cookie", "20.00"));
        Promotion promo = promotions.addPromotion(promotion(p.getId(), "25"));
        assertEquals(new BigDecimal("15.00"), promotions.calculatePromotionalPrice(p.getId()).finalPrice());
        assertEquals(new BigDecimal("15.00"), publicCatalogue.getProducts(true).stream().filter(x -> x.id().equals(p.getId())).findFirst().orElseThrow().price());
        promotions.updateActivation(promo.getId(), false);
        assertEquals(new BigDecimal("20.00"), promotions.calculatePromotionalPrice(p.getId()).finalPrice());
    }

    @Test
    void percentageDiscountOver100IsRejected() {
        Product p = products.addProduct(product("Discount boundary", "Cookie", "20.00"));
        assertThrows(IllegalArgumentException.class, () -> promotions.addPromotion(promotion(p.getId(), "101")));
    }
}
