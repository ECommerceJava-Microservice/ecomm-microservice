package com.ecomm.productservice.product.controller;

import com.ecomm.productservice.product.exception.InsufficientStockException;
import com.ecomm.productservice.product.service.ProductService;
import com.ecomm.productservice.security.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InternalProductController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class InternalProductControllerTest {

    private static final String DECREASE_URL = "/api/v1/internal/products/stock/decrease";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @MockitoBean
    private JwtUtils jwtUtils;

    @Test
    void decreaseStock_shouldReturn400_whenQuantityIsZero() throws Exception {
        mockMvc.perform(patch(DECREASE_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\": \"%s\", \"quantity\": 0}".formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.quantity").value("Miqdar ən azı 1 olmalıdır"));

        verifyNoInteractions(productService);
    }

    @Test
    void decreaseStock_shouldReturn409_whenStockIsInsufficient() throws Exception {
        // given
        when(productService.decreaseStock(any())).thenThrow(new InsufficientStockException("Stokda kifayət qədər məhsul yoxdur"));

        // when + then
        mockMvc.perform(patch(DECREASE_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\": \"%s\", \"quantity\": 5}".formatted(UUID.randomUUID())))
                .andExpect(status().isConflict());
    }
}
