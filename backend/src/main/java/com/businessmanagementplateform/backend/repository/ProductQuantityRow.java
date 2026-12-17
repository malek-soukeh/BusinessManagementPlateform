package com.businessmanagementplateform.backend.repository;

/** A quantity per product (units sold, units promised to pending orders), read for every product at once. */
public interface ProductQuantityRow {
    Long getProductId();
    Long getQuantity();
}
