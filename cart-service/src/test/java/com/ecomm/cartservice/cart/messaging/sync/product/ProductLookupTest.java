package com.ecomm.cartservice.cart.messaging.sync.product;

import com.ecomm.cartservice.common.response.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductLookupTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Mock
    private ProductClient productClient;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private ProductLookup productLookup;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        productLookup = new ProductLookup(productClient, redisTemplate, jsonMapper);
    }

    @Test
    void getProduct_shouldReturnCachedProduct_whenPresentInRedis() {
        // given
        UUID productId = UUID.randomUUID();
        ProductInfo product = new ProductInfo(productId, "iPhone 15", "image.png", 10, new BigDecimal("1000.00"));
        when(valueOperations.get("product:" + productId)).thenReturn(jsonMapper.writeValueAsString(product));

        // when
        ProductInfo result = productLookup.getProduct(productId);

        // then
        assertThat(result).isEqualTo(product);
        verifyNoInteractions(productClient);
    }

    @Test
    void getProduct_shouldCallProductServiceAndCache_whenNotInRedis() {
        // given
        UUID productId = UUID.randomUUID();
        ProductInfo product = new ProductInfo(productId, "iPhone 15", "image.png", 10, new BigDecimal("1000.00"));
        when(valueOperations.get("product:" + productId)).thenReturn(null);
        when(productClient.getProduct(productId)).thenReturn(ApiResponse.success(product, "Məhsul"));

        // when
        ProductInfo result = productLookup.getProduct(productId);

        // then
        assertThat(result).isEqualTo(product);
        verify(valueOperations).set(eq("product:" + productId), anyString(), eq(Duration.ofSeconds(60)));
    }
}
