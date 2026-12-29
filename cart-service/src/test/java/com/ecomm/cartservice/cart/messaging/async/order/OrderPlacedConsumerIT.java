package com.ecomm.cartservice.cart.messaging.async.order;

import com.ecomm.cartservice.cart.entity.Cart;
import com.ecomm.cartservice.cart.entity.CartItem;
import com.ecomm.cartservice.cart.repository.CartRepository;
import com.ecomm.cartservice.support.KafkaTestSupport;
import com.ecomm.cartservice.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class OrderPlacedConsumerIT {

    @Autowired
    private CartRepository cartRepository;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private KafkaContainer kafkaContainer;

    @Test
    void orderPlaced_shouldRemoveOnlyPurchasedProductsFromCart() throws Exception {
        // given
        UUID userId = UUID.randomUUID();
        UUID purchasedId = UUID.randomUUID();
        UUID remainingId = UUID.randomUUID();
        Cart cart = Cart.builder().userId(userId).build();
        cart.addItem(CartItem.builder().productId(purchasedId).quantity(1).price(new BigDecimal("100.00")).build());
        cart.addItem(CartItem.builder().productId(remainingId).quantity(2).price(new BigDecimal("50.00")).build());
        cartRepository.save(cart);

        String json = """
                {"eventId": "%s", "orderId": "%s", "userId": "%s", "productIds": ["%s"], "occurredAt": "2026-12-04T10:00:00Z"}
                """.formatted(UUID.randomUUID(), UUID.randomUUID(), userId, purchasedId);

        // when
        KafkaTestSupport.send(kafkaContainer.getBootstrapServers(), "order-placed", userId.toString(), json);

        // then
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(productIdsInCart(userId)).containsExactly(remainingId));
    }

    private List<UUID> productIdsInCart(UUID userId) {
        return transactionTemplate.execute(status -> cartRepository.findByUserId(userId).orElseThrow()
                .getItems().stream()
                .map(CartItem::getProductId)
                .toList());
    }
}
