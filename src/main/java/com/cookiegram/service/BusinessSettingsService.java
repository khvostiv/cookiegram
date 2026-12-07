package com.cookiegram.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.BusinessSettings;
import com.cookiegram.model.BusinessHours;
import com.cookiegram.model.BusinessClosure;

import com.cookiegram.repository.BusinessSettingsRepository;
import com.cookiegram.repository.BusinessHoursRepository;
import com.cookiegram.repository.BusinessClosureRepository;

import java.net.URI;
import java.util.LinkedHashMap;

/**
 * Provides business settings and operating hours management
 * for Cookiegram.
 *
 * Supports weekly operating hours, scheduled closures,
 * temporary ordering restrictions, and business availability.
 *
 */
@Service
public class BusinessSettingsService {

    private final BusinessSettingsRepository settingsRepository;
    private final BusinessHoursRepository hoursRepository;
    private final BusinessClosureRepository closureRepository;

    /**
     * Constructs the business settings service.
     *
     * @param settingsRepository repository for business settings
     * @param hoursRepository repository for weekly operating hours
     * @param closureRepository repository for scheduled closures
     */
    public BusinessSettingsService(
            BusinessSettingsRepository settingsRepository,
            BusinessHoursRepository hoursRepository,
            BusinessClosureRepository closureRepository) {

        this.settingsRepository = settingsRepository;
        this.hoursRepository = hoursRepository;
        this.closureRepository = closureRepository;
    }

    /**
     * Retrieves the existing business settings.
     *
     * @return configured business settings
     * @throws IllegalStateException if business settings
     *         are missing or duplicated
     */
    public BusinessSettings getSettings() {

        List<BusinessSettings> settings =
                settingsRepository.findAll();

        if (settings.size() != 1) {

            throw new IllegalStateException(
                    "Exactly one business settings record "
                    + "must be configured.");
        }

        return settings.get(0);
    }

    /**
     * Retrieves the operating hours for all seven days.
     *
     * Unconfigured days are returned without saving
     * default hours to the database.
     *
     * @return weekly business operating hours
     */
    @Transactional(readOnly = true)
    public List<BusinessHours> getWeeklyHours() {

        return Arrays.stream(DayOfWeek.values())
                .map(day -> hoursRepository
                        .findByDayOfWeek(day)
                        .orElseGet(() -> new BusinessHours(
                                day, null, null, true)))
                .toList();
    }

    /**
     * Updates operating hours for a particular day.
     *
     * @param day the day of the week
     * @param request submitted operating hours
     * @return saved operating hours
     * @throws IllegalArgumentException if hours are invalid
     */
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

        BusinessHours hours = hoursRepository
                .findByDayOfWeek(day)
                .orElseGet(() -> new BusinessHours(
                        day, null, null, true));

        hours.setClosed(request.isClosed());

        hours.setOpeningTime(request.isClosed()
                ? null : request.getOpeningTime());

        hours.setClosingTime(request.isClosed()
                ? null : request.getClosingTime());

