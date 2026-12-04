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

}
