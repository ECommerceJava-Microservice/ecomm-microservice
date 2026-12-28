package com.ecomm.productservice.product.messaging.async.order;

import com.ecomm.productservice.category.repository.CategoryRepository;
import com.ecomm.productservice.product.entity.Product;
import com.ecomm.productservice.product.messaging.async.ProcessedEventRepository;
import com.ecomm.productservice.product.repository.ProductRepository;
import com.ecomm.productservice.support.KafkaTestSupport;
import com.ecomm.productservice.support.TestcontainersConfiguration;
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

import static com.ecomm.productservice.product.service.impl.ProductStockIT.saveProduct;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class OrderCancelledConsumerIT {

    private static final String TOPIC = "order-cancelled";
    private static final String DLT = "product-service.order-cancelled.dlt";

    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private ProcessedEventRepository processedEventRepository;
    @Autowired
    private KafkaContainer kafkaContainer;

    private String eventJson(UUID eventId, UUID orderId, UUID productId, int quantity) {
        return """
                {"eventId": "%s", "orderId": "%s", "items": [{"productId": "%s", "quantity": %d}]}
                """.formatted(eventId, orderId, productId, quantity);
    }

    private int quantityOf(Product product) {
        return productRepository.findById(product.getProductId()).orElseThrow().getQuantity();
    }

    private void send(String key, String json) throws Exception {
        KafkaTestSupport.send(kafkaContainer.getBootstrapServers(), TOPIC, key, json);
    }

    @Test
    void orderCancelled_shouldRestoreStockOnlyOnce_whenSameEventArrivesTwice() throws Exception {
        // given
        Product product = saveProduct(categoryRepository, productRepository, 10);
        Product markerProduct = saveProduct(categoryRepository, productRepository, 0);
        UUID orderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        String key = orderId.toString();
        String event = eventJson(eventId, orderId, product.getProductId(), 2);

        // when: ilk hadisə
        send(key, event);
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(quantityOf(product)).isEqualTo(12));

        // when: eyni hadisə təkrar + marker hadisə (eyni açar → eyni partition → sıra qorunur)
        send(key, event);
        send(key, eventJson(UUID.randomUUID(), orderId, markerProduct.getProductId(), 1));
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(quantityOf(markerProduct)).isEqualTo(1));

        // then
        assertThat(quantityOf(product)).isEqualTo(12);
        assertThat(processedEventRepository.existsById(eventId)).isTrue();
    }

    @Test
    void orderCancelled_shouldGoToDlt_whenProductDoesNotExist() throws Exception {
        // given
        String key = "missing-product-" + UUID.randomUUID();

        // when
        send(key, eventJson(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1));

        // then
        assertArrivesInDlt(key);
    }

    @Test
    void orderCancelled_shouldGoToDlt_whenJsonIsInvalid() throws Exception {
        // given
        String key = "bad-json-" + UUID.randomUUID();

        // when
        send(key, "{\"eventId\": \"bu-uuid-deyil\", \"items\": []}");

        // then
        assertArrivesInDlt(key);
    }

    private void assertArrivesInDlt(String key) {
        try (KafkaConsumer<String, String> consumer = KafkaTestSupport.consumer(kafkaContainer.getBootstrapServers())) {
            consumer.subscribe(List.of(DLT));
            List<ConsumerRecord<String, String>> records = new ArrayList<>();
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
                KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(1)).forEach(records::add);
                assertThat(records).anyMatch(record -> key.equals(record.key()));
            });
        }
    }
}
