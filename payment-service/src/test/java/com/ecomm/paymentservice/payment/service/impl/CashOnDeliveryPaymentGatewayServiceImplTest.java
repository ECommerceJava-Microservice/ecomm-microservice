package com.ecomm.paymentservice.payment.service.impl;

import com.ecomm.paymentservice.payment.dto.response.PaymentIntentResponse;
import com.ecomm.paymentservice.payment.entity.Payment;
import com.ecomm.paymentservice.payment.entity.PaymentMethod;
import com.ecomm.paymentservice.payment.exception.PaymentConfirmForbiddenException;
import com.ecomm.paymentservice.support.TestSecurity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CashOnDeliveryPaymentGatewayServiceImplTest {

    private final CashOnDeliveryPaymentGatewayServiceImpl gateway = new CashOnDeliveryPaymentGatewayServiceImpl();

    @AfterEach
    void logout() {
        TestSecurity.logout();
    }

    @Test
    void getSupportedMethod_shouldBeCashOnDelivery() {
        assertThat(gateway.getSupportedMethod()).isEqualTo(PaymentMethod.CASH_ON_DELIVERY);
    }

    @Test
    void createPaymentIntent_shouldReturnCodTransactionWithoutClientSecret() {
        // given
        Payment payment = Payment.builder()
                .paymentId(UUID.randomUUID())
                .orderId(UUID.randomUUID())
                .build();

        // when
        PaymentIntentResponse response = gateway.createPaymentIntent(payment);

        // then
        assertThat(response.paymentIntentId()).isEqualTo("COD-" + payment.getPaymentId());
        assertThat(response.clientSecret()).isNull();
        assertThat(response.orderId()).isEqualTo(payment.getOrderId());
    }

    @Test
    void confirm_shouldThrowForbidden_whenUserIsNotAdmin() {
        // given
        TestSecurity.loginAs(UUID.randomUUID());

        // when + then
        assertThatThrownBy(() -> gateway.confirm(new Payment(), "COD-1"))
                .isInstanceOf(PaymentConfirmForbiddenException.class);
    }

    @Test
    void confirm_shouldPass_whenUserIsAdmin() {
        // given
        TestSecurity.loginAs(UUID.randomUUID(), "ROLE_ADMIN");

        // when + then
        assertThatCode(() -> gateway.confirm(new Payment(), "COD-1")).doesNotThrowAnyException();
    }
}
