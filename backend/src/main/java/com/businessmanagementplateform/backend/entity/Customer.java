package com.businessmanagementplateform.backend.entity;

import com.businessmanagementplateform.backend.enums.CustomerStatus;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;

@Entity
@Table(name = "customers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Customer extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    /** Optional (V22): without it, no reminder can be sent. */
    @Column(unique = true, length = 255)
    private String email;

    @Column(length = 20)
    private String phone;

    @Column(length = 255)
    private String address;

    @Column(length = 150)
    private String company;

    @Column(name = "tax_number", length = 50)
    private String taxNumber;

    /** The most the customer may owe at once (unpaid invoices); null: no limit (V16). */
    @Column(name = "credit_limit", precision = 14, scale = 3)
    private BigDecimal creditLimit;

    /** The single customer of the counter sales without a name (V18). */
    @Column(name = "walk_in", nullable = false)
    @Builder.Default
    private boolean walkIn = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private CustomerStatus status = CustomerStatus.ACTIVE;
}