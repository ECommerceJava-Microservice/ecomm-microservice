package com.ecomm.orderservice.order.messaging.async.payment;

import com.ecomm.orderservice.order.entity.Order;
import com.ecomm.orderservice.order.entity.OrderStatus;
import com.ecomm.orderservice.order.repository.OrderRepository;
import com.ecomm.orderservice.support.KafkaTestSupport;
import com.ecomm.orderservice.support.TestcontainersConfiguration;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class PaymentEventConsumerIT {

    private static final String DLT = "order-service.payment-confirmed.dlt";

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private KafkaContainer kafkaContainer;

    private Order savePendingOrder() {
        return orderRepository.save(Order.builder()
                .userId(UUID.randomUUID())
                .addressId(UUID.randomUUID())
                .addressTitle("Ev")
                .addressCity("Bakı")
                .addressStreet("Nizami küç. 1")
                .totalAmount(new BigDecimal("100.00"))
                .build());
    }

    private String paymentEventJson(UUID orderId) {
        return """
                {"eventId": "%s", "orderId": "%s", "occurredAt": "2026-12-04T10:00:00Z"}
                """.formatted(UUID.randomUUID(), orderId);
    }

    private OrderStatus statusOf(UUID orderId) {
        return orderRepository.findById(orderId).orElseThrow().getOrderStatus();
    }

    @Test
    void paymentConfirmed_shouldConfirmOrder() throws Exception {
        // given
        Order order = savePendingOrder();

        // when
        KafkaTestSupport.send(kafkaContainer.getBootstrapServers(), "payment-confirmed",
                order.getOrderId().toString(), paymentEventJson(order.getOrderId()));

        // then
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(statusOf(order.getOrderId())).isEqualTo(OrderStatus.CONFIRMED));
    }

    @Test
    void paymentRefunded_shouldCancelOrder() throws Exception {
        // given
        Order order = savePendingOrder();

        // when
        KafkaTestSupport.send(kafkaContainer.getBootstrapServers(), "payment-refunded",
                order.getOrderId().toString(), paymentEventJson(order.getOrderId()));

        // then
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(statusOf(order.getOrderId())).isEqualTo(OrderStatus.CANCELLED));
    }

    @Test
    void paymentConfirmed_shouldGoToDlt_whenOrderDoesNotExist() throws Exception {
        // given
        UUID unknownOrderId = UUID.randomUUID();

        // when
        KafkaTestSupport.send(kafkaContainer.getBootstrapServers(), "payment-confirmed",
                unknownOrderId.toString(), paymentEventJson(unknownOrderId));

        // then
        try (KafkaConsumer<String, String> consumer = KafkaTestSupport.consumer(kafkaContainer.getBootstrapServers())) {
            consumer.subscribe(List.of(DLT));
            List<ConsumerRecord<String, String>> records = new ArrayList<>();
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
                KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(1)).forEach(records::add);
                assertThat(records).anyMatch(record -> record.key().equals(unknownOrderId.toString()));
            });
        }
    }
}
