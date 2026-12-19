package com.businessmanagementplateform.backend;

import com.businessmanagementplateform.backend.dto.AssignDeliveryRequest;
import com.businessmanagementplateform.backend.dto.CourierResponse;
import com.businessmanagementplateform.backend.dto.CreateOrderRequest;
import com.businessmanagementplateform.backend.dto.DeliveryResponse;
import com.businessmanagementplateform.backend.dto.OrderItemRequest;
import com.businessmanagementplateform.backend.entity.Category;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Product;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.enums.OrderStatus;
import com.businessmanagementplateform.backend.enums.RoleType;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.repository.RoleRepository;
import com.businessmanagementplateform.backend.service.DeliveryService;
import com.businessmanagementplateform.backend.service.OrderService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The life of a delivery against the real database (V17, queries, locks). Everything is rolled back. */
@SpringBootTest
@Transactional
class DeliveryFlowTest {

    @Autowired
    private DeliveryService deliveries;
    @Autowired
    private OrderService orders;
    @Autowired
    private RoleRepository roles;
    @Autowired
    private EntityManager em;

    private final String run = UUID.randomUUID().toString().substring(0, 8);

    private User user(String name, RoleType role) {
        User user = User.builder().firstName(name).lastName(run).email(name + "-" + run + "@test.tn").password("x")
                .role(roles.findByName(role).orElseThrow()).build();
        em.persist(user);
        return user;
    }

    private Long confirmedOrder(User manager, Customer customer, Product product) {
        Long id = orders.create(new CreateOrderRequest(customer.getId(),
                List.of(new OrderItemRequest(product.getId(), 2))), manager.getEmail()).id();
        orders.changeStatus(id, OrderStatus.CONFIRMED, manager.getEmail());
        return id;
    }

    @Test
    void aCourierSeesAndDeliversOnlyHisOrders() {
        User manager = user("manager", RoleType.MANAGER);
        User courier = user("livreur", RoleType.COURIER);
        User other = user("autre", RoleType.COURIER);
        Customer customer = Customer.builder().firstName("Sami").lastName("Test").email("sami-" + run + "@test.tn")
                .address("Tunis").build();
        em.persist(customer);
        Category category = Category.builder().name("Test " + run).build();
        em.persist(category);
        Product product = Product.builder().reference("T-" + run).name("Produit").category(category)
                .purchasePrice(new BigDecimal("5.000")).sellingPrice(new BigDecimal("10.000"))
                .quantity(10).minimumStock(0).build();
        em.persist(product);
        em.flush();

        Long undated = confirmedOrder(manager, customer, product);
        Long dated = confirmedOrder(manager, customer, product);
        Long foreign = confirmedOrder(manager, customer, product);
        deliveries.assign(undated, new AssignDeliveryRequest(courier.getId(), null, null, null, null));
        deliveries.assign(dated, new AssignDeliveryRequest(courier.getId(), null, null, LocalDate.of(2030, 1, 2), null));
        Long foreignDelivery = deliveries.assign(foreign,
                new AssignDeliveryRequest(other.getId(), null, null, null, null)).id();
        em.flush();
        em.clear();

        List<DeliveryResponse> open = deliveries.findAll(false, courier.getEmail(), PageRequest.of(0, 20)).content();
        // The one with a planned date comes first.
        assertThat(open).extracting(DeliveryResponse::orderId).containsExactly(dated, undated);
        assertThat(open.get(0).items()).hasSize(1);
        assertThatThrownBy(() -> deliveries.start(foreignDelivery, courier.getEmail()))
                .hasMessageContaining("not found");

        Long id = open.get(0).id();
        assertThatThrownBy(() -> deliveries.complete(id, "Sami", courier.getEmail()))
                .isInstanceOf(ConflictException.class);
        assertThat(deliveries.start(id, courier.getEmail()).startedAt()).isNotNull();
        DeliveryResponse done = deliveries.complete(id, "Sami", courier.getEmail());
        assertThat(done.status()).isEqualTo("DELIVERED");
        assertThat(done.deliveredAt()).isNotNull();
        em.clear();

        assertThat(deliveries.findAll(true, courier.getEmail(), PageRequest.of(0, 20)).content())
                .extracting(DeliveryResponse::recipientName).containsExactly("Sami");
        assertThat(deliveries.findAll(false, courier.getEmail(), PageRequest.of(0, 20)).content()).hasSize(1);
        assertThat(deliveries.couriers()).extracting(CourierResponse::id).contains(courier.getId(), other.getId());
    }
}
