package com.ecomm.orderservice.order.controller;

import com.ecomm.orderservice.order.exception.OrderCannotBeCancelledException;
import com.ecomm.orderservice.order.exception.OrderNotFoundException;
import com.ecomm.orderservice.order.service.OrderService;
import com.ecomm.orderservice.security.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private JwtUtils jwtUtils;

    @Test
    void placeOrder_shouldReturn400_whenAddressIdIsMissing() throws Exception {
        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\": \"Zəng edin\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation xətası"))
                .andExpect(jsonPath("$.errors.addressId").value("Ünvan seçilməlidir"));

        verifyNoInteractions(orderService);
    }

    @Test
    void getMyOrders_shouldReturn400_whenPageSizeIsTooLarge() throws Exception {
        mockMvc.perform(get("/api/v1/orders").param("pageSize", "1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.pageSize").exists());

        verifyNoInteractions(orderService);
    }

    @Test
    void getOrderById_shouldReturn404_whenOrderDoesNotExist() throws Exception {
        // given
        UUID orderId = UUID.randomUUID();
        when(orderService.getOrderById(orderId)).thenThrow(new OrderNotFoundException());

        // when + then
        mockMvc.perform(get("/api/v1/orders/{orderId}", orderId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Sifariş tapılmadı"));
    }

    @Test
    void cancelOrder_shouldReturn400_whenOrderCannotBeCancelled() throws Exception {
        // given
        UUID orderId = UUID.randomUUID();
        when(orderService.cancelOrder(orderId)).thenThrow(new OrderCannotBeCancelledException());

        // when + then
        mockMvc.perform(patch("/api/v1/orders/{orderId}/cancel", orderId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Yalnız gözləmədə olan sifarişlər ləğv edilə bilər"));
    }
}