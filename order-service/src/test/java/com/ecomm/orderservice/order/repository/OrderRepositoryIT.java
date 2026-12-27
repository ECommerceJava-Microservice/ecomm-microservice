package com.ecomm.orderservice.order.repository;

import com.ecomm.orderservice.order.entity.Order;
import com.ecomm.orderservice.order.entity.OrderItem;
import com.ecomm.orderservice.order.entity.OrderStatus;
import com.ecomm.orderservice.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class OrderRepositoryIT {

    @Autowired
    private OrderRepository orderRepository;

    @Test
    void existsDelivered_shouldBeTrueOnlyForDeliveredOrdersWithThatProduct() {
        // given
        UUID userId = UUID.randomUUID();
        UUID deliveredProductId = UUID.randomUUID();
        UUID pendingProductId = UUID.randomUUID();

        saveOrder(userId, OrderStatus.DELIVERED, deliveredProductId);
        saveOrder(userId, OrderStatus.PENDING, pendingProductId);

        // when + then
        assertThat(orderRepository.existsByUserIdAndOrderStatusAndItemsProductId(
                userId, OrderStatus.DELIVERED, deliveredProductId)).isTrue();
        assertThat(orderRepository.existsByUserIdAndOrderStatusAndItemsProductId(
                userId, OrderStatus.DELIVERED, pendingProductId)).isFalse();
        assertThat(orderRepository.existsByUserIdAndOrderStatusAndItemsProductId(
                userId, OrderStatus.PENDING, deliveredProductId)).isFalse();
        assertThat(orderRepository.existsByUserIdAndOrderStatusAndItemsProductId(
                UUID.randomUUID(), OrderStatus.DELIVERED, deliveredProductId)).isFalse();
    }


    private void saveOrder(UUID userId, OrderStatus status, UUID productId) {
        Order order = Order.builder()
                .userId(userId)
                .addressId(UUID.randomUUID())
                .addressTitle("Ev")
                .addressCity("Bakı")
                .addressStreet("Nizami küç. 1")
                .orderStatus(status)
                .totalAmount(new BigDecimal("50.00"))
                .build();
        order.getItems().add(OrderItem.builder()
                .order(order)
                .productId(productId)
                .productName("Test məhsul")
                .quantity(1)
                .price(new BigDecimal("50.00"))
                .subTotal(new BigDecimal("50.00"))
                .build());
        orderRepository.save(order);
    }
}
