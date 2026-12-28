package com.ecomm.productservice.product.messaging.async.order;

import com.ecomm.productservice.product.dto.request.StockChangeRequest;
import com.ecomm.productservice.product.messaging.async.ProcessedEvent;
import com.ecomm.productservice.product.messaging.async.ProcessedEventRepository;
import com.ecomm.productservice.product.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderEventConsumerTest {

    @Mock
    private ProductService productService;
    @Mock
    private ProcessedEventRepository processedEventRepository;

    @InjectMocks
    private OrderEventConsumer orderEventConsumer;

    @Test
    void onOrderCancelled_shouldSkip_whenEventWasAlreadyProcessed() {
        // given
        UUID eventId = UUID.randomUUID();
        when(processedEventRepository.existsById(eventId)).thenReturn(true);

        // when
        orderEventConsumer.onOrderCancelled(new OrderCancelledEvent(eventId, UUID.randomUUID(),
                List.of(new OrderCancelledEvent.Item(UUID.randomUUID(), 2))));

        // then
        verifyNoInteractions(productService);
        verify(processedEventRepository, never()).save(any());
    }

    @Test
    void onOrderCancelled_shouldRestoreEachItemAndRememberEvent_whenEventIsNew() {
        // given
        UUID eventId = UUID.randomUUID();
        UUID firstProductId = UUID.randomUUID();
        UUID secondProductId = UUID.randomUUID();
        when(processedEventRepository.existsById(eventId)).thenReturn(false);

        // when
        orderEventConsumer.onOrderCancelled(new OrderCancelledEvent(eventId, UUID.randomUUID(), List.of(
                new OrderCancelledEvent.Item(firstProductId, 2),
                new OrderCancelledEvent.Item(secondProductId, 1))));

        // then
        verify(productService).increaseStock(new StockChangeRequest(firstProductId, 2));
        verify(productService).increaseStock(new StockChangeRequest(secondProductId, 1));
        verify(processedEventRepository).save(argThat((ProcessedEvent event) -> event.getEventId().equals(eventId)));
    }
}
