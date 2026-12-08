package com.cookiegram.controller;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.cookiegram.model.BusinessSettings;
import com.cookiegram.model.BusinessHours;
import com.cookiegram.model.BusinessClosure;
import com.cookiegram.service.BusinessSettingsService;
import com.cookiegram.service.ProductPhotoService;

@RestController
@RequestMapping("/owner/api/business")
public class BusinessSettingsController {

    private final BusinessSettingsService settingsService;
    private final ProductPhotoService photoService;

    public BusinessSettingsController(
            BusinessSettingsService settingsService,
            ProductPhotoService photoService) {

        this.settingsService = settingsService;
        this.photoService = photoService;
    }

    public record OrderingStatusRequest(
            Boolean acceptingOrders,
            String message) {
    }

    public record BulkOrderSettingsRequest(
            Boolean bulkOrdersEnabled,
            Integer bulkMinimumQuantity,
            Integer bulkMaximumQuantity,
            Integer bulkAdvanceNoticeHours,
            Boolean bulkPickupEnabled,
            Boolean bulkDeliveryEnabled) {
    }

    @GetMapping
    public BusinessSettings getSettings() {

        return settingsService.getSettings();
    }

    @GetMapping("/bulk-order-settings")
    public Map<String, Object> getBulkOrderSettings() {

        return settingsService.getBulkOrderSettings();
    }

    @PutMapping("/bulk-order-settings")
    public Map<String, Object> updateBulkOrderSettings(
            @RequestBody BulkOrderSettingsRequest request) {

        if (request == null) {

            throw new IllegalArgumentException(
                    "Bulk order settings are required.");
        }

        settingsService.updateBulkOrderSettings(
                request.bulkOrdersEnabled(),
                request.bulkMinimumQuantity(),
                request.bulkMaximumQuantity(),
                request.bulkAdvanceNoticeHours(),
                request.bulkPickupEnabled(),
                request.bulkDeliveryEnabled());

        return settingsService.getBulkOrderSettings();
    }

    @GetMapping("/hours")
    public List<BusinessHours> getHours() {

        return settingsService.getWeeklyHours();
    }

    @PutMapping("/hours/{day}")
    public BusinessHours updateHours(
            @PathVariable DayOfWeek day,
            @RequestBody BusinessHours request) {

        return settingsService.updateHours(day, request);
    }

    @GetMapping("/closures")
    public List<BusinessClosure> getClosures() {

        return settingsService.getClosures();
    }

