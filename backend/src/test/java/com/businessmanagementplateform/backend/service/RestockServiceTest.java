package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.RestockResponse;
import com.businessmanagementplateform.backend.dto.RestockResponse.Item;
import com.businessmanagementplateform.backend.entity.Category;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.enums.ProductStatus;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.repository.ProductQuantityRow;
import com.businessmanagementplateform.backend.repository.ProductRepository;
import com.businessmanagementplateform.backend.repository.StockMovementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RestockServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-17T09:00:00Z"), ZoneId.of("Africa/Tunis"));

    @Mock
    private ProductRepository productRepository;
    @Mock
    private StockMovementRepository stockMovementRepository;
    @Mock
    private com.businessmanagementplateform.backend.repository.PurchaseOrderRepository purchaseOrderRepository;

    private RestockService service;

    @BeforeEach
    void setUp() {
        service = new RestockService(productRepository, stockMovementRepository, purchaseOrderRepository, CLOCK, 7, 30);
    }

    private static Product product(long id, String name, int stock, int minimum, String purchasePrice) {
        return Product.builder().taxRate(new BigDecimal("19.00")).id(id).reference("REF-" + id).name(name).quantity(stock).minimumStock(minimum)
                .purchasePrice(new BigDecimal(purchasePrice)).category(Category.builder().name("Informatique").build())
                .status(ProductStatus.ACTIVE).build();
    }

    private static ProductQuantityRow row(long productId, long quantity) {
        return new ProductQuantityRow() {
            public Long getProductId() { return productId; }
            public Long getQuantity() { return quantity; }
        };
    }

    @Test
    void suggestions_listTheProductsToOrder_theMostUrgentFirst_withTheirCost() {
        when(productRepository.findWithCategoryByStatus(ProductStatus.ACTIVE)).thenReturn(List.of(
                product(1, "Écran", 40, 5, "300"),       // 2 a day, 20 days left: soon
                product(2, "Laptop", 10, 0, "1500"),     // 2 a day, 5 days left: critical
                product(3, "Câble", 500, 5, "2"),        // plenty: left out
                product(4, "Souris", 30, 0, "10")));     // 35 promised to pending orders: critical
        // Since 18 September (90 days before), Tunis time.
        when(stockMovementRepository.orderMovementsSince(Instant.parse("2026-09-17T23:00:00Z")))
                .thenReturn(List.of(row(1, -180), row(2, -180), row(3, -90)));
        when(productRepository.pendingOrderQuantities()).thenReturn(List.of(row(4, 35)));

        RestockResponse response = service.suggestions(null);

        assertThat(response.periodDays()).isEqualTo(90);
        assertThat(response.criticalCount()).isEqualTo(2);
        assertThat(response.soonCount()).isEqualTo(1);
        assertThat(response.items()).extracting(Item::name).containsExactly("Laptop", "Souris", "Écran");

        Item laptop = response.items().get(0);
        assertThat(laptop.urgency()).isEqualTo("CRITICAL");
        assertThat(laptop.soldUnits()).isEqualTo(180);
        assertThat(laptop.averageDailySales()).isEqualByComparingTo("2.00");
        assertThat(laptop.daysLeft()).isEqualTo(5);
        assertThat(laptop.stockoutDate()).isEqualTo(LocalDate.of(2026, 12, 22));
        assertThat(laptop.suggestedQuantity()).isEqualTo(64);
        assertThat(laptop.estimatedCost()).isEqualByComparingTo("96000");
        assertThat(laptop.categoryName()).isEqualTo("Informatique");

        Item mouse = response.items().get(1);
        assertThat(mouse.pendingQuantity()).isEqualTo(35);
        assertThat(mouse.available()).isEqualTo(-5);
        assertThat(mouse.daysLeft()).isNull();

        // 64 x 1500 + 5 x 10 + 39 x 300
        assertThat(response.totalEstimatedCost()).isEqualByComparingTo("107750");
    }

    @Test
    void suggestions_refuseAPeriodOutOfBounds() {
        assertThatThrownBy(() -> service.suggestions(29)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service.suggestions(366)).isInstanceOf(InvalidRequestException.class);
    }
}
