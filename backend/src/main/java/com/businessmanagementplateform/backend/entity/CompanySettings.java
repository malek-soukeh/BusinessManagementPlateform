package com.businessmanagementplateform.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The seller printed on the documents (V29): a single row, of id 1. */
@Entity
@Table(name = "company_settings")
@Getter
@Setter
@NoArgsConstructor
public class CompanySettings extends BaseEntity {

    public static final short ID = 1;

    @Id
    private Short id = ID;

    @Column(length = 150)
    private String name;

    @Column(length = 255)
    private String address;

    @Column(name = "tax_number", length = 50)
    private String taxNumber;

    @Column(length = 20)
    private String phone;

    @Column(length = 255)
    private String email;

    @Column(name = "bank_account", length = 50)
    private String bankAccount;
}
