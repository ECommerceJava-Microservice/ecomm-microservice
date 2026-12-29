package com.ecomm.cartservice.cart.messaging.async.order;

import com.ecomm.cartservice.cart.service.CartService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OrderEventConsumerTest {

    @Mock
    private CartService cartService;

    @InjectMocks
    private OrderEventConsumer orderEventConsumer;

    @Test
    void onOrderPlaced_shouldRemovePurchasedProductsFromCart() {
        // given
        UUID userId = UUID.randomUUID();
        List<UUID> productIds = List.of(UUID.randomUUID(), UUID.randomUUID());

        // when
        orderEventConsumer.onOrderPlaced(new OrderPlacedEvent(UUID.randomUUID(), userId, productIds));

        // then
        verify(cartService).removeItemsByProductIds(userId, productIds);
    }
}
