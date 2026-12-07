package com.cookiegram.controller;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.cookiegram.model.BusinessSettings;
import com.cookiegram.model.BusinessHours;
import com.cookiegram.model.BusinessClosure;
import com.cookiegram.service.BusinessSettingsService;

import com.cookiegram.service.ProductPhotoService;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;

/**
 * Handles owner-side business settings management.
 *
 * Provides APIs for operating hours, scheduled closures,
 * ordering availability, and business status.
 *
 */
@RestController
@RequestMapping("/owner/api/business")
public class BusinessSettingsController {

    private final BusinessSettingsService settingsService;
    private final ProductPhotoService photoService;

    /**
     * Constructs the business settings controller.
     *
     * @param settingsService business settings service
     * @param photoService public image storage service
     */
    public BusinessSettingsController(
            BusinessSettingsService settingsService,
            ProductPhotoService photoService) {

        this.settingsService = settingsService;
        this.photoService = photoService;
    }

    /**
     * Represents a request to open or close online ordering.
     *
     * @param acceptingOrders whether ordering is enabled
     * @param message optional customer-facing closure message
     */
    public record OrderingStatusRequest(
            Boolean acceptingOrders,
            String message) {
    }

    /**
     * Retrieves business settings.
     *
     * @return configured business settings
     */
    @GetMapping
    public BusinessSettings getSettings() {

        return settingsService.getSettings();
    }

    /**
     * Retrieves weekly operating hours.
     *
     * @return operating hours for all seven days
     */
    @GetMapping("/hours")
    public List<BusinessHours> getHours() {

        return settingsService.getWeeklyHours();
    }

    /**
     * Updates operating hours for a specified day.
     *
     * @param day day of the week
     * @param request submitted operating hours
     * @return updated operating hours
     */
    @PutMapping("/hours/{day}")
    public BusinessHours updateHours(
            @PathVariable DayOfWeek day,
            @RequestBody BusinessHours request) {

        return settingsService.updateHours(day, request);
    }

    /**
     * Retrieves active scheduled closures.
     *
     * @return list of scheduled closures
     */
    @GetMapping("/closures")
    public List<BusinessClosure> getClosures() {

        return settingsService.getClosures();
    }

    /**
     * Creates a scheduled business closure.
     *
     * @param closure submitted closure information
     * @return newly created closure
     */
    @PostMapping("/closures")
    public ResponseEntity<BusinessClosure> addClosure(
            @RequestBody BusinessClosure closure) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(settingsService.addClosure(closure));
    }

    /**
     * Updates a scheduled business closure.
     *
     * @param id closure identifier
     * @param closure updated closure information
     * @return updated closure record
     */
    @PutMapping("/closures/{id}")
    public BusinessClosure updateClosure(
            @PathVariable Long id,
            @RequestBody BusinessClosure closure) {

        return settingsService.updateClosure(id, closure);
    }

    /**
     * Deactivates a scheduled business closure.
     *
     * @param id closure identifier
     * @return confirmation of removal
     */
    @DeleteMapping("/closures/{id}")
    public Map<String, String> removeClosure(
            @PathVariable Long id) {

        settingsService.removeClosure(id);

        return Map.of(
                "message", "Business closure removed successfully.");
    }

    /**
     * Enables or disables new customer orders.
     *
     * @param request ordering status and closure message
     * @return updated business settings
     */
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

    /**
     * Retrieves the current business availability status.
     *
     * @return current business status
     */
    @GetMapping("/status")
    public Map<String, Object> getBusinessStatus() {

        return settingsService.getBusinessStatus();
    }

    /**
     * Checks a requested fulfilment date and time.
     *
     * @param date requested fulfilment date
     * @param time requested fulfilment time
     * @return fulfilment schedule availability
     */
    @GetMapping("/fulfilment-availability")
    public Map<String, Boolean> checkAvailability(
            @RequestParam LocalDate date,
            @RequestParam LocalTime time) {

        return Map.of(
                "available",
                settingsService.isFulfilmentAvailable(
                        date, time));
    }

    /**
     * Handles invalid business management requests.
     *
     * @param exception validation exception
     * @return validation error response
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>>
            handleValidationError(
                    IllegalArgumentException exception) {

        return ResponseEntity.badRequest().body(
                Map.of("message", exception.getMessage()));
    }

    /**
     * Handles missing or invalid business configuration.
     *
     * @param exception configuration exception
     * @return configuration error response
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>>
            handleConfigurationError(
                    IllegalStateException exception) {

        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of(
                        "message", exception.getMessage()));
    }
    

	/**
	 * Updates business contact information and social links.
	 *
	 * @param request submitted contact information
	 * @return updated business settings
	 */
	@PutMapping("/contact")
	public BusinessSettings updateContactInformation(
	        @RequestBody BusinessSettings request) {
	
	    return settingsService.updateContactInformation(request);
	}
	
	/**
	 * Saves the owner introduction, business story,
	 * mission, values and public image information.
	 *
	 * @param request submitted About content
	 * @return updated business settings
	 */
	@PutMapping("/about")
	public BusinessSettings updateAboutBusiness(
	        @RequestBody Map<String, String> request) {

	    return settingsService.updateAboutContent(request);
	}
	
	/**
	 * Updates supported business branding settings.
	 *
	 * @param request submitted branding settings
	 * @return updated branding information
	 */
	@PutMapping("/branding")
	public BusinessSettings updateBranding(
	        @RequestBody Map<String, String> request) {

	    return settingsService.updateBrandingSettings(request);
	}
	
	/**
	 * Uploads a validated public owner or business image.
	 *
	 * The returned URL can be saved with About Cookiegram.
	 *
	 * @param file selected image file
	 * @return uploaded image URL
	 */
	@PostMapping("/about/photo")
	public ResponseEntity<Map<String, String>> uploadAboutPhoto(
	        @RequestParam("file") MultipartFile file) {

	    try {

	        String photoUrl = photoService.savePhoto(file);

	        return ResponseEntity.status(201).body(
	                Map.of(
	                    "photoUrl", photoUrl,
	                    "message", "Photo uploaded successfully."));

	    } catch (IllegalArgumentException ex) {

	        return ResponseEntity.badRequest().body(
	                Map.of("message", ex.getMessage()));

	    } catch (IOException ex) {

	        return ResponseEntity.status(500).body(
	                Map.of("message",
	                    "Unable to upload the photo."));
	    }
	}

	/**
	 * Restores the default Cookiegram brand colours.
	 *
	 * @return restored branding settings
	 */
	@PostMapping("/branding/defaults")
	public BusinessSettings restoreDefaultBranding() {

	    return settingsService.restoreDefaultBranding();
	}
	
	}
