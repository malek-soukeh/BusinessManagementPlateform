package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.RestockResponse;
import com.businessmanagementplateform.backend.dto.RestockResponse.Item;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.enums.ProductStatus;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.repository.ProductQuantityRow;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.enums.PurchaseOrderStatus;
import com.businessmanagementplateform.backend.repository.PurchaseOrderRepository;
import com.businessmanagementplateform.backend.repository.StockMovementRepository;
import com.businessmanagementplateform.backend.service.RestockCalculator.Suggestion;
import com.businessmanagementplateform.backend.service.RestockCalculator.Urgency;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Which products to order from the suppliers, how many, and how urgently (RestockCalculator). */
@Service
public class RestockService {

    static final int DEFAULT_DAYS = 90;
    static final int MIN_DAYS = 30;
    static final int MAX_DAYS = 365;

    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final Clock clock;
    private final int leadDays;
    private final int coverageDays;

    public RestockService(ProductRepository productRepository,
                          StockMovementRepository stockMovementRepository,
                          PurchaseOrderRepository purchaseOrderRepository,
                          Clock clock,
                          @Value("${app.restock.lead-days:7}") int leadDays,
                          @Value("${app.restock.coverage-days:30}") int coverageDays) {
        this.productRepository = productRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.clock = clock;
        this.leadDays = leadDays;
        this.coverageDays = coverageDays;
    }

    @Transactional(readOnly = true)
    public RestockResponse suggestions(Integer requestedDays) {
        int days = requestedDays == null ? DEFAULT_DAYS : requestedDays;
        if (days < MIN_DAYS || days > MAX_DAYS) {
            throw new InvalidRequestException(ErrorCode.INVALID_PARAMETER,
                    "Invalid value for parameter 'days': from " + MIN_DAYS + " to " + MAX_DAYS);
        }
        LocalDate today = LocalDate.now(clock);

        // Confirmations take units (negative), cancellations give them back: the opposite is what was sold.
        Map<Long, Long> sold = toMap(stockMovementRepository.orderMovementsSince(
                today.minusDays(days).atStartOfDay(clock.getZone()).toInstant()), -1);
        Map<Long, Long> pending = toMap(productRepository.pendingOrderQuantities(), 1);
        Map<Long, Long> incoming = toMap(purchaseOrderRepository.incomingQuantities(PurchaseOrderStatus.EXPECTED), 1);

        List<Item> items = new ArrayList<>();
        int critical = 0;
        int soon = 0;
        BigDecimal total = BigDecimal.ZERO.setScale(3);
        for (Product product : productRepository.findWithCategoryByStatus(ProductStatus.ACTIVE)) {
            long soldUnits = Math.max(sold.getOrDefault(product.getId(), 0L), 0);
            int pendingUnits = pending.getOrDefault(product.getId(), 0L).intValue();
            int incomingUnits = incoming.getOrDefault(product.getId(), 0L).intValue();
            Suggestion suggestion = RestockCalculator.compute(product.getQuantity(), pendingUnits, incomingUnits,
                    product.getMinimumStock(), soldUnits, days, leadDays, coverageDays);
            if (suggestion.urgency() == Urgency.OK) {
                continue;
            }
            if (suggestion.urgency() == Urgency.CRITICAL) {
                critical++;
            } else {
                soon++;
            }
            BigDecimal cost = product.getPurchasePrice().multiply(BigDecimal.valueOf(suggestion.suggestedQuantity()))
                    .setScale(3, RoundingMode.HALF_UP);
            total = total.add(cost);
            items.add(new Item(product.getId(), product.getReference(), product.getName(),
                    product.getCategory() == null ? null : product.getCategory().getName(),
                    product.getQuantity(), pendingUnits, suggestion.available(), incomingUnits, product.getMinimumStock(), soldUnits,
                    BigDecimal.valueOf(suggestion.averageDailySales()).setScale(2, RoundingMode.HALF_UP),
                    suggestion.daysLeft(),
                    suggestion.daysLeft() == null ? null : today.plusDays(suggestion.daysLeft()),
                    suggestion.urgency().name(), suggestion.suggestedQuantity(), product.getPurchasePrice(), cost));
        }

        items.sort(Comparator.comparing((Item item) -> !item.urgency().equals(Urgency.CRITICAL.name()))
                .thenComparing(Item::daysLeft, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Item::name));
        return new RestockResponse(days, leadDays, coverageDays, critical, soon, total, items);
    }

    private static Map<Long, Long> toMap(List<ProductQuantityRow> rows, int sign) {
        Map<Long, Long> map = new HashMap<>();
        for (ProductQuantityRow row : rows) {
            map.put(row.getProductId(), sign * (row.getQuantity() == null ? 0 : row.getQuantity()));
        }
        return map;
    }
}
