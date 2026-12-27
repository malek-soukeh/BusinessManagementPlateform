package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.dto.SupplierRequest;
import com.businessmanagementplateform.backend.dto.SupplierResponse;
import com.businessmanagementplateform.backend.entity.Supplier;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.repository.SupplierRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** The suppliers: ADMIN and MANAGER only, like the purchase prices. */
@Service
@RequiredArgsConstructor
public class SupplierService {

    private final SupplierRepository supplierRepository;

    @Transactional(readOnly = true)
    public PageResponse<SupplierResponse> findAll(String q, Boolean active, Pageable pageable) {
        Specification<Supplier> spec = (root, query, cb) -> cb.conjunction();
        if (active != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("active"), active));
        }
        String term = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (!term.isEmpty()) {
            String like = "%" + term.replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), like),
                    cb.like(cb.lower(cb.coalesce(root.get("contactName"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.get("taxNumber"), "")), like)));
        }
        return PageResponse.from(supplierRepository.findAll(spec, pageable).map(SupplierService::toResponse));
    }

    @Transactional(readOnly = true)
    public SupplierResponse findById(Long id) {
        return toResponse(get(id));
    }

    @Transactional
    public SupplierResponse create(SupplierRequest request) {
        String taxNumber = clean(request.taxNumber());
        if (taxNumber != null && supplierRepository.existsByTaxNumberIgnoreCase(taxNumber)) {
            throw new ConflictException(ErrorCode.TAX_NUMBER_ALREADY_USED, "Tax number already in use: " + taxNumber);
        }
        Supplier supplier = new Supplier();
        fill(supplier, request, taxNumber);
        return toResponse(supplierRepository.saveAndFlush(supplier));
    }

    @Transactional
    public SupplierResponse update(Long id, SupplierRequest request) {
        Supplier supplier = get(id);
        String taxNumber = clean(request.taxNumber());
        if (taxNumber != null && supplierRepository.existsByTaxNumberIgnoreCaseAndIdNot(taxNumber, id)) {
            throw new ConflictException(ErrorCode.TAX_NUMBER_ALREADY_USED, "Tax number already in use: " + taxNumber);
        }
        fill(supplier, request, taxNumber);
        return toResponse(supplierRepository.saveAndFlush(supplier));
    }

    /** Kept with its purchase orders, but no new order can be made to it. */
    @Transactional
    public SupplierResponse setActive(Long id, boolean active) {
        Supplier supplier = get(id);
        supplier.setActive(active);
        return toResponse(supplierRepository.saveAndFlush(supplier));
    }

    Supplier get(Long id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id " + id));
    }

    static SupplierResponse toResponse(Supplier supplier) {
        return new SupplierResponse(supplier.getId(), supplier.getName(), supplier.getContactName(), supplier.getEmail(),
                supplier.getPhone(), supplier.getAddress(), supplier.getTaxNumber(), supplier.getNotes(), supplier.isActive(),
                supplier.getCreatedAt(), supplier.getUpdatedAt());
    }

    private static void fill(Supplier supplier, SupplierRequest request, String taxNumber) {
        supplier.setName(request.name().trim());
        supplier.setContactName(clean(request.contactName()));
        String email = clean(request.email());
        supplier.setEmail(email == null ? null : email.toLowerCase(Locale.ROOT));
        supplier.setPhone(clean(request.phone()));
        supplier.setAddress(clean(request.address()));
        supplier.setTaxNumber(taxNumber == null ? null : taxNumber.toUpperCase(Locale.ROOT));
        supplier.setNotes(clean(request.notes()));
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
