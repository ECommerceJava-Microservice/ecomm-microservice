package com.ecomm.orderservice.order.service.impl;

import com.ecomm.orderservice.common.response.ApiResponse;
import com.ecomm.orderservice.common.response.PageResponse;
import com.ecomm.orderservice.order.dto.request.OrderFilterRequest;
import com.ecomm.orderservice.order.dto.request.OrderRequest;
import com.ecomm.orderservice.order.dto.response.OrderResponse;
import com.ecomm.orderservice.order.entity.Order;
import com.ecomm.orderservice.order.entity.OrderItem;
import com.ecomm.orderservice.order.entity.OrderStatus;
import com.ecomm.orderservice.order.exception.AddressNotFoundException;
import com.ecomm.orderservice.order.exception.CartEmptyException;
import com.ecomm.orderservice.order.exception.InsufficientStockException;
import com.ecomm.orderservice.order.exception.OrderAccessDeniedException;
import com.ecomm.orderservice.order.exception.OrderCannotBeCancelledException;
import com.ecomm.orderservice.order.exception.OrderNotFoundException;
import com.ecomm.orderservice.order.mapper.OrderMapper;
import com.ecomm.orderservice.order.messaging.async.order.OrderEventPort;
import com.ecomm.orderservice.order.messaging.sync.cart.CartClient;
import com.ecomm.orderservice.order.messaging.sync.cart.CartInfo;
import com.ecomm.orderservice.order.messaging.sync.cart.CartItemInfo;
import com.ecomm.orderservice.order.messaging.sync.product.ProductClient;
import com.ecomm.orderservice.order.messaging.sync.product.StockChangeRequest;
import com.ecomm.orderservice.order.messaging.sync.user.AddressInfo;
import com.ecomm.orderservice.order.messaging.sync.user.UserClient;
import com.ecomm.orderservice.order.repository.OrderRepository;
import com.ecomm.orderservice.support.TestSecurity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID OTHER_USER_ID = UUID.randomUUID();
    private static final UUID ADDRESS_ID = UUID.randomUUID();
    private static final UUID IPHONE_ID = UUID.randomUUID();
    private static final UUID AIRPODS_ID = UUID.randomUUID();

    @Mock
    private OrderRepository orderRepository;
    @Spy
    private OrderMapper orderMapper = Mappers.getMapper(OrderMapper.class);
    @Mock
    private CartClient cartClient;
    @Mock
    private UserClient userClient;
    @Mock
    private ProductClient productClient;
    @Mock
    private OrderEventPort orderEventPort;

    @InjectMocks
    private OrderServiceImpl orderService;

    @BeforeEach
    void loginUser() {
        TestSecurity.loginAs(USER_ID);
    }

    @AfterEach
    void logout() {
        TestSecurity.logout();
    }

    private CartItemInfo iphone(int quantity) {
        return new CartItemInfo(IPHONE_ID, "iPhone 15", quantity, new BigDecimal("1000.00"));
    }

    private CartItemInfo airpods(int quantity) {
        return new CartItemInfo(AIRPODS_ID, "AirPods", quantity, new BigDecimal("200.00"));
    }

    private void mockCart(CartItemInfo... items) {
        when(cartClient.getMyCart()).thenReturn(ApiResponse.success(new CartInfo(List.of(items)), "Səbət"));
    }

    private void mockAddress() {
        AddressInfo address = new AddressInfo(ADDRESS_ID, "Ev", "Bakı", "Nizami küç. 1");
        when(userClient.getMyAddresses()).thenReturn(ApiResponse.success(List.of(address), "Ünvanlar"));
    }

    private Order createOrder(UUID ownerId, OrderStatus status) {
        Order order = Order.builder()
                .orderId(UUID.randomUUID())
                .userId(ownerId)
                .addressId(ADDRESS_ID)
                .addressTitle("Ev")
                .addressCity("Bakı")
                .addressStreet("Nizami küç. 1")
                .orderStatus(status)
                .totalAmount(new BigDecimal("1000.00"))
                .build();
        order.getItems().add(OrderItem.builder()
                .productId(IPHONE_ID)
                .productName("iPhone 15")
                .quantity(1)
                .price(new BigDecimal("1000.00"))
                .subTotal(new BigDecimal("1000.00"))
                .order(order)
                .build());
        return order;
    }

    @Nested
    class PlaceOrder {

        @Test
        void placeOrder_shouldThrowCartEmpty_whenCartHasNoItems() {
            // given
            mockCart();

            // when + then
            assertThatThrownBy(() -> orderService.placeOrder(new OrderRequest(ADDRESS_ID, null)))
                    .isInstanceOf(CartEmptyException.class);

            verifyNoInteractions(userClient, productClient, orderRepository, orderEventPort);
        }

        @Test
        void placeOrder_shouldThrowAddressNotFound_whenAddressIsNotUsers() {
            // given
            mockCart(iphone(1));
            mockAddress();
            UUID unknownAddressId = UUID.randomUUID();

            // when + then
            assertThatThrownBy(() -> orderService.placeOrder(new OrderRequest(unknownAddressId, null)))
                    .isInstanceOf(AddressNotFoundException.class);

            verifyNoInteractions(productClient, orderRepository, orderEventPort);
        }

        @Test
        void placeOrder_shouldRestoreReservedStock_whenSecondProductIsOutOfStock() {
            // given
            mockCart(iphone(2), airpods(1));
            mockAddress();
            doNothing().when(productClient).decreaseStock(new StockChangeRequest(IPHONE_ID, 2));
            doThrow(new InsufficientStockException())
                    .when(productClient).decreaseStock(new StockChangeRequest(AIRPODS_ID, 1));

            // when + then
            assertThatThrownBy(() -> orderService.placeOrder(new OrderRequest(ADDRESS_ID, null)))
                    .isInstanceOf(InsufficientStockException.class)
                    .hasMessageContaining("AirPods");

            verify(productClient).increaseStock(new StockChangeRequest(IPHONE_ID, 2));
            verify(productClient, never()).increaseStock(new StockChangeRequest(AIRPODS_ID, 1));
            verify(orderRepository, never()).save(any());
            verifyNoInteractions(orderEventPort);
        }

        @Test
        void placeOrder_shouldRestoreAllStock_whenSavingOrderFails() {
            // given
            mockCart(iphone(2), airpods(1));
            mockAddress();
            when(orderRepository.save(any(Order.class))).thenThrow(new RuntimeException("Baza əlçatmazdır"));

            // when + then
            assertThatThrownBy(() -> orderService.placeOrder(new OrderRequest(ADDRESS_ID, null)))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessage("Baza əlçatmazdır");

            verify(productClient).increaseStock(new StockChangeRequest(IPHONE_ID, 2));
            verify(productClient).increaseStock(new StockChangeRequest(AIRPODS_ID, 1));
            verifyNoInteractions(orderEventPort);
        }

        @Test
        void placeOrder_shouldSaveOrderAndPublishEvent_whenEverythingIsValid() {
            // given
            UUID orderId = UUID.randomUUID();
            mockCart(iphone(2), airpods(1));
            mockAddress();
            when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
                Order order = invocation.getArgument(0);
                order.setOrderId(orderId);
                return order;
            });

            // when
            ApiResponse<OrderResponse> response =
                    orderService.placeOrder(new OrderRequest(ADDRESS_ID, "Zəng edin"));

            // then
            OrderResponse data = response.data();
            assertThat(data.orderId()).isEqualTo(orderId);
            assertThat(data.orderStatus()).isEqualTo(OrderStatus.PENDING);
            assertThat(data.totalAmount()).isEqualByComparingTo("2200.00");
            assertThat(data.addressTitle()).isEqualTo("Ev");
            assertThat(data.addressCity()).isEqualTo("Bakı");
            assertThat(data.note()).isEqualTo("Zəng edin");
            assertThat(data.items()).hasSize(2);

            ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
            verify(orderRepository).save(orderCaptor.capture());
            assertThat(orderCaptor.getValue().getUserId()).isEqualTo(USER_ID);

            verify(productClient).decreaseStock(new StockChangeRequest(IPHONE_ID, 2));
            verify(productClient).decreaseStock(new StockChangeRequest(AIRPODS_ID, 1));
            verify(productClient, never()).increaseStock(any());
            verify(orderEventPort).publishOrderPlaced(orderId, USER_ID, List.of(IPHONE_ID, AIRPODS_ID));
        }

        @Test
        void placeOrder_shouldStillSucceed_whenEventPublishingFails() {
            // given
            UUID orderId = UUID.randomUUID();
            mockCart(iphone(1));
            mockAddress();
            when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
                Order order = invocation.getArgument(0);
                order.setOrderId(orderId);
                return order;
            });
            doThrow(new RuntimeException("Kafka əlçatmazdır"))
                    .when(orderEventPort).publishOrderPlaced(any(), any(), any());

            // when
            ApiResponse<OrderResponse> response = orderService.placeOrder(new OrderRequest(ADDRESS_ID, null));

            // then
            assertThat(response.data().orderId()).isEqualTo(orderId);
            verify(productClient, never()).increaseStock(any());
        }
    }
    @Nested
    class CancelOrder {

        @Test
        void cancelOrder_shouldThrowNotFound_whenOrderDoesNotExist() {
            // given
            UUID orderId = UUID.randomUUID();
            when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> orderService.cancelOrder(orderId))
                    .isInstanceOf(OrderNotFoundException.class);
        }

        @Test
        void cancelOrder_shouldThrowAccessDenied_whenOrderBelongsToAnotherUser() {
            // given
            Order order = createOrder(OTHER_USER_ID, OrderStatus.PENDING);
            when(orderRepository.findById(order.getOrderId())).thenReturn(Optional.of(order));

            // when + then
            assertThatThrownBy(() -> orderService.cancelOrder(order.getOrderId()))
                    .isInstanceOf(OrderAccessDeniedException.class);

            verify(orderRepository, never()).save(any());
            verifyNoInteractions(orderEventPort);
        }

        @Test
        void cancelOrder_shouldThrowCannotBeCancelled_whenOrderIsNotPending() {
            // given
            Order order = createOrder(USER_ID, OrderStatus.CONFIRMED);
            when(orderRepository.findById(order.getOrderId())).thenReturn(Optional.of(order));

            // when + then
            assertThatThrownBy(() -> orderService.cancelOrder(order.getOrderId()))
                    .isInstanceOf(OrderCannotBeCancelledException.class);

            assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CONFIRMED);
            verifyNoInteractions(orderEventPort);
        }

        @Test
        void cancelOrder_shouldCancelAndPublishEvent_whenOrderIsPending() {
            // given
            Order order = createOrder(USER_ID, OrderStatus.PENDING);
            when(orderRepository.findById(order.getOrderId())).thenReturn(Optional.of(order));
            when(orderRepository.save(order)).thenReturn(order);

            // when
            ApiResponse<OrderResponse> response = orderService.cancelOrder(order.getOrderId());

            // then
            assertThat(response.data().orderStatus()).isEqualTo(OrderStatus.CANCELLED);
            verify(orderEventPort).publishOrderCancelled(order);
        }
    }

    @Nested
    class UpdateOrderStatus {

        @Test
        void updateOrderStatus_shouldThrowNotFound_whenOrderDoesNotExist() {
            // given
            UUID orderId = UUID.randomUUID();
            when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> orderService.updateOrderStatus(orderId, OrderStatus.CONFIRMED))
                    .isInstanceOf(OrderNotFoundException.class);
        }

        @Test
        void updateOrderStatus_shouldPublishCancelled_whenStatusChangesToCancelled() {
            // given
            Order order = createOrder(OTHER_USER_ID, OrderStatus.PENDING);
            when(orderRepository.findById(order.getOrderId())).thenReturn(Optional.of(order));
            when(orderRepository.save(order)).thenReturn(order);

            // when
            orderService.updateOrderStatus(order.getOrderId(), OrderStatus.CANCELLED);

            // then
            assertThat(order.getOrderStatus()).isEqualTo(OrderStatus.CANCELLED);
            verify(orderEventPort).publishOrderCancelled(order);
        }

        @Test
        void updateOrderStatus_shouldNotPublishAgain_whenOrderIsAlreadyCancelled() {
            // given
            Order order = createOrder(OTHER_USER_ID, OrderStatus.CANCELLED);
            when(orderRepository.findById(order.getOrderId())).thenReturn(Optional.of(order));
            when(orderRepository.save(order)).thenReturn(order);

            // when
            orderService.updateOrderStatus(order.getOrderId(), OrderStatus.CANCELLED);

            // then
            verifyNoInteractions(orderEventPort);
        }

        @Test
        void updateOrderStatus_shouldNotPublish_whenStatusIsNotCancelled() {
            // given
            Order order = createOrder(OTHER_USER_ID, OrderStatus.PENDING);
            when(orderRepository.findById(order.getOrderId())).thenReturn(Optional.of(order));
            when(orderRepository.save(order)).thenReturn(order);

            // when
            ApiResponse<OrderResponse> response =
                    orderService.updateOrderStatus(order.getOrderId(), OrderStatus.CONFIRMED);

            // then
            assertThat(response.data().orderStatus()).isEqualTo(OrderStatus.CONFIRMED);
            verifyNoInteractions(orderEventPort);
        }
    }

    @Nested
    class Queries {

        @Test
        void getOrderById_shouldThrowAccessDenied_whenOrderBelongsToAnotherUser() {
            // given
            Order order = createOrder(OTHER_USER_ID, OrderStatus.PENDING);
            when(orderRepository.findById(order.getOrderId())).thenReturn(Optional.of(order));

            // when + then
            assertThatThrownBy(() -> orderService.getOrderById(order.getOrderId()))
                    .isInstanceOf(OrderAccessDeniedException.class);
        }

        @Test
        void getOrderById_shouldReturnOrder_whenUserIsOwner() {
            // given
            Order order = createOrder(USER_ID, OrderStatus.PENDING);
            when(orderRepository.findById(order.getOrderId())).thenReturn(Optional.of(order));

            // when
            ApiResponse<OrderResponse> response = orderService.getOrderById(order.getOrderId());

            // then
            assertThat(response.data().orderId()).isEqualTo(order.getOrderId());
            assertThat(response.data().items()).hasSize(1);
        }

        @Test
        void getMyOrders_shouldQueryByUserId_whenStatusIsNotGiven() {
            // given
            OrderFilterRequest request = new OrderFilterRequest();
            when(orderRepository.findByUserId(eq(USER_ID), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(createOrder(USER_ID, OrderStatus.PENDING))));

            // when
            ApiResponse<PageResponse<OrderResponse>> response = orderService.getMyOrders(request);

            // then
            assertThat(response.data().content()).hasSize(1);
            verify(orderRepository, never()).findAll(any(Specification.class), any(Pageable.class));
        }

        @Test
        void getMyOrders_shouldUseSpecification_whenStatusIsGiven() {
            // given
            OrderFilterRequest request = new OrderFilterRequest();
            request.setStatus(OrderStatus.PENDING);
            when(orderRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(createOrder(USER_ID, OrderStatus.PENDING))));

            // when
            ApiResponse<PageResponse<OrderResponse>> response = orderService.getMyOrders(request);

            // then
            assertThat(response.data().content()).hasSize(1);
            verify(orderRepository, never()).findByUserId(any(), any());
        }

        @Test
        void hasDeliveredProduct_shouldAskRepositoryWithCurrentUser() {
            // given
            when(orderRepository.existsByUserIdAndOrderStatusAndItemsProductId(USER_ID, OrderStatus.DELIVERED, IPHONE_ID))
                    .thenReturn(true);

            // when
            ApiResponse<Boolean> response = orderService.hasDeliveredProduct(IPHONE_ID);

            // then
            assertThat(response.data()).isTrue();
        }
    }
}
