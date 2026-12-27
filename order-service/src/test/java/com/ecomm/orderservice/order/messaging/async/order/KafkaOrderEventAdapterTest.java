package com.ecomm.orderservice.order.messaging.async.order;

import com.ecomm.orderservice.order.entity.Order;
import com.ecomm.orderservice.order.entity.OrderItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KafkaOrderEventAdapterTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    private KafkaOrderEventAdapter adapter;

    @BeforeEach
    void setTopics() {
        ReflectionTestUtils.setField(adapter, "orderPlacedTopic", "order-placed");
        ReflectionTestUtils.setField(adapter, "orderCancelledTopic", "order-cancelled");
        when(kafkaTemplate.send(anyString(), anyString(), any()))
                .thenReturn(new CompletableFuture<SendResult<String, Object>>());
    }

    @Test
    void publishOrderPlaced_shouldUseUserIdAsKey() {
        // given
        UUID orderId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        List<UUID> productIds = List.of(UUID.randomUUID());

        // when
        adapter.publishOrderPlaced(orderId, userId, productIds);

        // then
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(eq("order-placed"), eq(userId.toString()), eventCaptor.capture());
        OrderPlacedEvent event = (OrderPlacedEvent) eventCaptor.getValue();
        assertThat(event.orderId()).isEqualTo(orderId);
        assertThat(event.productIds()).isEqualTo(productIds);
        assertThat(event.eventId()).isNotNull();
    }

    @Test
    void publishOrderCancelled_shouldUseOrderIdAsKeyAndIncludeItems() {
        // given
        UUID productId = UUID.randomUUID();
        Order order = Order.builder()
                .orderId(UUID.randomUUID())
                .userId(UUID.randomUUID())
                .build();
        order.getItems().add(OrderItem.builder()
                .productId(productId)
                .quantity(3)
                .price(new BigDecimal("10.00"))
                .build());

        // when
        adapter.publishOrderCancelled(order);

        // then
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(eq("order-cancelled"), eq(order.getOrderId().toString()), eventCaptor.capture());
        OrderCancelledEvent event = (OrderCancelledEvent) eventCaptor.getValue();
        assertThat(event.items()).containsExactly(new OrderCancelledEvent.Item(productId, 3));
    }
}
