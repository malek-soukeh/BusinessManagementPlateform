package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.AdjustStockRequest;
import com.businessmanagementplateform.backend.dto.PageResponse;
import com.businessmanagementplateform.backend.dto.StockMovementResponse;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.StockMovement;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.StockMovementReason;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.mapper.StockMovementMapper;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.repository.StockMovementRepository;
import com.businessmanagementplateform.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.data.domain.PageRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.data.domain.Pageable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.data.domain.Sort;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StockService {

    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final UserRepository userRepository;
    private final StockMovementMapper stockMovementMapper;

    @Transactional
    public StockMovementResponse adjust(Long productId, AdjustStockRequest request, String userEmail) {
        Product product = getProduct(productId);
        User user = getUser(userEmail);

        int newQuantity = product.getQuantity() + request.quantityChange();
        if (newQuantity < 0) {
            throw new ConflictException(ErrorCode.INSUFFICIENT_STOCK, "Insufficient stock: available " + product.getQuantity()
                    + ", requested change " + request.quantityChange());
        }

        product.setQuantity(newQuantity);
        productRepository.saveAndFlush(product);

        StockMovement movement = StockMovement.builder()
                .product(product)
                .quantityChange(request.quantityChange())
                .quantityAfter(newQuantity)
                .reason(StockMovementReason.MANUAL_ADJUSTMENT)
                .note(request.note().trim())
                .createdBy(user)
                .build();

        return stockMovementMapper.toResponse(stockMovementRepository.save(movement));
    }

    @Transactional
    public void recordInitialStock(Product product, String userEmail) {
        int quantity = product.getQuantity();
        if (quantity <= 0) {
            return;
        }

        StockMovement movement = StockMovement.builder()
                .product(product)
                .quantityChange(quantity)
                .quantityAfter(quantity)
                .reason(StockMovementReason.INITIAL_STOCK)
                .note("Initial stock at product creation")
                .createdBy(getUser(userEmail))
                .build();

        stockMovementRepository.save(movement);
    }
    @Transactional
    public void applyOrderMovement(Product product, int quantityChange, StockMovementReason reason,
                                   Long orderId, String note, User user) {
        int newQuantity = product.getQuantity() + quantityChange;
        if (newQuantity < 0) {
            throw new ConflictException(ErrorCode.INSUFFICIENT_STOCK, "Insufficient stock for " + product.getReference()
                    + ": available " + product.getQuantity() + ", requested " + (-quantityChange));
        }

        product.setQuantity(newQuantity);
        productRepository.saveAndFlush(product);

        stockMovementRepository.save(StockMovement.builder()
                .product(product)
                .quantityChange(quantityChange)
                .quantityAfter(newQuantity)
                .reason(reason)
                .orderId(orderId)
                .note(note)
                .createdBy(user)
                .build());
    }

    /**
     * Puts goods received from a supplier in the stock and takes the weighted average cost: the units already in
     * stock at their cost, the new ones at the cost of the purchase order (D51).
     */
    @Transactional
    public void receive(Product product, int quantity, BigDecimal unitCost, Long purchaseOrderId, String note, User user) {
        int before = Math.max(product.getQuantity(), 0);
        BigDecimal cost = before == 0 || product.getPurchasePrice() == null ? unitCost
                : product.getPurchasePrice().multiply(BigDecimal.valueOf(before))
                .add(unitCost.multiply(BigDecimal.valueOf(quantity)))
                .divide(BigDecimal.valueOf(before + (long) quantity), 3, RoundingMode.HALF_UP);
        int after = product.getQuantity() + quantity;
        product.setQuantity(after);
        product.setPurchasePrice(cost.setScale(3, RoundingMode.HALF_UP));
        productRepository.saveAndFlush(product);

        stockMovementRepository.save(StockMovement.builder()
                .product(product)
                .quantityChange(quantity)
                .quantityAfter(after)
                .reason(StockMovementReason.PURCHASE_RECEIVED)
                .purchaseOrderId(purchaseOrderId)
                .note(note)
                .createdBy(user)
                .build());
    }

    @Transactional(readOnly = true)
    public PageResponse<StockMovementResponse> history(Long productId, Pageable pageable) {
        getProduct(productId);

        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));

        return PageResponse.from(
                stockMovementRepository.findByProductId(productId, newestFirst)
                        .map(stockMovementMapper::toResponse));
    }

    private Product getProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id " + id));
    }

    private User getUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}