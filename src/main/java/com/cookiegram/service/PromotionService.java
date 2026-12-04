package com.cookiegram.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cookiegram.model.Product;
import com.cookiegram.model.Promotion;
import com.cookiegram.repository.ProductRepository;
import com.cookiegram.repository.PromotionRepository;

/**
 * Provides business logic for Cookiegram promotions
 * and flash sales.
 *
 * Supports promotion management, discount validation,
 * scheduled activation, product eligibility, and
 * discounted price calculation.
 *
 */
@Service
public class PromotionService {

    private final PromotionRepository promotionRepository;
    private final ProductRepository productRepository;

    private static final ZoneId BUSINESS_ZONE =
            ZoneId.of("America/Toronto");

    private static final Set<String> PROMOTION_TYPES =
            Set.of("PROMOTION", "FLASH_SALE");

    private static final Set<String> DISCOUNT_TYPES =
            Set.of("PERCENTAGE", "FIXED_AMOUNT");

    /**
     * Constructs the promotion service.
     *
     * @param promotionRepository repository for promotions
     * @param productRepository repository for products
     */
    public PromotionService(
            PromotionRepository promotionRepository,
            ProductRepository productRepository) {

        this.promotionRepository = promotionRepository;
        this.productRepository = productRepository;
    }

    /**
     * Retrieves all non-archived promotions.
     *
     * @return list of existing promotions
     */
    @Transactional(readOnly = true)
    public List<Promotion> getAllPromotions() {

        return promotionRepository
                .findByArchivedFalseOrderByCreatedAtDesc();
    }

