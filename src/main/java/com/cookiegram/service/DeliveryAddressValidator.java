package com.cookiegram.service;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class DeliveryAddressValidator {

    private static final Set<String> MISSISSAUGA_PREFIXES = Set.of(
            "L4T", "L4V", "L4W", "L4X", "L4Y", "L4Z",
            "L5A", "L5B", "L5C", "L5E", "L5G", "L5H",
            "L5J", "L5K", "L5L", "L5M", "L5N", "L5P",
            "L5R", "L5S", "L5T", "L5V", "L5W"
    );

    private static final Set<String> OAKVILLE_PREFIXES = Set.of(
            "L6H", "L6J", "L6K", "L6L", "L6M"
    );

    private static final Set<String> DELIVERY_CITIES = Set.of(
            "Mississauga", "Toronto", "Oakville"
    );

    private static final Pattern POSTAL_PATTERN = Pattern.compile(
            "^[ABCEGHJ-NPRSTVXY][0-9][ABCEGHJ-NPRSTV-Z]"
            + "[0-9][ABCEGHJ-NPRSTV-Z][0-9]$"
    );

    private DeliveryAddressValidator() {
    }

    public static String validate(
            String street,
            String unit,
            String city,
            String province,
            String postalCode) {

        String normalizedStreet =
                street == null ? "" : street.trim();

        String normalizedUnit =
                unit == null ? "" : unit.trim();

        String normalizedCity =
                city == null ? "" : city.trim();

        String normalizedProvince =
                province == null ? "" : province.trim();

        String postal = postalCode == null
                ? ""
                : postalCode.toUpperCase(Locale.ROOT)
                        .replaceAll("\\s+", "");

        if (normalizedStreet.length() < 5
                || normalizedStreet.length() > 120
                || !normalizedStreet.matches(
                        "^\\d+[A-Za-z]?\\s+.*\\p{L}.*$")) {

            throw new IllegalArgumentException(
                    "Please enter a complete street number and street name.");
        }

        if (normalizedUnit.length() > 30) {

            throw new IllegalArgumentException(
                    "Apartment or unit number must be 30 characters or fewer.");
        }

        if (!DELIVERY_CITIES.contains(normalizedCity)) {

            throw new IllegalArgumentException(
                    "Delivery is available only in Mississauga, Toronto, or Oakville.");
        }

        if (!"Ontario".equalsIgnoreCase(normalizedProvince)) {

            throw new IllegalArgumentException(
                    "Delivery must be within Ontario.");
        }

        if (!POSTAL_PATTERN.matcher(postal).matches()) {

            throw new IllegalArgumentException(
                    "Please enter a valid Canadian postal code.");
        }

        String prefix = postal.substring(0, 3);

        boolean matchingCity = switch (normalizedCity) {

            case "Mississauga" ->
                    MISSISSAUGA_PREFIXES.contains(prefix);

            case "Toronto" ->
                    prefix.startsWith("M");

            case "Oakville" ->
                    OAKVILLE_PREFIXES.contains(prefix);

            default -> false;
        };

        if (!matchingCity) {

            throw new IllegalArgumentException(
                    "The postal code does not match the selected delivery city.");
        }

        return postal.substring(0, 3)
                + " "
                + postal.substring(3);
    }
}