        return hoursRepository.save(hours);
    }

    /**
     * Retrieves active scheduled business closures.
     *
     * @return list of active closure records
     */
    public List<BusinessClosure> getClosures() {

        return closureRepository
                .findByActiveTrueOrderByStartDateAsc();
    }

    /**
     * Creates a scheduled business closure.
     *
     * @param closure submitted closure information
     * @return saved closure
     * @throws IllegalArgumentException if closure data is invalid
     */
    @Transactional
    public BusinessClosure addClosure(
            BusinessClosure closure) {

        validateClosure(closure);

        closure.setId(null);
        closure.setActive(true);

        return closureRepository.save(closure);
    }

    /**
     * Updates an existing scheduled closure.
     *
     * @param id closure identifier
     * @param request updated closure information
     * @return updated closure
     */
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
        existing.setReason(request.getReason());
        existing.setCustomerMessage(
                request.getCustomerMessage());

        return closureRepository.save(existing);
    }

    /**
     * Deactivates a scheduled closure while preserving
     * its historical record.
     *
     * @param id closure identifier
     */
    @Transactional
    public void removeClosure(Long id) {

        BusinessClosure closure = closureRepository
                .findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Business closure not found."));

        closure.setActive(false);

        closureRepository.save(closure);
    }

    /**
     * Updates whether the business accepts new orders.
     *
     * Existing orders are not modified.
     *
     * @param acceptingOrders whether ordering is enabled
     * @param message optional customer-facing message
     * @return updated business settings
     */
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

    /**
     * Determines whether a requested fulfilment date and time
     * are permitted by the configured business schedule.
     *
     * @param date requested fulfilment date
     * @param time requested fulfilment time
     * @return true if the business schedule permits fulfilment
     */
    @Transactional(readOnly = true)
    public boolean isFulfilmentAvailable(
            LocalDate date, LocalTime time) {

        if (date == null || time == null) {
            return false;
        }

        boolean scheduledClosure = !closureRepository
                .findByActiveTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                        date, date)
                .isEmpty();

        if (scheduledClosure) {
            return false;
        }

        return hoursRepository
                .findByDayOfWeek(date.getDayOfWeek())
                .map(hours -> !hours.isClosed()
                        && hours.getOpeningTime() != null
                        && hours.getClosingTime() != null
                        && !time.isBefore(hours.getOpeningTime())
                        && time.isBefore(hours.getClosingTime()))
                .orElse(true);
    }

    /**
     * Retrieves the current public business status.
     *
     * @return ordering and operating status information
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getBusinessStatus() {

        BusinessSettings settings = getSettings();

        ZonedDateTime now = ZonedDateTime.now(
                ZoneId.of(settings.getTimeZone()));

        boolean scheduledClosure = !closureRepository
                .findByActiveTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                        now.toLocalDate(), now.toLocalDate())
                .isEmpty();

        boolean currentlyOpen = isFulfilmentAvailable(
                now.toLocalDate(), now.toLocalTime());

        boolean acceptingOrders =
                settings.isAcceptingOrders()
                && !scheduledClosure;

        String message;

        if (!settings.isAcceptingOrders()) {

            message = settings.getClosureMessage() == null
                    || settings.getClosureMessage().isBlank()
                    ? "The business is temporarily not accepting orders."
                    : settings.getClosureMessage();

        } else if (scheduledClosure) {

            message = closureRepository
                    .findByActiveTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                            now.toLocalDate(), now.toLocalDate())
                    .stream()
                    .map(BusinessClosure::getCustomerMessage)
                    .filter(m -> m != null && !m.isBlank())
                    .findFirst()
                    .orElse("The business is temporarily closed.");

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

    /**
     * Validates scheduled closure information.
     *
     * @param closure closure information to validate
     * @throws IllegalArgumentException if closure data is invalid
     */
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

        validateMessage(closure.getReason());
        validateMessage(closure.getCustomerMessage());
    }

    /**
     * Validates the length of a business message.
     *
     * @param message message to validate
     * @throws IllegalArgumentException if the message is too long
     */
    private void validateMessage(String message) {

        if (message != null && message.length() > 1000) {

            throw new IllegalArgumentException(
                    "Message cannot exceed 1000 characters.");
        }
    }
    

	/**
	 * Validates whether the business is accepting new orders
	 * and whether the requested fulfilment schedule is available.
	 *
	 * Existing orders are not affected by this validation.
	 *
	 * @param date requested fulfilment date
	 * @param time requested fulfilment time
	 * @throws IllegalArgumentException if new orders are disabled
	 *         or the requested fulfilment schedule is unavailable
	 */
	@Transactional(readOnly = true)
	public void validateNewOrder(
	        LocalDate date, LocalTime time) {
	
	    Map<String, Object> status = getBusinessStatus();
	
	    if (!Boolean.TRUE.equals(status.get("acceptingOrders"))) {
	
	        throw new IllegalArgumentException(
	                status.get("message").toString());
	    }
	
	    if (!isFulfilmentAvailable(date, time)) {
	
	        throw new IllegalArgumentException(
	                "The selected pickup or delivery date "
	                + "and time are unavailable.");
	    }
	}
	

	/**
	 * Updates the public business contact information.
	 *
	 * @param request submitted contact information
	 * @return updated business settings
	 * @throws IllegalArgumentException if information is invalid
	 */
	@Transactional
	public BusinessSettings updateContactInformation(
	        BusinessSettings request) {
	
	    String email = validateText(
	            request.getEmail(), 255, "Email");
	
	    if (email != null
	            && !email.matches(
	                    "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
	
	        throw new IllegalArgumentException(
	                "Invalid email address.");
	    }
	
	    String phone = validateText(
	            request.getPhone(), 50, "Phone");
	
	    if (phone != null
	            && !phone.matches("[+0-9() .-]{7,50}")) {
	
	        throw new IllegalArgumentException(
	                "Invalid phone number.");
	    }
	
	    BusinessSettings settings = getSettings();
	
	    settings.setEmail(email);
	    settings.setPhone(phone);
	
	    settings.setAddress(validateText(
	            request.getAddress(), 1000, "Address"));
	
	    settings.setInstagramUrl(validateUrl(
	            request.getInstagramUrl()));
	
	    settings.setFacebookUrl(validateUrl(
	            request.getFacebookUrl()));
	
	    settings.setWebsiteUrl(validateUrl(
	            request.getWebsiteUrl()));
	
	    return settingsRepository.save(settings);
	}
	
	/**
	 * Updates the public About Business description.
	 *
	 * @param aboutBusiness the business description
	 * @return updated business settings
	 */
	@Transactional
	public BusinessSettings updateAboutBusiness(
	        String aboutBusiness) {
	
	    BusinessSettings settings = getSettings();
	
	    settings.setAboutBusiness(validateText(
	            aboutBusiness, 5000, "About business"));
	
	    return settingsRepository.save(settings);
	}
	
	/**
	 * Updates the public business name.
	 *
	 * @param businessName the updated business name
	 * @return updated business settings
	 * @throws IllegalArgumentException if the name is invalid
	 */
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
	
	/**
	 * Retrieves information intended for public display.
	 *
	 * Excludes internal payment configuration.
	 *
	 * @return public business information
	 */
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
	
	    information.put(
	            "aboutBusiness", settings.getAboutBusiness());
	
	    information.put("logoUrl", settings.getLogoUrl());
	
	    information.put(
	            "instagramUrl", settings.getInstagramUrl());
	
	    information.put(
	            "facebookUrl", settings.getFacebookUrl());
	
	    information.put(
	            "websiteUrl", settings.getWebsiteUrl());
	    
	    information.putAll(
	            presentationInformation(settings));
	
	    return information;
	}
	
	/**
	 * Validates and normalizes optional text information.
	 *
	 * @param value submitted text
	 * @param maxLength maximum permitted length
	 * @param fieldName name of the validated field
	 * @return normalized text or null
	 * @throws IllegalArgumentException if text is too long
	 */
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
	
	/**
	 * Validates public website and social media URLs.
	 *
	 * @param value submitted URL
	 * @return validated HTTP or HTTPS URL, or null
	 * @throws IllegalArgumentException if the URL is invalid
	 */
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
	

	/**
	 * Updates the business logo URL after a successful
	 * image upload.
	 *
	 * @param logoUrl URL of the uploaded business logo
	 * @return updated business settings
	 * @throws IllegalArgumentException if the logo URL is invalid
	 */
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
	
	/**
	 * Removes the current business logo from public display.
	 *
	 * @return updated business settings
	 */
	@Transactional
	public BusinessSettings removeLogo() {
	
	    BusinessSettings settings = getSettings();
	
	    settings.setLogoUrl(null);
	
	    return settingsRepository.save(settings);
	}
	
	/**
	 * Updates payment methods accepted for new orders.
	 *
	 * @param onlineCard whether online card payments are enabled
	 * @param payAtPickup whether pickup payments are enabled
	 * @return updated business settings
	 * @author Harleen Kaur
	 */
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
	
	/**
	 * Updates public About Cookiegram content.
	 *
	 * Preserves existing fields when they are omitted
	 * from the submitted request.
	 *
	 * @param input submitted public business content
	 * @return updated business settings
	 * @author Harleen Kaur
	 */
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
	                        > java.time.Year.now().getValue())) {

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

	/**
	 * Validates a previously uploaded public image URL.
	 *
	 * @param value submitted image URL
	 * @return validated image URL or null
	 */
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

	    java.nio.file.Path file =
	            java.nio.file.Paths.get(
	                "uploads", "products", fileName);

	    if (!java.nio.file.Files.isRegularFile(file)) {

	        throw new IllegalArgumentException(
	                "Uploaded image could not be found.");
	    }

	    return value;
	}

	/**
	 * Updates supported business branding settings.
	 *
	 * Validates colour values and accessibility contrast
	 * before saving.
	 *
	 * @param input submitted branding settings
	 * @return updated branding settings
	 * @author Harleen Kaur
	 */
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

	/**
	 * Validates a hexadecimal website colour.
	 *
	 * @param colour submitted colour
	 * @param fallback default colour
	 * @return validated hexadecimal value
	 */
	private String validatedColour(
	        String colour,
	        String fallback) {

	    if (colour == null) {

	        return fallback;
	    }

	    if (!colour.matches("#[0-9a-fA-F]{6}")) {

	        throw new IllegalArgumentException(
	                "Invalid hexadecimal colour.");
	    }

	    return colour.toLowerCase(java.util.Locale.ROOT);
	}

	/**
	 * Calculates the contrast ratio between two colours.
	 *
	 * @param first first colour
	 * @param second second colour
	 * @return contrast ratio
	 */
	private double contrastRatio(
	        String first,
	        String second) {

	    double a = relativeLuminance(first);
	    double b = relativeLuminance(second);

	    return (Math.max(a, b) + 0.05)
	            / (Math.min(a, b) + 0.05);
	}

	/**
	 * Calculates a colour's relative luminance.
	 *
	 * @param colour hexadecimal colour
	 * @return relative luminance
	 */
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

	/**
	 * Converts an RGB channel to linear colour.
	 *
	 * @param channel RGB channel
	 * @return linear colour value
	 */
	private double linearColour(int channel) {

	    double value = channel / 255.0;

	    return value <= 0.04045
	            ? value / 12.92
	            : Math.pow(
	                (value + 0.055) / 1.055, 2.4);
	}

	/**
	 * Restores Cookiegram's default brand colour palette.
	 *
	 * Existing logo and business information are preserved.
	 *
	 * @return restored colour settings
	 * @author Harleen Kaur
	 */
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

	/**
	 * Retrieves additional public About and branding information.
	 *
	 * @param s saved business settings
	 * @return customer-facing presentation settings
	 */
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
