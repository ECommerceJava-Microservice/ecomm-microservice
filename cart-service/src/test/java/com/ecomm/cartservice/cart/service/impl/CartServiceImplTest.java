package com.ecomm.cartservice.cart.service.impl;

import com.ecomm.cartservice.cart.dto.request.CartItemRequest;
import com.ecomm.cartservice.cart.dto.response.CartResponse;
import com.ecomm.cartservice.cart.entity.Cart;
import com.ecomm.cartservice.cart.entity.CartItem;
import com.ecomm.cartservice.cart.exception.CartAccessDeniedException;
import com.ecomm.cartservice.cart.exception.InsufficientStockException;
import com.ecomm.cartservice.cart.messaging.sync.product.ProductInfo;
import com.ecomm.cartservice.cart.messaging.sync.product.ProductLookup;
import com.ecomm.cartservice.cart.repository.CartItemRepository;
import com.ecomm.cartservice.cart.repository.CartRepository;
import com.ecomm.cartservice.common.response.ApiResponse;
import com.ecomm.cartservice.support.TestSecurity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID IPHONE_ID = UUID.randomUUID();
    private static final UUID AIRPODS_ID = UUID.randomUUID();

    @Mock
    private CartRepository cartRepository;
    @Mock
    private ProductLookup productLookup;
    @Mock
    private CartItemRepository cartItemRepository;

    @InjectMocks
    private CartServiceImpl cartService;

    @BeforeEach
    void loginUser() {
        TestSecurity.loginAs(USER_ID);
    }

    @AfterEach
    void logout() {
        TestSecurity.logout();
    }

    private void mockProduct(UUID productId, int stock, String price) {
        when(productLookup.getProduct(productId))
                .thenReturn(new ProductInfo(productId, "Məhsul", "image.png", stock, new BigDecimal(price)));
    }

    private void mockSaveReturnsArgument() {
        when(cartRepository.save(any(Cart.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Cart emptyCart(UUID ownerId) {
        return Cart.builder()
                .cartId(UUID.randomUUID())
                .userId(ownerId)
                .build();
    }

    private CartItem addItem(Cart cart, UUID productId, int quantity, String price) {
        CartItem item = CartItem.builder()
                .cartItemId(UUID.randomUUID())
                .productId(productId)
                .quantity(quantity)
                .price(new BigDecimal(price))
                .build();
        cart.addItem(item);
        return item;
    }

    @Nested
    class GetMyCart {

        @Test
        void getMyCart_shouldCreateCart_whenUserHasNone() {
            // given
            when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());
            mockSaveReturnsArgument();

            // when
            ApiResponse<CartResponse> response = cartService.getMyCart();

            // then
            assertThat(response.data().itemCount()).isZero();
            assertThat(response.data().totalAmount()).isEqualByComparingTo("0");
            verify(cartRepository, atLeastOnce()).save(argThat((Cart cart) -> USER_ID.equals(cart.getUserId())));
        }

        @Test
        void getMyCart_shouldRefreshPrice_whenProductPriceChanged() {
            // given
            Cart cart = emptyCart(USER_ID);
            CartItem item = addItem(cart, IPHONE_ID, 2, "1000.00");
            when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));
            mockProduct(IPHONE_ID, 10, "1200.00");
            mockSaveReturnsArgument();

            // when
            ApiResponse<CartResponse> response = cartService.getMyCart();

            // then
            assertThat(item.getPrice()).isEqualByComparingTo("1200.00");
            assertThat(response.data().totalAmount()).isEqualByComparingTo("2400.00");
        }
    }

    @Nested
    class AddItem {

        @Test
        void addItem_shouldAddNewItem_whenProductIsNotInCart() {
            // given
            Cart cart = emptyCart(USER_ID);
            when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));
            mockSaveReturnsArgument();
            mockProduct(IPHONE_ID, 10, "1000.00");

            // when
            ApiResponse<CartResponse> response = cartService.addItem(new CartItemRequest(IPHONE_ID, 2));

            // then
            assertThat(response.data().itemCount()).isEqualTo(1);
            assertThat(response.data().totalAmount()).isEqualByComparingTo("2000.00");
        }

        @Test
        void addItem_shouldIncreaseQuantity_whenProductIsAlreadyInCart() {
            // given
            Cart cart = emptyCart(USER_ID);
            CartItem existing = addItem(cart, IPHONE_ID, 1, "1000.00");
            when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));
            mockSaveReturnsArgument();
            mockProduct(IPHONE_ID, 10, "1000.00");
            when(cartItemRepository.findByCartAndProductId(cart, IPHONE_ID)).thenReturn(Optional.of(existing));

            // when
            ApiResponse<CartResponse> response = cartService.addItem(new CartItemRequest(IPHONE_ID, 2));

            // then
            assertThat(existing.getQuantity()).isEqualTo(3);
            assertThat(response.data().itemCount()).isEqualTo(1);
            assertThat(response.data().totalAmount()).isEqualByComparingTo("3000.00");
        }

        @Test
        void addItem_shouldThrowInsufficientStock_whenRequestedMoreThanStock() {
            // given
            when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(emptyCart(USER_ID)));
            mockSaveReturnsArgument();
            mockProduct(IPHONE_ID, 2, "1000.00");

            // when + then
            assertThatThrownBy(() -> cartService.addItem(new CartItemRequest(IPHONE_ID, 3)))
                    .isInstanceOf(InsufficientStockException.class);
        }

        @Test
        void addItem_shouldThrowInsufficientStock_whenCartQuantityPlusNewExceedsStock() {
            // given
            Cart cart = emptyCart(USER_ID);
            CartItem existing = addItem(cart, IPHONE_ID, 3, "1000.00");
            when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));
            mockSaveReturnsArgument();
            mockProduct(IPHONE_ID, 5, "1000.00");
            when(cartItemRepository.findByCartAndProductId(cart, IPHONE_ID)).thenReturn(Optional.of(existing));

            // when + then
            assertThatThrownBy(() -> cartService.addItem(new CartItemRequest(IPHONE_ID, 3)))
                    .isInstanceOf(InsufficientStockException.class);

            assertThat(existing.getQuantity()).isEqualTo(3);
        }
    }

    @Nested
    class ChangeItems {

        @Test
        void updateItem_shouldThrowAccessDenied_whenItemBelongsToAnotherUser() {
            // given
            Cart otherCart = emptyCart(UUID.randomUUID());
            CartItem item = addItem(otherCart, IPHONE_ID, 1, "1000.00");
            when(cartItemRepository.findById(item.getCartItemId())).thenReturn(Optional.of(item));

            // when + then
            assertThatThrownBy(() -> cartService.updateItem(item.getCartItemId(), new CartItemRequest(IPHONE_ID, 2)))
                    .isInstanceOf(CartAccessDeniedException.class);

            verifyNoInteractions(productLookup);
            verify(cartRepository, never()).save(any());
        }

        @Test
        void updateItem_shouldSetQuantityAndRecalculateTotal_whenUserIsOwner() {
            // given
            Cart cart = emptyCart(USER_ID);
            CartItem item = addItem(cart, IPHONE_ID, 1, "1000.00");
            when(cartItemRepository.findById(item.getCartItemId())).thenReturn(Optional.of(item));
            mockProduct(IPHONE_ID, 10, "1000.00");

            // when
            ApiResponse<CartResponse> response = cartService.updateItem(item.getCartItemId(), new CartItemRequest(IPHONE_ID, 4));

            // then
            assertThat(item.getQuantity()).isEqualTo(4);
            assertThat(response.data().totalAmount()).isEqualByComparingTo("4000.00");
            verify(cartRepository).save(cart);
        }

        @Test
        void removeItem_shouldRemoveItemAndRecalculateTotal() {
            // given
            Cart cart = emptyCart(USER_ID);
            CartItem iphone = addItem(cart, IPHONE_ID, 1, "1000.00");
            addItem(cart, AIRPODS_ID, 1, "200.00");
            when(cartItemRepository.findById(iphone.getCartItemId())).thenReturn(Optional.of(iphone));
            mockSaveReturnsArgument();
            mockProduct(AIRPODS_ID, 10, "200.00");

            // when
            ApiResponse<CartResponse> response = cartService.removeItem(iphone.getCartItemId());

            // then
            assertThat(response.data().itemCount()).isEqualTo(1);
            assertThat(response.data().totalAmount()).isEqualByComparingTo("200.00");
        }

        @Test
        void clearCart_shouldRemoveAllItems() {
            // given
            Cart cart = emptyCart(USER_ID);
            addItem(cart, IPHONE_ID, 2, "1000.00");
            when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));
            mockSaveReturnsArgument();
            mockProduct(IPHONE_ID, 10, "1000.00");

            // when
            cartService.clearCart();

            // then
            assertThat(cart.getItems()).isEmpty();
            assertThat(cart.getTotalAmount()).isEqualByComparingTo("0");
        }
    }

    @Nested
    class RemoveItemsByProductIds {

        @Test
        void removeItemsByProductIds_shouldRemoveOnlyPurchasedProducts() {
            // given
            Cart cart = emptyCart(USER_ID);
            addItem(cart, IPHONE_ID, 1, "1000.00");
            addItem(cart, AIRPODS_ID, 1, "200.00");
            when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.of(cart));

            // when
            cartService.removeItemsByProductIds(USER_ID, List.of(IPHONE_ID));

            // then
            assertThat(cart.getItems()).extracting(CartItem::getProductId).containsExactly(AIRPODS_ID);
            assertThat(cart.getTotalAmount()).isEqualByComparingTo("200.00");
            verify(cartRepository).save(cart);
        }

        @Test
        void removeItemsByProductIds_shouldDoNothing_whenUserHasNoCart() {
            // given
            when(cartRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

            // when
            cartService.removeItemsByProductIds(USER_ID, List.of(IPHONE_ID));

            // then
            verify(cartRepository, never()).save(any());
        }
    }
}
