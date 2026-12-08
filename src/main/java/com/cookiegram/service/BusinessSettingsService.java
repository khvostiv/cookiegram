package com.cookiegram.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.Year;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Paths;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.BusinessSettings;
import com.cookiegram.model.BusinessHours;
import com.cookiegram.model.BusinessClosure;
import com.cookiegram.repository.BusinessSettingsRepository;
import com.cookiegram.repository.BusinessHoursRepository;
import com.cookiegram.repository.BusinessClosureRepository;

@Service
public class BusinessSettingsService {

    private final BusinessSettingsRepository settingsRepository;
    private final BusinessHoursRepository hoursRepository;
    private final BusinessClosureRepository closureRepository;

    public BusinessSettingsService(
            BusinessSettingsRepository settingsRepository,
            BusinessHoursRepository hoursRepository,
            BusinessClosureRepository closureRepository) {

        this.settingsRepository = settingsRepository;
        this.hoursRepository = hoursRepository;
        this.closureRepository = closureRepository;
    }

    public BusinessSettings getSettings() {

        List<BusinessSettings> settings = settingsRepository.findAll();

        if (settings.size() != 1) {
            throw new IllegalStateException(
                    "Exactly one business settings record must be configured.");
        }

        return settings.get(0);
    }

    @Transactional(readOnly = true)
    public List<BusinessHours> getWeeklyHours() {

        return Arrays.stream(DayOfWeek.values())
                .map(day -> hoursRepository
                        .findByDayOfWeek(day)
                        .orElseGet(() -> new BusinessHours(
                                day, null, null, true)))
                .toList();
    }

    @Transactional
    public BusinessHours updateHours(
            DayOfWeek day, BusinessHours request) {

        if (!request.isClosed()) {

            if (request.getOpeningTime() == null
                    || request.getClosingTime() == null) {

                throw new IllegalArgumentException(
                        "Opening and closing times are required.");
            }

            if (!request.getClosingTime().isAfter(
                    request.getOpeningTime())) {

                throw new IllegalArgumentException(
                        "Closing time must be after opening time.");
            }
        }

        LocalTime start = request.isClosed()
                ? null : request.getBreakStartTime();

        LocalTime end = request.isClosed()
                ? null : request.getBreakEndTime();

        if ((start == null) != (end == null)) {
            throw new IllegalArgumentException(
                    "Both break times are required.");
        }

        if (start != null && end != null) {

            if (!end.isAfter(start)
                    || start.isBefore(request.getOpeningTime())
                    || end.isAfter(request.getClosingTime())) {

                throw new IllegalArgumentException(
                        "Break must be within operating hours.");
            }
        }

        BusinessHours hours = hoursRepository
                .findByDayOfWeek(day)
                .orElseGet(() -> new BusinessHours(
                        day, null, null, true));

        hours.setClosed(request.isClosed());

        hours.setOpeningTime(request.isClosed()
                ? null : request.getOpeningTime());

        hours.setClosingTime(request.isClosed()
                ? null : request.getClosingTime());

        hours.setBreakStartTime(start);
        hours.setBreakEndTime(end);

        return hoursRepository.save(hours);
    }

    public List<BusinessClosure> getClosures() {

        return closureRepository
                .findByActiveTrueOrderByStartDateAsc();
    }

    @Transactional
    public BusinessClosure addClosure(
            BusinessClosure closure) {

        validateClosure(closure);

        closure.setId(null);
        closure.setActive(true);

        return closureRepository.save(closure);
    }

    @Transactional
    public BusinessClosure updateClosure(
            Long id, BusinessClosure request) {

        validateClosure(request);

        BusinessClosure existing = closureRepository
                .findById(id)
                .filter(BusinessClosure::isActive)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Business closure not found."));

        existing.setStartDate(request.getStartDate());
        existing.setEndDate(request.getEndDate());
        existing.setStartTime(request.getStartTime());
        existing.setEndTime(request.getEndTime());
        existing.setClosureType(request.getClosureType());
        existing.setReason(request.getReason());
        existing.setCustomerMessage(request.getCustomerMessage());

        return closureRepository.save(existing);
    }

    @Transactional
    public void removeClosure(Long id) {

        BusinessClosure closure = closureRepository
                .findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Business closure not found."));

        closure.setActive(false);

        closureRepository.save(closure);
    }

    @Transactional
    public BusinessSettings updateOrderingStatus(
            boolean acceptingOrders, String message) {

        validateMessage(message);

        BusinessSettings settings = getSettings();

        settings.setAcceptingOrders(acceptingOrders);

        settings.setClosureMessage(
                acceptingOrders ? null : message);

        return settingsRepository.save(settings);
    }

