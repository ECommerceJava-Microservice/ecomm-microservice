package com.ecomm.paymentservice.payment.messaging.async.payment;

import com.ecomm.paymentservice.support.KafkaTestSupport;
import com.ecomm.paymentservice.support.TestcontainersConfiguration;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class KafkaOrderStatusAdapterIT {

    @Autowired
    private OrderStatusPort orderStatusPort;

    @Autowired
    private KafkaContainer kafkaContainer;

    @Test
    void confirmOrder_shouldPublishPaymentConfirmedWithOrderIdKey() {
        // given
        UUID orderId = UUID.randomUUID();

        // when
        orderStatusPort.confirmOrder(orderId);

        // then
        try (KafkaConsumer<String, String> consumer = KafkaTestSupport.consumer(kafkaContainer.getBootstrapServers())) {
            consumer.subscribe(List.of("payment-confirmed"));
            List<ConsumerRecord<String, String>> records = new ArrayList<>();
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(1)).forEach(records::add);
                assertThat(records).anyMatch(record -> record.key().equals(orderId.toString())
                        && record.value().contains("\"orderId\":\"" + orderId + "\"")
                        && record.value().contains("eventId"));
            });
        }
    }
}
