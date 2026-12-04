package com.cookiegram.controller;

import java.io.IOException;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.cookiegram.service.BusinessSettingsService;
import com.cookiegram.service.ProductPhotoService;

/**
 * Handles business logo management for Cookiegram.
 *
 * Allows the owner to upload, replace, and remove
 * the publicly displayed business logo.
 *
 */
@RestController
@RequestMapping("/owner/api/business/logo")
public class BusinessLogoController {

    private final BusinessSettingsService settingsService;
    private final ProductPhotoService photoService;

    /**
     * Constructs the business logo controller.
     *
     * @param settingsService service for business settings
     * @param photoService service for image validation and storage
     */
    public BusinessLogoController(
            BusinessSettingsService settingsService,
            ProductPhotoService photoService) {

        this.settingsService = settingsService;
        this.photoService = photoService;
    }

    /**
     * Uploads and assigns a new business logo.
     *
     * Replaces the previously configured logo URL.
     *
     * @param file submitted image file
     * @return uploaded logo URL and confirmation message
     */
    @PostMapping
    public ResponseEntity<Map<String, String>> uploadLogo(
            @RequestParam("file") MultipartFile file) {

        try {

            String logoUrl = photoService.savePhoto(file);

            settingsService.updateLogo(logoUrl);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(Map.of(
                            "message",
                            "Business logo updated successfully.",
                            "logoUrl", logoUrl));

        } catch (IllegalArgumentException exception) {

            return ResponseEntity.badRequest().body(
                    Map.of("message", exception.getMessage()));

        } catch (IOException exception) {

            return ResponseEntity.status(
                    HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of(
                            "message",
                            "Unable to upload business logo."));
        }
    }

    /**
     * Removes the current business logo from public display.
     *
     * @return confirmation of successful logo removal
     */
    @DeleteMapping
    public ResponseEntity<Map<String, String>> removeLogo() {

        settingsService.removeLogo();

        return ResponseEntity.ok(Map.of(
                "message", "Business logo removed successfully."));
    }
}
