package com.ecomm.productservice.product.service.impl;

import com.ecomm.productservice.category.entity.Category;
import com.ecomm.productservice.category.exception.CategoryNotFoundException;
import com.ecomm.productservice.category.repository.CategoryRepository;
import com.ecomm.productservice.file.service.FileService;
import com.ecomm.productservice.product.dto.request.ProductRequest;
import com.ecomm.productservice.product.dto.request.StockChangeRequest;
import com.ecomm.productservice.product.dto.response.ProductResponse;
import com.ecomm.productservice.product.entity.Product;
import com.ecomm.productservice.product.exception.InsufficientStockException;
import com.ecomm.productservice.product.exception.ProductAccessDeniedException;
import com.ecomm.productservice.product.exception.ProductNotFoundException;
import com.ecomm.productservice.product.mapper.ProductMapper;
import com.ecomm.productservice.product.repository.ProductRepository;
import com.ecomm.productservice.support.TestSecurity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID CATEGORY_ID = UUID.randomUUID();

    @Mock
    private ProductRepository productRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Spy
    private ProductMapper productMapper = Mappers.getMapper(ProductMapper.class);
    @Mock
    private FileService fileService;

    @InjectMocks
    private ProductServiceImpl productService;

    @BeforeEach
    void loginUser() {
        TestSecurity.loginAs(USER_ID);
    }

    @AfterEach
    void logout() {
        TestSecurity.logout();
    }

    private Category category() {
        return Category.builder()
                .categoryId(CATEGORY_ID)
                .categoryName("Telefonlar")
                .path(CATEGORY_ID + "/")
                .build();
    }

    private ProductRequest request(String discount) {
        return new ProductRequest(
                "iPhone 15",
                "Apple smartfonu, 128 GB",
                10,
                new BigDecimal("1000.00"),
                discount == null ? null : new BigDecimal(discount),
                null);
    }

    private Product product(UUID ownerId) {
        return Product.builder()
                .productId(UUID.randomUUID())
                .productName("iPhone 15")
                .description("Apple smartfonu, 128 GB")
                .quantity(10)
                .price(new BigDecimal("1000.00"))
                .specialPrice(new BigDecimal("1000.00"))
                .imageId("images/products/old.png")
                .category(category())
                .createdBy(ownerId)
                .build();
    }

    @Nested
    class AddProduct {

        @Test
        void addProduct_shouldThrowCategoryNotFound_whenCategoryDoesNotExist() {
            // given
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> productService.addProduct(CATEGORY_ID, request(null)))
                    .isInstanceOf(CategoryNotFoundException.class);

            verify(productRepository, never()).save(any());
        }

        @Test
        void addProduct_shouldCalculateSpecialPrice_whenDiscountIsGiven() {
            // given
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(category()));
            when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

            // when
            ProductResponse response = productService.addProduct(CATEGORY_ID, request("10"));

            // then
            assertThat(response.specialPrice()).isEqualByComparingTo("900.00");
            assertThat(response.categoryName()).isEqualTo("Telefonlar");
        }

        @Test
        void addProduct_shouldUsePriceAsSpecialPriceAndSetOwner_whenNoDiscount() {
            // given
            when(categoryRepository.findById(CATEGORY_ID)).thenReturn(Optional.of(category()));
            when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

            // when
            ProductResponse response = productService.addProduct(CATEGORY_ID, request(null));

            // then
            assertThat(response.specialPrice()).isEqualByComparingTo("1000.00");
            verify(productRepository).save(argThat(
                    (Product product) -> product.getCreatedBy().equals(USER_ID) && product.getImage() == null));
        }
    }

    @Nested
    class Ownership {

        @Test
        void updateProduct_shouldThrowAccessDenied_whenUserIsNotOwner() {
            // given
            Product product = product(UUID.randomUUID());
            when(productRepository.findById(product.getProductId())).thenReturn(Optional.of(product));

            // when + then
            assertThatThrownBy(() -> productService.updateProduct(product.getProductId(), request(null)))
                    .isInstanceOf(ProductAccessDeniedException.class);

            verify(productRepository, never()).save(any());
        }

        @Test
        void updateProduct_shouldAllowAdmin_whenAdminIsNotOwner() {
            // given
            TestSecurity.loginAs(USER_ID, "ROLE_ADMIN");
            Product product = product(UUID.randomUUID());
            when(productRepository.findById(product.getProductId())).thenReturn(Optional.of(product));
            when(productRepository.save(product)).thenReturn(product);

            // when
            ProductResponse response = productService.updateProduct(product.getProductId(), request("50"));

            // then
            assertThat(response.specialPrice()).isEqualByComparingTo("500.00");
        }

        @Test
        void deleteProduct_shouldDeleteProductAndImage_whenUserIsOwner() {
            // given
            Product product = product(USER_ID);
            when(productRepository.findById(product.getProductId())).thenReturn(Optional.of(product));

            // when
            productService.deleteProduct(product.getProductId());

            // then
            verify(productRepository).delete(product);
            verify(fileService).deleteImage("images/products/old.png");
        }
    }

    @Nested
    class Stock {

        @Test
        void decreaseStock_shouldThrowNotFound_whenProductDoesNotExist() {
            // given
            UUID productId = UUID.randomUUID();
            when(productRepository.decreaseStock(productId, 3)).thenReturn(0);
            when(productRepository.existsById(productId)).thenReturn(false);

            // when + then
            assertThatThrownBy(() -> productService.decreaseStock(new StockChangeRequest(productId, 3)))
                    .isInstanceOf(ProductNotFoundException.class);
        }

        @Test
        void decreaseStock_shouldThrowInsufficientStock_whenNotEnoughQuantity() {
            // given
            UUID productId = UUID.randomUUID();
            when(productRepository.decreaseStock(productId, 3)).thenReturn(0);
            when(productRepository.existsById(productId)).thenReturn(true);

            // when + then
            assertThatThrownBy(() -> productService.decreaseStock(new StockChangeRequest(productId, 3)))
                    .isInstanceOf(InsufficientStockException.class);
        }

        @Test
        void decreaseStock_shouldSucceed_whenOneRowIsUpdated() {
            // given
            UUID productId = UUID.randomUUID();
            when(productRepository.decreaseStock(productId, 3)).thenReturn(1);

            // when
            productService.decreaseStock(new StockChangeRequest(productId, 3));

            // then
            verify(productRepository, never()).existsById(any());
        }

        @Test
        void increaseStock_shouldThrowNotFound_whenProductDoesNotExist() {
            // given
            UUID productId = UUID.randomUUID();
            when(productRepository.increaseStock(productId, 2)).thenReturn(0);

            // when + then
            assertThatThrownBy(() -> productService.increaseStock(new StockChangeRequest(productId, 2)))
                    .isInstanceOf(ProductNotFoundException.class);
        }
    }
}
