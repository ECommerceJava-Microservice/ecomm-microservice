package com.ecomm.cartservice.cart.messaging.sync.product;

import com.ecomm.cartservice.common.response.ApiResponse;
import com.ecomm.cartservice.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class ProductLookupIT {

    @Autowired
    private ProductLookup productLookup;

    @MockitoBean
    private ProductClient productClient;

    @Test
    void getProduct_shouldCallProductServiceOnlyOnce_whenCalledTwice() {
        // given
        UUID productId = UUID.randomUUID();
        ProductInfo product = new ProductInfo(productId, "iPhone 15", "image.png", 10, new BigDecimal("1000.00"));
        when(productClient.getProduct(productId)).thenReturn(ApiResponse.success(product, "Məhsul"));

        // when
        ProductInfo first = productLookup.getProduct(productId);
        ProductInfo second = productLookup.getProduct(productId);

        // then
        assertThat(first).isEqualTo(product);
        assertThat(second).isEqualTo(product);
        verify(productClient, times(1)).getProduct(productId);
    }
}
