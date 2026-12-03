package com.cookiegram.controller;

import java.io.IOException;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.cookiegram.service.ProductPhotoService;

/**
 * Handles product photo uploads by authorized owners.
 *
 * @author Harleen Kaur
 */
@RestController
@RequestMapping("/owner/api/products")
public class ProductPhotoController {

    private final ProductPhotoService photoService;

    /**
     * Constructs the product photo controller.
     *
     * @param photoService service for product photo storage
     */
    public ProductPhotoController(
            ProductPhotoService photoService) {

        this.photoService = photoService;
    }

    /**
     * Uploads and validates a product photo.
     *
     * @param file the selected image file
     * @return the saved photo URL or an appropriate error
     */
    @PostMapping("/upload-photo")
    public ResponseEntity<Map<String, String>> uploadPhoto(
            @RequestParam("file") MultipartFile file) {

        try {

            String photoUrl = photoService.savePhoto(file);

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(Map.of(
                            "message", "Photo uploaded successfully.",
                            "photoUrl", photoUrl));

        } catch (IllegalArgumentException exception) {

            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "message", exception.getMessage()));

        } catch (IOException exception) {

            return ResponseEntity.internalServerError()
                    .body(Map.of(
                            "message", "Unable to upload photo."));
        }
    }
}
