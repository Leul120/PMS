package com.procurement.deliveryinvoiceservice.workflow;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvoiceStatusTest {

    @ParameterizedTest
    @CsvSource({
        "Pending,Approved",
        "Pending,Pending Approval",
        "Pending Approval,Approved",
        "Pending,Disputed",
        "Pending,Rejected",
        "Approved,Partially Paid",
        "Approved,Paid",
        "Approved,Disputed",
        "Partially Paid,Partially Paid",
        "Partially Paid,Paid",
        "Disputed,Approved",
        "Disputed,Rejected",
        "Disputed,Awaiting Correction",
        "Awaiting Correction,Pending"
    })
    void allowsValidTransitions(String from, String to) {
        assertThatCode(() -> InvoiceStatus.validateTransition(from, to))
            .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({
        "Paid,Approved",
        "Paid,Partially Paid",
        "Rejected,Approved",
        "Pending,Paid",
        "Pending,Partially Paid",
        "Partially Paid,Disputed",
        "Partially Paid,Approved",
        "Awaiting Correction,Approved",
        "Awaiting Correction,Paid"
    })
    void rejectsInvalidTransitions(String from, String to) {
        assertThatThrownBy(() -> InvoiceStatus.validateTransition(from, to))
            .isInstanceOf(RuntimeException.class)
            .hasMessageContaining("Invalid invoice status transition");
    }

    @Test
    void sameStatusIsNoOp() {
        assertThatCode(() -> InvoiceStatus.validateTransition(InvoiceStatus.PAID, InvoiceStatus.PAID))
            .doesNotThrowAnyException();
    }

    @Test
    void nullStatusRejected() {
        assertThatThrownBy(() -> InvoiceStatus.validateTransition(null, InvoiceStatus.PAID))
            .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> InvoiceStatus.validateTransition(InvoiceStatus.APPROVED, null))
            .isInstanceOf(RuntimeException.class);
    }

    @Test
    void canRecordPaymentOnlyOnApprovedOrPartiallyPaid() {
        assertThat(InvoiceStatus.canRecordPayment(InvoiceStatus.APPROVED)).isTrue();
        assertThat(InvoiceStatus.canRecordPayment(InvoiceStatus.PARTIALLY_PAID)).isTrue();
        assertThat(InvoiceStatus.canRecordPayment(InvoiceStatus.PENDING)).isFalse();
        assertThat(InvoiceStatus.canRecordPayment(InvoiceStatus.PAID)).isFalse();
        assertThat(InvoiceStatus.canRecordPayment(InvoiceStatus.DISPUTED)).isFalse();
        assertThat(InvoiceStatus.canRecordPayment(InvoiceStatus.REJECTED)).isFalse();
    }
}
