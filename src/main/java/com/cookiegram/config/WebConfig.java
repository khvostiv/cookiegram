package com.cookiegram.config;

import java.nio.file.Paths;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configures access to uploaded Cookiegram product images.
 *
 * Allows uploaded photos to be displayed without storing
 * them inside the application source directory.
 *
 * @author Harleen Kaur
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    /**
     * Registers the product image resource location.
     *
     * @param registry resource handler registry
     */
    @Override
    public void addResourceHandlers(
            ResourceHandlerRegistry registry) {

        String uploadPath = Paths.get("uploads", "products")
                .toAbsolutePath()
                .normalize()
                .toUri()
                .toString();

        if (!uploadPath.endsWith("/")) {
            uploadPath += "/";
        }

        registry.addResourceHandler("/images/products/**")
                .addResourceLocations(uploadPath);
    }
}
