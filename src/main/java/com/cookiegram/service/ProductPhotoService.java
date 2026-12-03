package com.cookiegram.service;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Manages product photo storage for Cookiegram.
 *
 * Validates uploaded images and stores them outside
 * the application source directory.
 *
 * @author Harleen Kaur
 */
@Service
public class ProductPhotoService {

    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024;

    private final Path uploadDirectory =
            Paths.get("uploads", "products")
                    .toAbsolutePath().normalize();

    /**
     * Validates and saves an uploaded product photo.
     *
     * @param file the uploaded image file
     * @return the URL of the saved product photo
     * @throws IllegalArgumentException if the image is invalid
     * @throws IOException if the image cannot be saved
     */
    public String savePhoto(MultipartFile file) throws IOException {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "Please select a product photo.");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException(
                    "Photo size must not exceed 5 MB.");
        }

        String contentType = file.getContentType();

        if (!"image/jpeg".equals(contentType)
                && !"image/png".equals(contentType)) {

            throw new IllegalArgumentException(
                    "Only JPG and PNG images are supported.");
        }

        BufferedImage image;

        try (var input = file.getInputStream()) {
            image = ImageIO.read(input);
        }

        if (image == null) {
            throw new IllegalArgumentException(
                    "Invalid or corrupted image.");
        }

        if (image.getWidth() > 6000
                || image.getHeight() > 6000) {

            throw new IllegalArgumentException(
                    "Image dimensions exceed the allowed limit.");
        }

        Files.createDirectories(uploadDirectory);

        String fileName = UUID.randomUUID() + ".png";

        Path destination = uploadDirectory.resolve(fileName);

        if (!ImageIO.write(image, "png", destination.toFile())) {
            throw new IOException("Unable to save image.");
        }

        return "/images/products/" + fileName;
    }
}
