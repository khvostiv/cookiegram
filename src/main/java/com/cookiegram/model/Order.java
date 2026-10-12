package com.cookiegram.model;

import java.math.BigDecimal;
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

    private String productName;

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
    
    @ManyToOne
    @JoinColumn(name = "customer_id")
    private Customer customer;

}