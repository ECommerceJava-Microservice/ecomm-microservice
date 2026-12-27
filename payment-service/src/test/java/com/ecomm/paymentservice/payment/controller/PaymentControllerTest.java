package com.ecomm.paymentservice.payment.controller;

import com.ecomm.paymentservice.payment.exception.PaymentAlreadyExistsException;
import com.ecomm.paymentservice.payment.service.PaymentService;
import com.ecomm.paymentservice.security.JwtUtils;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private JwtUtils jwtUtils;

    @Test
    void createPaymentIntent_shouldReturn400_whenPaymentMethodIsMissing() throws Exception {
        mockMvc.perform(post("/api/v1/payments/intent")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\": \"%s\"}".formatted(UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.paymentMethod").value("Ödəniş üsulu seçilməlidir"));

        verifyNoInteractions(paymentService);
    }

    @Test
    void createPaymentIntent_shouldReturn409_whenPaymentAlreadyExists() throws Exception {
        // given
        when(paymentService.createPaymentIntent(any())).thenThrow(new PaymentAlreadyExistsException());

        // when + then
        mockMvc.perform(post("/api/v1/payments/intent")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\": \"%s\", \"paymentMethod\": \"CASH_ON_DELIVERY\"}".formatted(UUID.randomUUID())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Bu sifariş üçün ödəniş artıq mövcuddur"));
    }

    @Test
    void getAllPayments_shouldReturn400_whenPageNumberIsNegative() throws Exception {
        mockMvc.perform(get("/api/v1/payments/all").param("pageNumber", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.pageNumber").exists());

        verifyNoInteractions(paymentService);
    }

    @Test
    void getAllPayments_shouldReturn400_whenPageSizeIsTooLarge() throws Exception {
        mockMvc.perform(get("/api/v1/payments/all").param("pageSize", "1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.pageSize").exists());

        verifyNoInteractions(paymentService);
    }
}