    private boolean matchesClosure(
            BusinessClosure closure,
            LocalDate date,
            LocalTime time) {

        if (date.isBefore(closure.getStartDate())
                || date.isAfter(closure.getEndDate())) {

            return false;
        }

        if (closure.getStartTime() == null
                || closure.getEndTime() == null) {

            return true;
        }

        if (date.equals(closure.getStartDate())
                && time.isBefore(closure.getStartTime())) {

            return false;
        }

        if (date.equals(closure.getEndDate())
                && !time.isBefore(closure.getEndTime())) {

            return false;
        }

        return true;
    }

    private List<BusinessClosure> activeClosures(
            LocalDate date, LocalTime time) {

        return closureRepository
                .findByActiveTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                        date, date)
                .stream()
                .filter(closure -> matchesClosure(
                        closure, date, time))
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean isFulfilmentAvailable(
            LocalDate date, LocalTime time) {

        if (date == null || time == null) {
            return false;
        }

        if (!activeClosures(date, time).isEmpty()) {
            return false;
        }

        return hoursRepository
                .findByDayOfWeek(date.getDayOfWeek())
                .map(hours -> {

                    if (hours.isClosed()
                            || hours.getOpeningTime() == null
                            || hours.getClosingTime() == null
                            || time.isBefore(hours.getOpeningTime())
                            || !time.isBefore(hours.getClosingTime())) {

                        return false;
                    }

                    if (hours.getBreakStartTime() != null
                            && hours.getBreakEndTime() != null
                            && !time.isBefore(hours.getBreakStartTime())
                            && time.isBefore(hours.getBreakEndTime())) {

                        return false;
                    }

                    return true;
                })
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public boolean isFulfilmentAvailable(
            LocalDate date,
            LocalTime time,
            String orderMethod) {

        if (!isFulfilmentAvailable(date, time)) {
            return false;
        }

        BusinessSettings settings = getSettings();

        LocalTime start;
        LocalTime end;
        int interval;

        if ("Pickup".equalsIgnoreCase(orderMethod)) {

            if (!settings.isPickupEnabled()) {
                return false;
            }

            start = settings.getPickupStartTime();
            end = settings.getPickupEndTime();
            interval = settings.getPickupSlotMinutes();

        } else if ("GTA Delivery".equalsIgnoreCase(orderMethod)
                || "Delivery".equalsIgnoreCase(orderMethod)) {

            if (!settings.isDeliveryEnabled()) {
                return false;
            }

            start = settings.getDeliveryStartTime();
            end = settings.getDeliveryEndTime();
            interval = settings.getDeliverySlotMinutes();

        } else {

            return false;
        }

        if (start == null || end == null
                || interval <= 0
                || time.isBefore(start)
                || time.isAfter(end)) {

            return false;
        }

        long seconds = Duration.between(start, time).getSeconds();

        if (seconds % (interval * 60L) != 0
                || time.getNano() != 0) {

            return false;
        }

        ZonedDateTime now = ZonedDateTime.now(
                ZoneId.of(settings.getTimeZone()));

        ZonedDateTime requested = ZonedDateTime.of(
                date, time, ZoneId.of(settings.getTimeZone()));

        return !requested.isBefore(
                now.plusMinutes(settings.getPreparationMinutes()));
    }

    @Transactional
    public BusinessSettings updateFulfilmentSettings(
            BusinessSettings request) {

        validateSchedule(
                request.getPickupStartTime(),
                request.getPickupEndTime(),
                request.getPickupSlotMinutes(),
                "Pickup");

        validateSchedule(
                request.getDeliveryStartTime(),
                request.getDeliveryEndTime(),
                request.getDeliverySlotMinutes(),
                "Delivery");

        if (request.getPreparationMinutes() < 0
                || request.getPreparationMinutes() > 10080) {

            throw new IllegalArgumentException(
                    "Enter a valid preparation time.");
        }

        BusinessSettings settings = getSettings();

        settings.setPickupEnabled(request.isPickupEnabled());
        settings.setDeliveryEnabled(request.isDeliveryEnabled());

        settings.setPickupStartTime(request.getPickupStartTime());
        settings.setPickupEndTime(request.getPickupEndTime());

        settings.setDeliveryStartTime(request.getDeliveryStartTime());
        settings.setDeliveryEndTime(request.getDeliveryEndTime());

        settings.setPickupSlotMinutes(request.getPickupSlotMinutes());
        settings.setDeliverySlotMinutes(request.getDeliverySlotMinutes());

        settings.setPreparationMinutes(request.getPreparationMinutes());

        settings.setPickupInstructions(validateText(
                request.getPickupInstructions(),
                500,
                "Pickup instructions"));

        settings.setDeliveryInstructions(validateText(
                request.getDeliveryInstructions(),
                1000,
                "Delivery instructions"));

        return settingsRepository.save(settings);
    }

    @Transactional
    public BusinessSettings updateBulkOrderSettings(
            Boolean enabled, Integer minimumQuantity,
            Integer maximumQuantity, Integer advanceNoticeHours,
            Boolean pickupEnabled, Boolean deliveryEnabled) {

        if (enabled == null || minimumQuantity == null
                || maximumQuantity == null || advanceNoticeHours == null
                || pickupEnabled == null || deliveryEnabled == null) {
            throw new IllegalArgumentException("All bulk order settings are required.");
        }

        if (minimumQuantity < 13 || maximumQuantity < minimumQuantity
                || maximumQuantity > 1000) {
            throw new IllegalArgumentException(
                    "Bulk quantities must be between 13 and 1000, with maximum at least minimum.");
        }

        if (advanceNoticeHours < 24 || advanceNoticeHours > 8760) {
            throw new IllegalArgumentException(
                    "Bulk advance notice must be between 24 and 8760 hours.");
        }

        if (enabled && !pickupEnabled && !deliveryEnabled) {
            throw new IllegalArgumentException(
                    "Enable at least one bulk fulfilment method.");
        }

        BusinessSettings settings = getSettings();
        settings.setBulkOrdersEnabled(enabled);
        settings.setBulkMinimumQuantity(minimumQuantity);
        settings.setBulkMaximumQuantity(maximumQuantity);
        settings.setBulkAdvanceNoticeHours(advanceNoticeHours);
        settings.setBulkPickupEnabled(pickupEnabled);
        settings.setBulkDeliveryEnabled(deliveryEnabled);
        return settingsRepository.save(settings);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getBulkOrderSettings() {
        return bulkOrderInformation(getSettings());
    }

    private Map<String, Object> bulkOrderInformation(BusinessSettings settings) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("bulkOrdersEnabled", settings.isBulkOrdersEnabled());
        result.put("bulkMinimumQuantity", settings.getBulkMinimumQuantity());
        result.put("bulkMaximumQuantity", settings.getBulkMaximumQuantity());
        result.put("bulkAdvanceNoticeHours", settings.getBulkAdvanceNoticeHours());
        result.put("bulkPickupEnabled", settings.isBulkPickupEnabled());
        result.put("bulkDeliveryEnabled", settings.isBulkDeliveryEnabled());
        result.put("bulkPickupAvailable", settings.isBulkOrdersEnabled()
                && settings.isPickupEnabled() && settings.isBulkPickupEnabled());
        result.put("bulkDeliveryAvailable", settings.isBulkOrdersEnabled()
                && settings.isDeliveryEnabled() && settings.isBulkDeliveryEnabled());
        result.put("bulkDeliveryFee", settings.getDeliveryFee());
        result.put("bulkHstRate", settings.getHstRate());
        result.put("onlineCardEnabled", settings.isOnlineCardEnabled());
        result.put("payAtPickupEnabled", settings.isPayAtPickupEnabled());
        return result;
    }

    @Transactional(readOnly = true)
    public void validateNewBulkOrder(int quantity, LocalDate date,
            LocalTime time, String orderMethod) {
        BusinessSettings settings = getSettings();
        if (!settings.isBulkOrdersEnabled()) {
            throw new IllegalArgumentException("Bulk orders are currently unavailable.");
        }
        if (quantity < settings.getBulkMinimumQuantity()
                || quantity > settings.getBulkMaximumQuantity()) {
            throw new IllegalArgumentException("Bulk quantity must be between "
                    + settings.getBulkMinimumQuantity() + " and "
                    + settings.getBulkMaximumQuantity() + ".");
        }
        if ("Pickup".equalsIgnoreCase(orderMethod)) {
            if (!settings.isBulkPickupEnabled()) {
                throw new IllegalArgumentException("Bulk pickup is unavailable.");
            }
        } else if ("GTA Delivery".equalsIgnoreCase(orderMethod)
                || "Delivery".equalsIgnoreCase(orderMethod)) {
            if (!settings.isBulkDeliveryEnabled()) {
                throw new IllegalArgumentException("Bulk delivery is unavailable.");
            }
        } else {
            throw new IllegalArgumentException("Select a valid fulfilment method.");
        }
        if (date == null || time == null) {
            throw new IllegalArgumentException("Date and time are required.");
        }
        ZoneId zone = ZoneId.of(settings.getTimeZone());
        if (ZonedDateTime.of(date, time, zone).isBefore(
                ZonedDateTime.now(zone).plusHours(settings.getBulkAdvanceNoticeHours()))) {
            throw new IllegalArgumentException("Bulk orders require at least "
                    + settings.getBulkAdvanceNoticeHours() + " hours of advance notice.");
        }
        validateNewOrder(date, time, orderMethod);
    }

    private void validateSchedule(
            LocalTime start,
            LocalTime end,
            int interval,
            String name) {

        if (start == null || end == null
                || !end.isAfter(start)) {

            throw new IllegalArgumentException(
                    name + " requires valid start and end times.");
        }

        if (interval < 5 || interval > 120) {

            throw new IllegalArgumentException(
                    name + " slot interval must be between 5 and 120 minutes.");
        }

        if (start.getSecond() != 0
                || end.getSecond() != 0
                || start.getNano() != 0
                || end.getNano() != 0) {

            throw new IllegalArgumentException(
                    name + " schedule must use whole minutes.");
        }

        if (Duration.between(start, end).toMinutes() < interval) {

            throw new IllegalArgumentException(
                    name + " schedule is shorter than its slot interval.");
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getBusinessStatus() {

        BusinessSettings settings = getSettings();

        ZonedDateTime now = ZonedDateTime.now(
                ZoneId.of(settings.getTimeZone()));

        List<BusinessClosure> closures = activeClosures(
                now.toLocalDate(), now.toLocalTime());

        boolean scheduledClosure = !closures.isEmpty();

        boolean currentlyOpen = isFulfilmentAvailable(
                now.toLocalDate(), now.toLocalTime());

        boolean acceptingOrders =
                settings.isAcceptingOrders()
                && !scheduledClosure
                && (settings.isPickupEnabled()
                    || settings.isDeliveryEnabled());

        String message;

        if (!settings.isAcceptingOrders()) {

            message = settings.getClosureMessage() == null
                    || settings.getClosureMessage().isBlank()
                    ? "The business is temporarily not accepting orders."
                    : settings.getClosureMessage();

        } else if (scheduledClosure) {

            message = closures.stream()
                    .map(BusinessClosure::getCustomerMessage)
                    .filter(m -> m != null && !m.isBlank())
                    .findFirst()
                    .orElse("The business is temporarily closed.");

        } else if (!settings.isPickupEnabled()
                && !settings.isDeliveryEnabled()) {

            message = "Pickup and delivery are currently unavailable.";

        } else if (!currentlyOpen) {

            message = "The business is outside operating hours.";

        } else {

            message = "The business is open.";
        }

        return Map.of(
                "businessName", settings.getBusinessName(),
                "acceptingOrders", acceptingOrders,
                "currentlyOpen", currentlyOpen,
                "scheduledClosure", scheduledClosure,
                "timeZone", settings.getTimeZone(),
                "message", message);
    }

    private void validateClosure(BusinessClosure closure) {

        if (closure.getStartDate() == null
                || closure.getEndDate() == null) {

            throw new IllegalArgumentException(
                    "Closure start and end dates are required.");
        }

        if (closure.getEndDate().isBefore(
                closure.getStartDate())) {

            throw new IllegalArgumentException(
                    "End date cannot be before start date.");
        }

        if (closure.getReason() == null
                || closure.getReason().isBlank()) {

            throw new IllegalArgumentException(
                    "Closure reason is required.");
        }

        LocalTime start = closure.getStartTime();
        LocalTime end = closure.getEndTime();

        if ((start == null) != (end == null)) {

            throw new IllegalArgumentException(
                    "Both closure times are required.");
        }

        if (start != null && end != null
                && closure.getStartDate().equals(closure.getEndDate())
                && !end.isAfter(start)) {

            throw new IllegalArgumentException(
                    "Closure end time must be after start time.");
        }

        closure.setClosureType(validateText(
                closure.getClosureType(), 100, "Closure type"));

        validateMessage(closure.getReason());
        validateMessage(closure.getCustomerMessage());
    }

    private void validateMessage(String message) {

        if (message != null && message.length() > 1000) {

            throw new IllegalArgumentException(
                    "Message cannot exceed 1000 characters.");
        }
    }

    @Transactional(readOnly = true)
    public void validateNewOrder(
            LocalDate date, LocalTime time) {

        Map<String, Object> status = getBusinessStatus();

        if (!Boolean.TRUE.equals(status.get("acceptingOrders"))) {

            throw new IllegalArgumentException(
                    status.get("message").toString());
        }

        if (!isFulfilmentAvailable(date, time, "Pickup")
                && !isFulfilmentAvailable(date, time, "GTA Delivery")) {

            throw new IllegalArgumentException(
                    "The selected pickup or delivery date and time are unavailable.");
        }
    }

    @Transactional(readOnly = true)
    public void validateNewOrder(
            LocalDate date,
            LocalTime time,
            String orderMethod) {

        Map<String, Object> status = getBusinessStatus();

        if (!Boolean.TRUE.equals(status.get("acceptingOrders"))) {

            throw new IllegalArgumentException(
                    status.get("message").toString());
        }

        if (!isFulfilmentAvailable(date, time, orderMethod)) {

            throw new IllegalArgumentException(
                    "The selected pickup or delivery date and time are unavailable.");
        }
    }

    @Transactional
    public BusinessSettings updateContactInformation(
            BusinessSettings request) {

        BusinessSettings settings = getSettings();

        String name = validateText(
                request.getBusinessName(), 100, "Business name");

        if (name == null) {

            throw new IllegalArgumentException(
                    "Business name is required.");
        }

        String email = validateEmail(
                request.getEmail(), "Business email");

        String phone = validatePhone(
                request.getPhone(), "Business phone");

        String street = validateText(
                request.getStreet(), 255, "Street address");

        String unit = validateText(
                request.getUnit(), 50, "Unit number");

        String city = validateText(
                request.getCity(), 100, "City");

        String province = validateText(
                request.getProvince(), 100, "Province");

        String postalCode = validateText(
                request.getPostalCode(), 7, "Postal code");

        String country = validateText(
                request.getCountry(), 100, "Country");

        String address = validateText(
                request.getAddress(), 1000, "Address");

        boolean structuredAddress =
                street != null
                || unit != null
                || city != null
                || province != null
                || postalCode != null;

        if (structuredAddress) {

            if (street == null || city == null
                    || province == null || postalCode == null) {

                throw new IllegalArgumentException(
                        "Enter the complete business address.");
            }

            List<String> provinces = List.of(
                    "Ontario",
                    "Alberta",
                    "British Columbia",
                    "Manitoba",
                    "New Brunswick",
                    "Newfoundland and Labrador",
                    "Nova Scotia",
                    "Prince Edward Island",
                    "Quebec",
                    "Saskatchewan",
                    "Northwest Territories",
                    "Nunavut",
                    "Yukon");

            if (!provinces.contains(province)) {

                throw new IllegalArgumentException(
                        "Select a valid Canadian province or territory.");
            }

            postalCode = postalCode
                    .replaceAll("\\s", "")
                    .toUpperCase(Locale.ROOT);

            if (!postalCode.matches(
                    "^[ABCEGHJ-NPRSTVXY]\\d[ABCEGHJ-NPRSTV-Z]\\d[ABCEGHJ-NPRSTV-Z]\\d$")) {

                throw new IllegalArgumentException(
                        "Enter a valid Canadian postal code.");
            }

            postalCode = postalCode.substring(0, 3)
                    + " "
                    + postalCode.substring(3);

            country = "Canada";

            address = String.join(", ",
                    street,
                    unit == null ? "" : "Unit " + unit,
                    city,
                    province,
                    postalCode,
                    country)
                    .replace(", , ", ", ");

            address = validateText(
                    address, 1000, "Address");

            settings.setStreet(street);
            settings.setUnit(unit);
            settings.setCity(city);
            settings.setProvince(province);
            settings.setPostalCode(postalCode);
            settings.setCountry(country);

        } else if (address != null
                && !address.equals(settings.getAddress())) {

            settings.setStreet(null);
            settings.setUnit(null);
            settings.setCity(null);
            settings.setProvince(null);
            settings.setPostalCode(null);
            settings.setCountry("Canada");
        }

        settings.setBusinessName(name);
        settings.setEmail(email);
        settings.setPhone(phone);
        settings.setAddress(address);

        settings.setWebsiteUrl(
                validateUrl(request.getWebsiteUrl()));

        settings.setInstagramUrl(
                validateUrl(request.getInstagramUrl()));

        settings.setFacebookUrl(
                validateUrl(request.getFacebookUrl()));

        settings.setMapUrl(
                validateUrl(request.getMapUrl()));

        settings.setTiktokUrl(
                validateUrl(request.getTiktokUrl()));

        settings.setOtherSocialUrl(
                validateUrl(request.getOtherSocialUrl()));

        settings.setPickupInstructions(
                validateText(
                        request.getPickupInstructions(),
                        500,
                        "Pickup instructions"));

        settings.setSupportEmail(
                validateEmail(
                        request.getSupportEmail(),
                        "Customer support email"));

        settings.setSupportPhone(
                validatePhone(
                        request.getSupportPhone(),
                        "Customer support phone"));

        settings.setContactMessage(
                validateText(
                        request.getContactMessage(),
                        500,
                        "Customer contact message"));

        return settingsRepository.save(settings);
    }

    private String validateEmail(
            String value, String fieldName) {

        value = validateText(value, 255, fieldName);

        if (value != null
                && !value.matches(
                        "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            throw new IllegalArgumentException(
                    "Invalid "
                    + fieldName.toLowerCase(Locale.ROOT)
                    + ".");
        }

        return value;
    }

    private String validatePhone(
            String value, String fieldName) {

        value = validateText(value, 50, fieldName);

        if (value != null) {

            String digits = value.replaceAll("\\D", "");

            if (!value.matches("[+0-9() .-]{7,50}")
                    || digits.length() < 10
                    || digits.length() > 15) {

                throw new IllegalArgumentException(
                        "Invalid "
                        + fieldName.toLowerCase(Locale.ROOT)
                        + ".");
            }
        }

        return value;
    }

    @Transactional
    public BusinessSettings updateAboutBusiness(
            String aboutBusiness) {

        BusinessSettings settings = getSettings();

        settings.setAboutBusiness(validateText(
                aboutBusiness, 5000, "About business"));

        return settingsRepository.save(settings);
    }

    @Transactional
    public BusinessSettings updateBusinessName(
            String businessName) {

        String name = validateText(
                businessName, 255, "Business name");

        if (name == null) {

            throw new IllegalArgumentException(
                    "Business name is required.");
        }

        BusinessSettings settings = getSettings();

        settings.setBusinessName(name);

        return settingsRepository.save(settings);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPublicInformation() {

        BusinessSettings settings = getSettings();

        Map<String, Object> information =
                new LinkedHashMap<>();

        information.put(
                "businessName", settings.getBusinessName());

        information.put("email", settings.getEmail());
        information.put("phone", settings.getPhone());
        information.put("address", settings.getAddress());

        information.put("street", settings.getStreet());
        information.put("unit", settings.getUnit());
        information.put("city", settings.getCity());
        information.put("province", settings.getProvince());
        information.put("postalCode", settings.getPostalCode());
        information.put("country", settings.getCountry());

        information.put("mapUrl", settings.getMapUrl());

        information.put(
                "pickupInstructions",
                settings.getPickupInstructions());

        information.put(
                "deliveryInstructions",
                settings.getDeliveryInstructions());

        information.put(
                "supportEmail",
                settings.getSupportEmail());

        information.put(
                "supportPhone",
                settings.getSupportPhone());

        information.put(
                "contactMessage",
                settings.getContactMessage());

        information.put(
                "aboutBusiness", settings.getAboutBusiness());

        information.put("logoUrl", settings.getLogoUrl());

        information.put(
                "instagramUrl", settings.getInstagramUrl());

        information.put(
                "facebookUrl", settings.getFacebookUrl());

        information.put(
                "websiteUrl", settings.getWebsiteUrl());

        information.put(
                "tiktokUrl", settings.getTiktokUrl());

        information.put(
                "otherSocialUrl", settings.getOtherSocialUrl());

        information.put(
                "pickupEnabled", settings.isPickupEnabled());

        information.put(
                "deliveryEnabled", settings.isDeliveryEnabled());

        information.put(
                "pickupStartTime", settings.getPickupStartTime());

        information.put(
                "pickupEndTime", settings.getPickupEndTime());

        information.put(
                "deliveryStartTime", settings.getDeliveryStartTime());

        information.put(
                "deliveryEndTime", settings.getDeliveryEndTime());

        information.put(
                "pickupSlotMinutes", settings.getPickupSlotMinutes());

        information.put(
                "deliverySlotMinutes", settings.getDeliverySlotMinutes());

        information.put(
                "preparationMinutes", settings.getPreparationMinutes());

        information.put(
                "timeZone", settings.getTimeZone());

        information.put(
                "deliveryFee", settings.getDeliveryFee());

        information.put(
                "hstRate", settings.getHstRate());

        information.putAll(bulkOrderInformation(settings));

        information.putAll(
                presentationInformation(settings));

        return information;
    }

    private String validateText(
            String value, int maxLength, String fieldName) {

        if (value == null || value.isBlank()) {

            return null;
        }

        value = value.trim();

        if (value.length() > maxLength) {

            throw new IllegalArgumentException(
                    fieldName + " cannot exceed "
                    + maxLength + " characters.");
        }

        return value;
    }

    private String validateUrl(String value) {

        value = validateText(value, 255, "URL");

        if (value == null) {

            return null;
        }

        URI uri;

        try {

            uri = URI.create(value);

        } catch (IllegalArgumentException exception) {

            throw new IllegalArgumentException(
                    "Invalid website or social media URL.");
        }

        if (uri.getHost() == null
                || uri.getUserInfo() != null
                || (!"https".equalsIgnoreCase(uri.getScheme())
                && !"http".equalsIgnoreCase(uri.getScheme()))) {

            throw new IllegalArgumentException(
                    "URL must be a valid HTTP or HTTPS address.");
        }

        return value;
    }

    @Transactional
    public BusinessSettings updateLogo(String logoUrl) {

        if (logoUrl == null
                || !logoUrl.matches(
                        "^/images/products/[a-fA-F0-9-]+\\.png$")) {

            throw new IllegalArgumentException(
                    "Invalid business logo URL.");
        }

        BusinessSettings settings = getSettings();

        settings.setLogoUrl(logoUrl);

        return settingsRepository.save(settings);
    }

    @Transactional
    public BusinessSettings removeLogo() {

        BusinessSettings settings = getSettings();

        settings.setLogoUrl(null);

        return settingsRepository.save(settings);
    }

    @Transactional
    public BusinessSettings updatePaymentMethods(
            Boolean onlineCard,
            Boolean payAtPickup) {

        if (onlineCard == null || payAtPickup == null) {

            throw new IllegalArgumentException(
                    "Both payment method settings are required.");
        }

        if (!onlineCard && !payAtPickup) {

            throw new IllegalArgumentException(
                    "At least one payment method must remain enabled.");
        }

        BusinessSettings settings = getSettings();

        settings.setOnlineCardEnabled(onlineCard);
        settings.setPayAtPickupEnabled(payAtPickup);

        return settingsRepository.save(settings);
    }

    @Transactional
    public BusinessSettings updateAboutContent(
            Map<String, String> input) {

        BusinessSettings s = getSettings();

        if (input.containsKey("ownerName")) {

            s.setOwnerName(validateText(
                    input.get("ownerName"), 100, "Owner name"));
        }

        if (input.containsKey("ownerTitle")) {

            s.setOwnerTitle(validateText(
                    input.get("ownerTitle"), 150, "Owner title"));
        }

        if (input.containsKey("ownerIntroduction")) {

            s.setOwnerIntroduction(validateText(
                    input.get("ownerIntroduction"),
                    3000, "Owner introduction"));
        }

        if (input.containsKey("aboutHeading")) {

            s.setAboutHeading(validateText(
                    input.get("aboutHeading"),
                    150, "About heading"));
        }

        if (input.containsKey("businessDescription")) {

            s.setAboutBusiness(validateText(
                    input.get("businessDescription"),
                    3000, "Business description"));

        } else if (input.containsKey("aboutBusiness")) {

            s.setAboutBusiness(validateText(
                    input.get("aboutBusiness"),
                    5000, "About business"));
        }

        if (input.containsKey("businessHistory")) {

            s.setBusinessHistory(validateText(
                    input.get("businessHistory"),
                    3000, "Business history"));
        }

        if (input.containsKey("establishedYear")) {

            String year = validateText(
                    input.get("establishedYear"),
                    4, "Established year");

            if (year != null
                    && (!year.matches("\\d{4}")
                    || Integer.parseInt(year) < 1900
                    || Integer.parseInt(year)
                    > Year.now().getValue())) {

                throw new IllegalArgumentException(
                        "Invalid established year.");
            }

            s.setEstablishedYear(year);
        }

        if (input.containsKey("tagline")) {

            s.setTagline(validateText(
                    input.get("tagline"), 150, "Tagline"));
        }

        if (input.containsKey("mission")) {

            s.setMission(validateText(
                    input.get("mission"), 2000, "Mission"));
        }

        if (input.containsKey("vision")) {

            s.setVision(validateText(
                    input.get("vision"), 2000, "Vision"));
        }

        if (input.containsKey("values")) {

            s.setValues(validateText(
                    input.get("values"), 2000, "Values"));
        }

        if (input.containsKey("customerMessage")) {

            s.setCustomerMessage(validateText(
                    input.get("customerMessage"),
                    1000, "Customer message"));
        }

        if (input.containsKey("ownerPhotoUrl")) {

            s.setOwnerPhotoUrl(
                    validatePublicPhoto(
                            input.get("ownerPhotoUrl")));
        }

        if (input.containsKey("ownerAlt")) {

            s.setOwnerAlt(validateText(
                    input.get("ownerAlt"),
                    200, "Owner alternative text"));
        }

        if (input.containsKey("businessPhotoUrl")) {

            s.setBusinessPhotoUrl(
                    validatePublicPhoto(
                            input.get("businessPhotoUrl")));
        }

        if (input.containsKey("businessAlt")) {

            s.setBusinessAlt(validateText(
                    input.get("businessAlt"),
                    200, "Business alternative text"));
        }

        return settingsRepository.save(s);
    }

    private String validatePublicPhoto(String value) {

        if (value == null || value.isBlank()) {

            return null;
        }

        if (!value.matches(
                "^/images/products/[a-fA-F0-9-]+\\.png$")) {

            throw new IllegalArgumentException(
                    "Invalid uploaded image URL.");
        }

        String fileName = value.substring(
                "/images/products/".length());

        if (!Files.isRegularFile(
                Paths.get("uploads", "products", fileName))) {

            throw new IllegalArgumentException(
                    "Uploaded image could not be found.");
        }

        return value;
    }

    @Transactional
    public BusinessSettings updateBrandingSettings(
            Map<String, String> input) {

        BusinessSettings s = getSettings();

        String primary = validatedColour(
                input.getOrDefault(
                        "primaryColour", s.getPrimaryColour()),
                "#f7df4f");

        String secondary = validatedColour(
                input.getOrDefault(
                        "secondaryColour", s.getSecondaryColour()),
                "#c72f4d");

        String background = validatedColour(
                input.getOrDefault(
                        "backgroundColour", s.getBackgroundColour()),
                "#eee5d1");

        String heading = validatedColour(
                input.getOrDefault(
                        "headingColour", s.getHeadingColour()),
                "#38284d");

        String text = validatedColour(
                input.getOrDefault(
                        "textColour", s.getTextColour()),
                "#4a2c25");

        String accent = validatedColour(
                input.getOrDefault(
                        "accentColour", s.getAccentColour()),
                "#d9c8eb");

        if (contrastRatio(text, background) < 4.5
                || contrastRatio("#ffffff", secondary) < 4.5
                || contrastRatio(heading, primary) < 3.0
                || contrastRatio(text, primary) < 4.5
                || contrastRatio(text, accent) < 4.5
                || contrastRatio(heading, background) < 3.0
                || contrastRatio(heading, accent) < 3.0) {

            throw new IllegalArgumentException(
                    "Selected brand colours do not meet "
                    + "the required readability and contrast.");
        }

        if (input.containsKey("businessName")) {

            String name = validateText(
                    input.get("businessName"),
                    255, "Business name");

            if (name == null) {

                throw new IllegalArgumentException(
                        "Business name is required.");
            }

            s.setBusinessName(name);
        }

        if (input.containsKey("logoAlt")) {

            s.setLogoAlt(validateText(
                    input.get("logoAlt"),
                    200, "Logo alternative text"));
        }

        s.setPrimaryColour(primary);
        s.setSecondaryColour(secondary);
        s.setBackgroundColour(background);
        s.setHeadingColour(heading);
        s.setTextColour(text);
        s.setAccentColour(accent);

        return settingsRepository.save(s);
    }

    private String validatedColour(
            String colour, String fallback) {

        if (colour == null) {

            return fallback;
        }

        if (!colour.matches("#[0-9a-fA-F]{6}")) {

            throw new IllegalArgumentException(
                    "Invalid hexadecimal colour.");
        }

        return colour.toLowerCase(Locale.ROOT);
    }

    private double contrastRatio(
            String first, String second) {

        double a = relativeLuminance(first);
        double b = relativeLuminance(second);

        return (Math.max(a, b) + 0.05)
                / (Math.min(a, b) + 0.05);
    }

    private double relativeLuminance(String colour) {

        int rgb = Integer.parseInt(
                colour.substring(1), 16);

        double red = linearColour(
                (rgb >> 16) & 255);

        double green = linearColour(
                (rgb >> 8) & 255);

        double blue = linearColour(rgb & 255);

        return 0.2126 * red
                + 0.7152 * green
                + 0.0722 * blue;
    }

    private double linearColour(int channel) {

        double value = channel / 255.0;

        return value <= 0.04045
                ? value / 12.92
                : Math.pow(
                        (value + 0.055) / 1.055, 2.4);
    }

    @Transactional
    public BusinessSettings restoreDefaultBranding() {

        BusinessSettings s = getSettings();

        s.setPrimaryColour("#f7df4f");
        s.setSecondaryColour("#c72f4d");
        s.setBackgroundColour("#eee5d1");
        s.setHeadingColour("#38284d");
        s.setTextColour("#4a2c25");
        s.setAccentColour("#d9c8eb");

        return settingsRepository.save(s);
    }

    private Map<String, Object> presentationInformation(
            BusinessSettings s) {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("ownerName", s.getOwnerName());
        result.put("ownerTitle", s.getOwnerTitle());
        result.put("ownerIntroduction", s.getOwnerIntroduction());
        result.put("ownerPhotoUrl", s.getOwnerPhotoUrl());
        result.put("ownerAlt", s.getOwnerAlt());

        result.put("aboutHeading", s.getAboutHeading());
        result.put("businessDescription", s.getAboutBusiness());
        result.put("businessHistory", s.getBusinessHistory());
        result.put("establishedYear", s.getEstablishedYear());
        result.put("tagline", s.getTagline());
        result.put("mission", s.getMission());
        result.put("vision", s.getVision());
        result.put("values", s.getValues());
        result.put("customerMessage", s.getCustomerMessage());
        result.put("businessPhotoUrl", s.getBusinessPhotoUrl());
        result.put("businessAlt", s.getBusinessAlt());

        result.put("logoAlt", s.getLogoAlt());

        result.put("primaryColour",
                validatedColour(s.getPrimaryColour(), "#f7df4f"));

        result.put("secondaryColour",
                validatedColour(s.getSecondaryColour(), "#c72f4d"));

        result.put("backgroundColour",
                validatedColour(s.getBackgroundColour(), "#eee5d1"));

        result.put("headingColour",
                validatedColour(s.getHeadingColour(), "#38284d"));

        result.put("textColour",
                validatedColour(s.getTextColour(), "#4a2c25"));

        result.put("accentColour",
                validatedColour(s.getAccentColour(), "#d9c8eb"));

        return result;
    }
}