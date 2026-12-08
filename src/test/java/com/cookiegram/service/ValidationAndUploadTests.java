package com.cookiegram.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;

class ValidationAndUploadTests {
    @ParameterizedTest
    @ValueSource(strings = {"12345", "      "})
    void passwordPolicyRejectsShortOrBlankPassword(String value) {
        assertThrows(IllegalArgumentException.class, () -> CustomerPasswordPolicy.validate(value));
    }

    @Test
    void passwordPolicyEnforcesUtf8ByteBoundary() {
        assertEquals("a".repeat(72), CustomerPasswordPolicy.validate("a".repeat(72)));
        assertEquals("é".repeat(36), CustomerPasswordPolicy.validate("é".repeat(36)));
        assertThrows(IllegalArgumentException.class, () -> CustomerPasswordPolicy.validate("é".repeat(37)));
        assertThrows(IllegalArgumentException.class, () -> CustomerPasswordPolicy.validate(null));
    }

    @Test
    void resetRateLimitNormalizesEmailAcrossAddresses() {
        var limiter = new PasswordResetRateLimiter();
        assertTrue(limiter.allow("192.0.2.1", "test@example.com"));
        assertTrue(limiter.allow("192.0.2.2", "TEST@example.com"));
        assertTrue(limiter.allow("192.0.2.3", " test@example.com "));
        assertFalse(limiter.allow("192.0.2.4", "test@example.com"));
    }

    @Test
    void resetRateLimitBlocksRepeatedIpRequests() {
        var limiter = new PasswordResetRateLimiter();
        for (int i = 0; i < 10; i++) {
            assertTrue(limiter.allow("192.0.2.1", "test" + i + "@example.com"));
        }
        assertFalse(limiter.allow("192.0.2.1", "other@example.com"));
        assertTrue(limiter.allow("192.0.2.2", "other@example.com"));
    }

    @ParameterizedTest
    @CsvSource({"Toronto,M5V3A8,M5V 3A8", "Mississauga,L5B4M7,L5B 4M7", "Oakville,L6H2L1,L6H 2L1"})
    void acceptsSupportedDeliveryCitiesAndNormalizesPostalCode(String city, String postal, String expected) {
        assertEquals(expected, DeliveryAddressValidator.validate("123 Test Street", "", city, "Ontario", postal));
    }

    @ParameterizedTest
    @CsvSource({"Hamilton,L8P1A1", "Oakville,M5V3A8", "Toronto,INVALID"})
    void rejectsUnsupportedOrMismatchedDeliveryAddress(String city, String postal) {
        assertThrows(IllegalArgumentException.class, () -> DeliveryAddressValidator.validate("123 Test Street", "", city, "Ontario", postal));
    }

    @Test
    void invalidStreetIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> DeliveryAddressValidator.validate("Main Street", "", "Toronto", "Ontario", "M5V3A8"));
    }

    @Test
    void validImageIsWrittenAndCanBeReadBack() throws Exception {
        var service = new ProductPhotoService();
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", bytes);
        String url = service.savePhoto(new MockMultipartFile("file", "test.png", "image/png", bytes.toByteArray()));
        assertTrue(url.startsWith("/images/products/"));
        Path path = Path.of("uploads", "products", url.substring(url.lastIndexOf('/') + 1));
        try {
            assertTrue(Files.isRegularFile(path));
            assertEquals(4, ImageIO.read(path.toFile()).getWidth());
        } finally {
            Files.deleteIfExists(path);
        }
    }

    @Test
    void rejectsCorruptedImageAndUnsupportedMimeType() {
        var service = new ProductPhotoService();
        assertThrows(IllegalArgumentException.class, () -> service.savePhoto(new MockMultipartFile("file", "test.png", "image/png", new byte[]{1,2,3})));
        assertThrows(IllegalArgumentException.class, () -> service.savePhoto(new MockMultipartFile("file", "test.txt", "text/plain", new byte[]{1})));
    }

    @Test
    void rejectsOversizedPhoto() {
        var service = new ProductPhotoService();
        assertThrows(IllegalArgumentException.class, () -> service.savePhoto(new MockMultipartFile("file", "large.png", "image/png", new byte[5 * 1024 * 1024 + 1])));
    }
}
