package com.ecomm.productservice.product.service.impl;

import com.ecomm.productservice.category.entity.Category;
import com.ecomm.productservice.category.repository.CategoryRepository;
import com.ecomm.productservice.product.dto.request.StockChangeRequest;
import com.ecomm.productservice.product.entity.Product;
import com.ecomm.productservice.product.exception.InsufficientStockException;
import com.ecomm.productservice.product.repository.ProductRepository;
import com.ecomm.productservice.product.service.ProductService;
import com.ecomm.productservice.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
public class ProductStockIT {

    @Autowired
    private ProductService productService;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CategoryRepository categoryRepository;

    @Test
    void decreaseStock_shouldNeverGoBelowZero() {
        // given
        Product product = saveProduct(categoryRepository, productRepository, 5);
        StockChangeRequest request = new StockChangeRequest(product.getProductId(), 3);

        // when
        productService.decreaseStock(request);

        // then
        assertThat(quantityOf(product)).isEqualTo(2);
        assertThatThrownBy(() -> productService.decreaseStock(request))
                .isInstanceOf(InsufficientStockException.class);
        assertThat(quantityOf(product)).isEqualTo(2);
    }

    private int quantityOf(Product product) {
        return productRepository.findById(product.getProductId()).orElseThrow().getQuantity();
    }

    public static Product saveProduct(CategoryRepository categoryRepository, ProductRepository productRepository, int quantity) {
        Category category = categoryRepository.save(Category.builder()
                .categoryName("IT-" + UUID.randomUUID().toString().substring(0, 8))
                .path("")
                .build());
        return productRepository.save(Product.builder()
                .productName("Test məhsul")
                .description("İnteqrasiya testi üçün məhsul")
                .quantity(quantity)
                .price(new BigDecimal("100.00"))
                .category(category)
                .createdBy(UUID.randomUUID())
                .build());
    }
}
