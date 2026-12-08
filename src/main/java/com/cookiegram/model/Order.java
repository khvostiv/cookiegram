package com.cookiegram.model;

import java.math.BigDecimal;
import jakarta.persistence.Column;
import java.time.LocalDate;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "orders")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String orderNumber;
    /** Stable product identifier; nullable only for historical orders. */
    private Long productId;
    /** Product name at purchase, retained for order history. */
    private String productName;
    /** Occasion selected at checkout; historical orders may have no value. */
    @Column(length = 150)
    private String occasion;
    private String icingColor;
    private String cookieMessage;
    private int quantity;
    private String orderMethod;
    
    private LocalDate requiredDate;
    private String requiredTime;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    private String status;
    private BigDecimal unitPrice;
    private BigDecimal deliveryFee;
    private Boolean pickupOnlinePaymentPending;
    
    // Payment information
    private String paymentMethod;
    private String paymentStatus;
    private BigDecimal subtotal;
    private BigDecimal hstAmount;
    private BigDecimal totalAmount;

    private String stripeSessionId;
    /**
     * Records when payment was confirmed by CookieGram.
     */
    private Instant paymentRecordedAt;

    @Column(unique = true)
    private String checkoutToken;

    // Delivery information
    private String deliveryStreet;
    private String deliveryUnit;
    private String deliveryCity;
    private String deliveryProvince;
    private String deliveryPostalCode;

    @Column(length = 1000)
    private String deliveryInstructions;

    // Gift information
    private boolean giftOrder;
    private String recipientName;
    private String recipientPhone;

    @Column(length = 500)
    private String giftMessage;

    @Column(length = 500)
    private String giftInstructions;
    
    @Column(precision = 10, scale = 2)
    private BigDecimal originalUnitPrice;

    @Column(precision = 10, scale = 2)
    private BigDecimal discountPerUnit;

    private Long appliedPromotionId;

    private String appliedPromotionName;
    
    @Column(length = 100)
    private String cancellationReason;

    @Column(length = 1000)
    private String cancellationComments;

    private Instant cancelledAt;

    private String cancelledBy;

    @Column(precision = 10, scale = 2)
    private BigDecimal refundAmount;

    private String refundStatus;

    private String stripeRefundId;

    @ManyToOne
    @JoinColumn(name = "customer_id")
    private Customer customer;

    // Staff assignments

    private Long bakerStaffId;

    private Long orderTakingStaffId;

    private Long deliveryStaffId;

    // Delivery tracking

    @Column(length = 100)
    private String deliveryIssueReason;

    @Column(length = 1000)
    private String deliveryIssueNotes;

    private Instant deliveredAt;
    
    // Getters and Setters

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public void setOrderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public String getIcingColor() {
        return icingColor;
    }

    public void setIcingColor(String icingColor) {
        this.icingColor = icingColor;
    }

    public String getCookieMessage() {
        return cookieMessage;
    }

    public void setCookieMessage(String cookieMessage) {
        this.cookieMessage = cookieMessage;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public String getOrderMethod() {
        return orderMethod;
    }

    public void setOrderMethod(String orderMethod) {
        this.orderMethod = orderMethod;
    }

    public LocalDate getRequiredDate() {
        return requiredDate;
    }

    public void setRequiredDate(LocalDate requiredDate) {
        this.requiredDate = requiredDate;
    }

    public String getRequiredTime() {
        return requiredTime;
    }

    public void setRequiredTime(String requiredTime) {
        this.requiredTime = requiredTime;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public BigDecimal getDeliveryFee() {
        return deliveryFee;
    }

    public void setDeliveryFee(BigDecimal deliveryFee) {
        this.deliveryFee = deliveryFee;
    }

    public Customer getCustomer() {
        return customer;
    }

    public void setCustomer(Customer customer) {
        this.customer = customer;
    }
}