    /**
     * Retrieves a promotion by its identifier.
     *
     * @param id promotion identifier
     * @return matching promotion
     * @throws IllegalArgumentException if not found
     */
    public Promotion getPromotionById(Long id) {

        return promotionRepository
                .findByIdAndArchivedFalse(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Promotion not found."));
    }

    /**
     * Creates a new promotion.
     *
     * @param promotion submitted promotion information
     * @return saved promotion
     * @throws IllegalArgumentException if information
     *         is invalid or the name already exists
     */
    @Transactional
    public Promotion addPromotion(Promotion promotion) {

        validatePromotion(promotion);

        if (promotionRepository
                .findByNameIgnoreCaseAndArchivedFalse(
                        promotion.getName()).isPresent()) {

            throw new IllegalArgumentException(
                    "A promotion with this name already exists.");
        }

        promotion.setId(null);
        promotion.setVersion(null);
        promotion.setArchived(false);

        LocalDateTime now =
                LocalDateTime.now(BUSINESS_ZONE);

        promotion.setCreatedAt(now);
        promotion.setUpdatedAt(now);

        return promotionRepository.save(promotion);
    }

    /**
     * Updates an existing promotion.
     *
     * Preserves its activation status and historical
     * creation timestamp.
     *
     * @param id promotion identifier
     * @param request updated promotion information
     * @return updated promotion
     */
    @Transactional
    public Promotion updatePromotion(
            Long id, Promotion request) {

        Promotion existing = getPromotionById(id);

        validatePromotion(request);

        boolean duplicate = promotionRepository
                .findByNameIgnoreCaseAndArchivedFalse(
                        request.getName())
                .filter(p -> !p.getId().equals(id))
                .isPresent();

        if (duplicate) {

            throw new IllegalArgumentException(
                    "A promotion with this name already exists.");
        }

        existing.setName(request.getName());
        existing.setDescription(request.getDescription());
        existing.setPromotionType(request.getPromotionType());
        existing.setDiscountType(request.getDiscountType());
        existing.setDiscountValue(request.getDiscountValue());
        existing.setStartDateTime(request.getStartDateTime());
        existing.setEndDateTime(request.getEndDateTime());
        existing.setAllProducts(request.isAllProducts());

        existing.setProductIds(
                new HashSet<>(request.getProductIds()));

        return promotionRepository.save(existing);
    }

    /**
     * Activates or deactivates a promotion.
     *
     * Activated future promotions become effective
     * automatically when their start time is reached.
     *
     * @param id promotion identifier
     * @param active requested activation status
     * @return updated promotion
     * @throws IllegalArgumentException if an expired
     *         promotion is being activated
     */
    @Transactional
    public Promotion updateActivation(
            Long id, boolean active) {

        Promotion promotion = getPromotionById(id);

        if (active) {

            validatePromotion(promotion);

            if (!promotion.getEndDateTime().isAfter(
                    LocalDateTime.now(BUSINESS_ZONE))) {

                throw new IllegalArgumentException(
                        "An expired promotion cannot be activated.");
            }
        }

        promotion.setActive(active);

        return promotionRepository.save(promotion);
    }

    /**
     * Archives a promotion instead of permanently
     * deleting its database record.
     *
     * @param id promotion identifier
     */
    @Transactional
    public void removePromotion(Long id) {

        Promotion promotion = getPromotionById(id);

        promotion.setActive(false);
        promotion.setArchived(true);

        promotionRepository.save(promotion);
    }

    /**
     * Retrieves currently valid customer promotions.
     *
     * @return list of active and unexpired promotions
     */
    @Transactional(readOnly = true)
    public List<Promotion> getCurrentPromotions() {

        return promotionRepository.findCurrentPromotions(
                LocalDateTime.now(BUSINESS_ZONE));
    }

    /**
     * Represents the calculated promotional price.
     *
     * @param productId product identifier
     * @param originalPrice regular product price
     * @param discountAmount applied discount
     * @param finalPrice discounted product price
     * @param promotionId applied promotion identifier
     * @param promotionName applied promotion name
     */
    public record PriceDetails(
            Long productId,
            BigDecimal originalPrice,
            BigDecimal discountAmount,
            BigDecimal finalPrice,
            Long promotionId,
            String promotionName) {
    }

    /**
     * Calculates the best available promotional price
     * for a product.
     *
     * Multiple discounts are not combined. The promotion
     * providing the greatest savings is selected.
     *
     * @param productId product identifier
     * @return original price, discount, and final price
     */
    @Transactional(readOnly = true)
    public PriceDetails calculatePromotionalPrice(
            Long productId) {

        Product product = productRepository
                .findByIdAndArchivedFalse(productId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Product not found."));

        BigDecimal originalPrice = product.getPrice();

        BigDecimal bestDiscount = BigDecimal.ZERO;

        Promotion selectedPromotion = null;

        for (Promotion promotion : getCurrentPromotions()) {

            boolean applicable = promotion.isAllProducts()
                    || promotion.getProductIds().contains(productId);

            if (!applicable) {
                continue;
            }

            BigDecimal discount;

            if ("PERCENTAGE".equals(
                    promotion.getDiscountType())) {

                discount = originalPrice
                        .multiply(promotion.getDiscountValue())
                        .divide(new BigDecimal("100"),
                                2, RoundingMode.HALF_UP);

            } else {

                discount = promotion.getDiscountValue();
            }

            discount = discount.min(originalPrice)
                    .setScale(2, RoundingMode.HALF_UP);

            if (discount.compareTo(bestDiscount) > 0) {

                bestDiscount = discount;
                selectedPromotion = promotion;
            }
        }

        BigDecimal finalPrice =
                originalPrice.subtract(bestDiscount)
                    .setScale(2, RoundingMode.HALF_UP);

        return new PriceDetails(
                productId,
                originalPrice,
                bestDiscount,
                finalPrice,
                selectedPromotion == null
                        ? null : selectedPromotion.getId(),
                selectedPromotion == null
                        ? null : selectedPromotion.getName());
    }

    /**
     * Validates promotion information and eligible products.
     *
     * @param promotion promotion to validate
     * @throws IllegalArgumentException if submitted
     *         information is invalid
     */
    private void validatePromotion(Promotion promotion) {

        if (promotion.getName() == null
                || promotion.getName().isBlank()) {

            throw new IllegalArgumentException(
                    "Promotion name is required.");
        }

        promotion.setName(promotion.getName().trim());

        if (promotion.getName().length() > 255) {

            throw new IllegalArgumentException(
                    "Promotion name is too long.");
        }

        if (promotion.getDescription() != null
                && promotion.getDescription().length() > 2000) {

            throw new IllegalArgumentException(
                    "Promotion description is too long.");
        }

        if (promotion.getPromotionType() == null
                || !PROMOTION_TYPES.contains(
                        promotion.getPromotionType())) {

            throw new IllegalArgumentException(
                    "Invalid promotion type.");
        }

        if (promotion.getDiscountType() == null
                || !DISCOUNT_TYPES.contains(
                        promotion.getDiscountType())) {

            throw new IllegalArgumentException(
                    "Invalid discount type.");
        }

        BigDecimal value = promotion.getDiscountValue();

        if (value == null
                || value.compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalArgumentException(
                    "Discount must be greater than zero.");
        }

        if (value.stripTrailingZeros().scale() > 2
                || value.compareTo(
                        new BigDecimal("99999999.99")) > 0) {

            throw new IllegalArgumentException(
                    "Invalid discount precision or amount.");
        }

        if ("PERCENTAGE".equals(
                promotion.getDiscountType())
                && value.compareTo(
                        new BigDecimal("100")) > 0) {

            throw new IllegalArgumentException(
                    "Percentage discount cannot exceed 100.");
        }

        if (promotion.getStartDateTime() == null
                || promotion.getEndDateTime() == null) {

            throw new IllegalArgumentException(
                    "Promotion start and end times are required.");
        }

        if (!promotion.getEndDateTime().isAfter(
                promotion.getStartDateTime())) {

            throw new IllegalArgumentException(
                    "Promotion end time must be after start time.");
        }

        if (promotion.isAllProducts()) {

            promotion.setProductIds(new HashSet<>());

        } else {

            if (promotion.getProductIds() == null
                    || promotion.getProductIds().isEmpty()) {

                throw new IllegalArgumentException(
                        "Select at least one applicable product.");
            }

            for (Long productId : promotion.getProductIds()) {

                if (productId == null
                        || productRepository
                            .findByIdAndArchivedFalse(productId)
                            .isEmpty()) {

                    throw new IllegalArgumentException(
                            "Invalid applicable product.");
                }
            }
        }
    }
}