    @PostMapping("/closures")
    public ResponseEntity<BusinessClosure> addClosure(
            @RequestBody BusinessClosure closure) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(settingsService.addClosure(closure));
    }

    @PutMapping("/closures/{id}")
    public BusinessClosure updateClosure(
            @PathVariable Long id,
            @RequestBody BusinessClosure closure) {

        return settingsService.updateClosure(id, closure);
    }

    @DeleteMapping("/closures/{id}")
    public Map<String, String> removeClosure(
            @PathVariable Long id) {

        settingsService.removeClosure(id);

        return Map.of(
                "message",
                "Business closure removed successfully.");
    }

    @PatchMapping("/ordering-status")
    public BusinessSettings updateOrderingStatus(
            @RequestBody OrderingStatusRequest request) {

        if (request.acceptingOrders() == null) {

            throw new IllegalArgumentException(
                    "Ordering status is required.");
        }

        return settingsService.updateOrderingStatus(
                request.acceptingOrders(),
                request.message());
    }

    @GetMapping("/status")
    public Map<String, Object> getBusinessStatus() {

        return settingsService.getBusinessStatus();
    }

    @GetMapping("/fulfilment-availability")
    public Map<String, Boolean> checkAvailability(
            @RequestParam LocalDate date,
            @RequestParam LocalTime time,
            @RequestParam(required = false) String orderMethod) {

        boolean available;

        if (orderMethod == null || orderMethod.isBlank()) {

            available = settingsService.isFulfilmentAvailable(
                    date, time);

        } else {

            available = settingsService.isFulfilmentAvailable(
                    date, time, orderMethod);
        }

        return Map.of("available", available);
    }

    @GetMapping("/fulfilment-settings")
    public Map<String, Object> getFulfilmentSettings() {

        BusinessSettings settings = settingsService.getSettings();

        Map<String, Object> result = new java.util.LinkedHashMap<>();

        result.put("pickupEnabled",
                settings.isPickupEnabled());

        result.put("deliveryEnabled",
                settings.isDeliveryEnabled());

        result.put("pickupStartTime",
                settings.getPickupStartTime());

        result.put("pickupEndTime",
                settings.getPickupEndTime());

        result.put("deliveryStartTime",
                settings.getDeliveryStartTime());

        result.put("deliveryEndTime",
                settings.getDeliveryEndTime());

        result.put("pickupSlotMinutes",
                settings.getPickupSlotMinutes());

        result.put("deliverySlotMinutes",
                settings.getDeliverySlotMinutes());

        result.put("preparationMinutes",
                settings.getPreparationMinutes());

        result.put("pickupInstructions",
                settings.getPickupInstructions());

        result.put("deliveryInstructions",
                settings.getDeliveryInstructions());

        result.put("timeZone",
                settings.getTimeZone());

        return result;
    }

    @PutMapping("/fulfilment-settings")
    public BusinessSettings updateFulfilmentSettings(
            @RequestBody BusinessSettings request) {

        return settingsService.updateFulfilmentSettings(request);
    }

    @PutMapping("/contact")
    public BusinessSettings updateContactInformation(
            @RequestBody BusinessSettings request) {

        return settingsService.updateContactInformation(request);
    }

    @PutMapping("/about")
    public BusinessSettings updateAboutBusiness(
            @RequestBody Map<String, String> request) {

        return settingsService.updateAboutContent(request);
    }

    @PostMapping("/about/photo")
    public ResponseEntity<Map<String, String>> uploadAboutPhoto(
            @RequestParam("file") MultipartFile file) {

        try {

            String photoUrl = photoService.savePhoto(file);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(Map.of(
                            "photoUrl", photoUrl,
                            "message", "Photo uploaded successfully."));

        } catch (IllegalArgumentException ex) {

            return ResponseEntity.badRequest().body(
                    Map.of("message", ex.getMessage()));

        } catch (IOException ex) {

            return ResponseEntity.status(
                    HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of(
                            "message", "Unable to upload the photo."));
        }
    }

    @PutMapping("/branding")
    public BusinessSettings updateBranding(
            @RequestBody Map<String, String> request) {

        return settingsService.updateBrandingSettings(request);
    }

    @PostMapping("/branding/logo")
    public ResponseEntity<?> uploadLogo(
            @RequestParam("file") MultipartFile file) {

        try {

            if (file == null || file.isEmpty()) {

                throw new IllegalArgumentException(
                        "Please select a logo image.");
            }

            String logoUrl = photoService.savePhoto(file);

            BusinessSettings updated =
                    settingsService.updateLogo(logoUrl);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(updated);

        } catch (IllegalArgumentException ex) {

            return ResponseEntity.badRequest().body(
                    Map.of("message", ex.getMessage()));

        } catch (IOException ex) {

            return ResponseEntity.status(
                    HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of(
                            "message",
                            "Unable to upload the business logo."));
        }
    }

    @DeleteMapping("/branding/logo")
    public BusinessSettings removeLogo() {

        return settingsService.removeLogo();
    }

    @PostMapping("/branding/defaults")
    public BusinessSettings restoreDefaultBranding() {

        return settingsService.restoreDefaultBranding();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>>
            handleValidationError(
                    IllegalArgumentException exception) {

        return ResponseEntity.badRequest().body(
                Map.of(
                        "message",
                        exception.getMessage() == null
                                ? "Invalid request."
                                : exception.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>>
            handleConfigurationError(
                    IllegalStateException exception) {

        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of(
                        "message",
                        exception.getMessage() == null
                                ? "Invalid business configuration."
                                : exception.getMessage()));
    }
}