package com.ecomm.paymentservice.payment.service.impl;

import com.ecomm.paymentservice.common.response.ApiResponse;
import com.ecomm.paymentservice.payment.dto.request.PaymentRequest;
import com.ecomm.paymentservice.payment.dto.response.PaymentIntentResponse;
import com.ecomm.paymentservice.payment.dto.response.PaymentResponse;
import com.ecomm.paymentservice.payment.entity.Payment;
import com.ecomm.paymentservice.payment.entity.PaymentMethod;
import com.ecomm.paymentservice.payment.entity.PaymentStatus;
import com.ecomm.paymentservice.payment.exception.OrderNotPayableException;
import com.ecomm.paymentservice.payment.exception.PaymentAccessDeniedException;
import com.ecomm.paymentservice.payment.exception.PaymentAlreadyCompletedException;
import com.ecomm.paymentservice.payment.exception.PaymentAlreadyExistsException;
import com.ecomm.paymentservice.payment.exception.PaymentConfirmForbiddenException;
import com.ecomm.paymentservice.payment.exception.PaymentMethodNotActiveException;
import com.ecomm.paymentservice.payment.exception.PaymentNotFoundException;
import com.ecomm.paymentservice.payment.exception.PaymentNotRefundableException;
import com.ecomm.paymentservice.payment.mapper.PaymentMapper;
import com.ecomm.paymentservice.payment.messaging.async.payment.OrderStatusPort;
import com.ecomm.paymentservice.payment.messaging.sync.order.OrderClient;
import com.ecomm.paymentservice.payment.messaging.sync.order.OrderInfo;
import com.ecomm.paymentservice.payment.repository.PaymentRepository;
import com.ecomm.paymentservice.payment.service.PaymentGatewayService;
import com.ecomm.paymentservice.support.TestSecurity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final String TRANSACTION_ID = "COD-123";

    @Mock
    private PaymentRepository paymentRepository;
    @Spy
    private PaymentMapper paymentMapper = Mappers.getMapper(PaymentMapper.class);
    @Mock
    private OrderClient orderClient;
    @Mock
    private OrderStatusPort orderStatusPort;
    @Mock
    private PaymentGatewayService codGateway;

    private PaymentServiceImpl paymentService;

    @BeforeEach
    void setUp() {
        lenient().when(codGateway.getSupportedMethod()).thenReturn(PaymentMethod.CASH_ON_DELIVERY);
        paymentService = new PaymentServiceImpl(
                paymentRepository, paymentMapper, orderClient, orderStatusPort, List.of(codGateway));
        TestSecurity.loginAs(USER_ID);
    }

    @AfterEach
    void logout() {
        TestSecurity.logout();
    }

    private void mockOrder(String status) {
        when(orderClient.getOrderById(ORDER_ID))
                .thenReturn(ApiResponse.success(new OrderInfo(ORDER_ID, status, new BigDecimal("250.00")), "Sifariş"));
    }

    private Payment createPayment(UUID ownerId, PaymentStatus status) {
        return Payment.builder()
                .paymentId(UUID.randomUUID())
                .orderId(ORDER_ID)
                .userId(ownerId)
                .paymentMethod(PaymentMethod.CASH_ON_DELIVERY)
                .paymentStatus(status)
                .amount(new BigDecimal("250.00"))
                .gatewayTransactionId(TRANSACTION_ID)
                .build();
    }

    @Nested
    class CreatePaymentIntent {

        @Test
        void createPaymentIntent_shouldThrowMethodNotActive_whenNoGatewaySupportsIt() {
            // when + then
            assertThatThrownBy(() -> paymentService.createPaymentIntent(new PaymentRequest(ORDER_ID, PaymentMethod.STRIPE)))
                    .isInstanceOf(PaymentMethodNotActiveException.class)
                    .hasMessageContaining("STRIPE");

            verifyNoInteractions(orderClient, paymentRepository);
        }

        @Test
        void createPaymentIntent_shouldThrowNotPayable_whenOrderIsNotPending() {
            // given
            mockOrder("CONFIRMED");

            // when + then
            assertThatThrownBy(() -> paymentService.createPaymentIntent(
                    new PaymentRequest(ORDER_ID, PaymentMethod.CASH_ON_DELIVERY)))
                    .isInstanceOf(OrderNotPayableException.class);

            verifyNoInteractions(paymentRepository);
        }

        @Test
        void createPaymentIntent_shouldThrowAlreadyExists_whenOrderHasPayment() {
            // given
            mockOrder("PENDING");
            when(paymentRepository.existsByOrderId(ORDER_ID)).thenReturn(true);

            // when + then
            assertThatThrownBy(() -> paymentService.createPaymentIntent(
                    new PaymentRequest(ORDER_ID, PaymentMethod.CASH_ON_DELIVERY)))
                    .isInstanceOf(PaymentAlreadyExistsException.class);

            verify(paymentRepository, never()).save(any());
        }

        @Test
        void createPaymentIntent_shouldSavePendingPaymentWithTransactionId_whenOrderIsPayable() {
            // given
            UUID paymentId = UUID.randomUUID();
            mockOrder("PENDING");
            when(paymentRepository.existsByOrderId(ORDER_ID)).thenReturn(false);
            when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
                Payment payment = invocation.getArgument(0);
                if (payment.getPaymentId() == null) {
                    payment.setPaymentId(paymentId);
                }
                return payment;
            });
            when(codGateway.createPaymentIntent(any(Payment.class)))
                    .thenReturn(new PaymentIntentResponse(null, "COD-" + paymentId, ORDER_ID));

            // when
            ApiResponse<PaymentIntentResponse> response = paymentService.createPaymentIntent(
                    new PaymentRequest(ORDER_ID, PaymentMethod.CASH_ON_DELIVERY));

            // then
            assertThat(response.data().paymentIntentId()).isEqualTo("COD-" + paymentId);

            ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
            verify(paymentRepository, times(2)).save(paymentCaptor.capture());
            Payment savedPayment = paymentCaptor.getValue();
            assertThat(savedPayment.getUserId()).isEqualTo(USER_ID);
            assertThat(savedPayment.getAmount()).isEqualByComparingTo("250.00");
            assertThat(savedPayment.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
            assertThat(savedPayment.getGatewayTransactionId()).isEqualTo("COD-" + paymentId);
        }

        @Test
        void createPaymentIntent_shouldDeletePayment_whenGatewayFails() {
            // given
            mockOrder("PENDING");
            when(paymentRepository.existsByOrderId(ORDER_ID)).thenReturn(false);
            when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(codGateway.createPaymentIntent(any(Payment.class))).thenThrow(new RuntimeException("Gateway xətası"));

            // when + then
            assertThatThrownBy(() -> paymentService.createPaymentIntent(
                    new PaymentRequest(ORDER_ID, PaymentMethod.CASH_ON_DELIVERY)))
                    .hasMessage("Gateway xətası");

            verify(paymentRepository).delete(any(Payment.class));
        }
    }

    @Nested
    class ConfirmPayment {

        @Test
        void confirmPayment_shouldThrowNotFound_whenTransactionIsUnknown() {
            // given
            when(paymentRepository.findByGatewayTransactionId(TRANSACTION_ID)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> paymentService.confirmPayment(TRANSACTION_ID))
                    .isInstanceOf(PaymentNotFoundException.class);
        }

        @Test
        void confirmPayment_shouldThrowAlreadyCompleted_whenPaymentSucceeded() {
            // given
            Payment payment = createPayment(USER_ID, PaymentStatus.SUCCEEDED);
            when(paymentRepository.findByGatewayTransactionId(TRANSACTION_ID)).thenReturn(Optional.of(payment));

            // when + then
            assertThatThrownBy(() -> paymentService.confirmPayment(TRANSACTION_ID))
                    .isInstanceOf(PaymentAlreadyCompletedException.class);

            verifyNoInteractions(orderStatusPort);
        }

        @Test
        void confirmPayment_shouldNotChangeAnything_whenGatewayRejects() {
            // given
            Payment payment = createPayment(USER_ID, PaymentStatus.PENDING);
            when(paymentRepository.findByGatewayTransactionId(TRANSACTION_ID)).thenReturn(Optional.of(payment));
            doThrow(new PaymentConfirmForbiddenException()).when(codGateway).confirm(payment, TRANSACTION_ID);

            // when + then
            assertThatThrownBy(() -> paymentService.confirmPayment(TRANSACTION_ID))
                    .isInstanceOf(PaymentConfirmForbiddenException.class);

            assertThat(payment.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
            verify(paymentRepository, never()).save(any());
            verifyNoInteractions(orderStatusPort);
        }

        @Test
        void confirmPayment_shouldMarkSucceededAndConfirmOrder_whenGatewayAccepts() {
            // given
            Payment payment = createPayment(USER_ID, PaymentStatus.PENDING);
            when(paymentRepository.findByGatewayTransactionId(TRANSACTION_ID)).thenReturn(Optional.of(payment));
            when(paymentRepository.save(payment)).thenReturn(payment);

            // when
            ApiResponse<PaymentResponse> response = paymentService.confirmPayment(TRANSACTION_ID);

            // then
            assertThat(response.data().paymentStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
            verify(codGateway).confirm(payment, TRANSACTION_ID);
            verify(orderStatusPort).confirmOrder(ORDER_ID);
        }
    }

    @Nested
    class RefundPayment {

        @Test
        void refundPayment_shouldThrowNotRefundable_whenPaymentIsNotSucceeded() {
            // given
            Payment payment = createPayment(USER_ID, PaymentStatus.PENDING);
            when(paymentRepository.findById(payment.getPaymentId())).thenReturn(Optional.of(payment));

            // when + then
            assertThatThrownBy(() -> paymentService.refundPayment(payment.getPaymentId()))
                    .isInstanceOf(PaymentNotRefundableException.class);

            verifyNoInteractions(orderStatusPort);
        }

        @Test
        void refundPayment_shouldMarkRefundedAndCancelOrder_whenPaymentSucceeded() {
            // given
            Payment payment = createPayment(USER_ID, PaymentStatus.SUCCEEDED);
            when(paymentRepository.findById(payment.getPaymentId())).thenReturn(Optional.of(payment));
            when(paymentRepository.save(payment)).thenReturn(payment);

            // when
            ApiResponse<PaymentResponse> response = paymentService.refundPayment(payment.getPaymentId());

            // then
            assertThat(response.data().paymentStatus()).isEqualTo(PaymentStatus.REFUNDED);
            verify(codGateway).refund(payment);
            verify(orderStatusPort).cancelOrder(ORDER_ID);
        }
    }

    @Nested
    class GetPaymentByOrder {

        @Test
        void getPaymentByOrder_shouldReturnPayment_whenUserIsOwner() {
            // given
            when(paymentRepository.findByOrderId(ORDER_ID)).thenReturn(Optional.of(createPayment(USER_ID, PaymentStatus.PENDING)));

            // when
            ApiResponse<PaymentResponse> response = paymentService.getPaymentByOrder(ORDER_ID);

            // then
            assertThat(response.data().orderId()).isEqualTo(ORDER_ID);
        }

        @Test
        void getPaymentByOrder_shouldThrowAccessDenied_whenUserIsNotOwnerOrAdmin() {
            // given
            when(paymentRepository.findByOrderId(ORDER_ID))
                    .thenReturn(Optional.of(createPayment(UUID.randomUUID(), PaymentStatus.PENDING)));

            // when + then
            assertThatThrownBy(() -> paymentService.getPaymentByOrder(ORDER_ID))
                    .isInstanceOf(PaymentAccessDeniedException.class);
        }

        @Test
        void getPaymentByOrder_shouldReturnPayment_whenAdminViewsOthersPayment() {
            // given
            TestSecurity.loginAs(USER_ID, "ROLE_ADMIN");
            when(paymentRepository.findByOrderId(ORDER_ID))
                    .thenReturn(Optional.of(createPayment(UUID.randomUUID(), PaymentStatus.PENDING)));

            // when
            ApiResponse<PaymentResponse> response = paymentService.getPaymentByOrder(ORDER_ID);

            // then
            assertThat(response.data().orderId()).isEqualTo(ORDER_ID);
        }
    }
}
