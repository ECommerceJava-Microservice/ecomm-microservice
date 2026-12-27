package com.ecomm.orderservice.order.messaging.async.payment;

import com.ecomm.orderservice.order.entity.OrderStatus;
import com.ecomm.orderservice.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PaymentEventConsumerTest {

    @Mock
    private OrderService orderService;

    @InjectMocks
    private PaymentEventConsumer paymentEventConsumer;

    @Test
    void onPaymentConfirmed_shouldConfirmOrder() {
        // given
        UUID orderId = UUID.randomUUID();

        // when
        paymentEventConsumer.onPaymentConfirmed(new PaymentConfirmedEvent(UUID.randomUUID(), orderId, Instant.now()));

        // then
        verify(orderService).updateOrderStatus(orderId, OrderStatus.CONFIRMED);
    }

    @Test
    void onPaymentRefunded_shouldCancelOrder() {
        // given
        UUID orderId = UUID.randomUUID();

        // when
        paymentEventConsumer.onPaymentRefunded(new PaymentRefundedEvent(UUID.randomUUID(), orderId, Instant.now()));

        // then
        verify(orderService).updateOrderStatus(orderId, OrderStatus.CANCELLED);
    }
}