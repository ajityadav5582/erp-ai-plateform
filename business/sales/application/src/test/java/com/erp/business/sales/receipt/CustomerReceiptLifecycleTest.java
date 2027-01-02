package com.erp.business.sales.receipt;

import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.domain.CustomerType;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.domain.PaymentMethod;
import com.erp.business.sales.receipt.domain.ReceiptStatus;
import com.erp.business.sales.receipt.dto.CreateReceiptRequest;
import com.erp.business.sales.receipt.dto.ReceiptAllocationRequest;
import com.erp.business.sales.receipt.dto.ReceiptDecisionRequest;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptAllocationRepository;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.business.sales.receipt.mapper.CustomerReceiptMapper;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.shared.event.CustomerReceiptCancelledEvent;
import com.erp.platform.shared.event.CustomerReceiptPostedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerReceiptLifecycleTest {
    @Mock CustomerReceiptRepository receiptRepository;
    @Mock CustomerReceiptAllocationRepository allocationRepository;
    @Mock CustomerRepository customerRepository;
    @Mock SalesInvoiceService salesInvoiceService;
    @Mock CustomerReceiptMapper receiptMapper;
    @Mock SalesDocumentNumberService documentNumberService;
    @Mock BusinessContextAccessor context;
    @Mock ApplicationEventPublisher eventPublisher;

    private CustomerReceiptServiceImpl service;
    private Customer customer;

    @BeforeEach
    void setUp() {
        service = new CustomerReceiptServiceImpl(receiptRepository, allocationRepository, customerRepository,
                salesInvoiceService, receiptMapper, documentNumberService, context, eventPublisher);
        customer = Customer.builder().name("Acme").code("ACME").type(CustomerType.WHOLESALE).build();
        customer.setId(42L);
        customer.assignScope(1L, 2L);
        when(context.findFiscalYearId()).thenReturn(null);
        when(context.getUserId()).thenReturn("tester");
        when(documentNumberService.nextNumber(anyLong(), anyLong(), anyLong(), anyString(), anyString(), anyString()))
                .thenReturn("RCT-TEST-1");
        lenient().when(customerRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 42L)).thenReturn(Optional.of(customer));
        when(receiptRepository.save(any(CustomerReceipt.class))).thenAnswer(invocation -> {
            CustomerReceipt receipt = invocation.getArgument(0);
            if (receipt.getId() == null) receipt.setId(901L);
            return receipt;
        });
    }

    @Test
    void autoAllocateUsesFifoAndLeavesExcessAsAdvance() {
        SalesInvoiceResponse earlierDue = invoice(10L, "INV-10", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1), "60.00");
        SalesInvoiceResponse laterDue = invoice(11L, "INV-11", LocalDate.of(2026, 1, 2),
                LocalDate.of(2026, 3, 1), "40.00");
        when(salesInvoiceService.listOutstandingInvoices(1L, 2L)).thenReturn(List.of(laterDue, earlierDue));
        when(salesInvoiceService.getInvoiceById(1L, 2L, 10L)).thenReturn(earlierDue);
        when(salesInvoiceService.getInvoiceById(1L, 2L, 11L)).thenReturn(laterDue);

        service.createReceipt(1L, 2L, new CreateReceiptRequest(null, 42L, bd("120.00"),
                PaymentMethod.CASH, LocalDate.of(2026, 4, 1), null, null, List.of(), true, false, null));

        ArgumentCaptor<CustomerReceipt> saved = ArgumentCaptor.forClass(CustomerReceipt.class);
        verify(receiptRepository).save(saved.capture());
        CustomerReceipt receipt = saved.getValue();
        assertEquals(2, receipt.getAllocations().size());
        assertEquals(10L, receipt.getAllocations().get(0).getSalesInvoiceId());
        assertEquals(0, bd("60.00").compareTo(receipt.getAllocations().get(0).getAllocatedAmount()));
        assertEquals(11L, receipt.getAllocations().get(1).getSalesInvoiceId());
        assertEquals(0, bd("40.00").compareTo(receipt.getAllocations().get(1).getAllocatedAmount()));
        assertEquals(bd("20.0000"), receipt.getUnallocatedAmount());
        verify(salesInvoiceService).recordPayment(1L, 2L, 10L, bd("60.00"));
        verify(salesInvoiceService).recordPayment(1L, 2L, 11L, bd("40.00"));
    }

    @Test
    void cancellingPostedReceiptEmitsFinanceReversalEvent() {
        SalesInvoiceResponse invoice = invoice(10L, "INV-10", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1), "100.00");
        when(salesInvoiceService.getInvoiceById(1L, 2L, 10L)).thenReturn(invoice);

        service.createReceipt(1L, 2L, new CreateReceiptRequest(10L, null, bd("50.00"),
                PaymentMethod.BANK_TRANSFER, LocalDate.of(2026, 4, 1), "TRX1", null, null));
        ArgumentCaptor<CustomerReceipt> captor = ArgumentCaptor.forClass(CustomerReceipt.class);
        verify(receiptRepository, atLeastOnce()).save(captor.capture());
        CustomerReceipt receipt = captor.getAllValues().get(0);
        when(receiptRepository.findByTenantIdAndCompanyIdAndId(1L, 2L, 901L)).thenReturn(Optional.of(receipt));

        service.cancelReceipt(1L, 2L, 901L, new ReceiptDecisionRequest("entered in error"));

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(event.capture());
        assertTrue(event.getAllValues().stream().anyMatch(CustomerReceiptCancelledEvent.class::isInstance));
        assertEquals(ReceiptStatus.CANCELLED, receipt.getStatus());
        verify(salesInvoiceService).reversePayment(eq(1L), eq(2L), eq(10L), argThat(v -> v.compareTo(bd("50.00")) == 0));
    }

    @Test
    void postDatedChequeOnlySettlesOnClearAndCanThenBeBounced() {
        SalesInvoiceResponse invoice = invoice(10L, "INV-10", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 2, 1), "100.00");
        when(salesInvoiceService.getInvoiceById(1L, 2L, 10L)).thenReturn(invoice);

        service.createReceipt(1L, 2L, new CreateReceiptRequest(10L, null, bd("50.00"),
                PaymentMethod.CHEQUE, LocalDate.of(2026, 4, 1), "CHQ1", null,
                null, false, true, LocalDate.of(2026, 5, 1)));
        ArgumentCaptor<CustomerReceipt> captor = ArgumentCaptor.forClass(CustomerReceipt.class);
        verify(receiptRepository).save(captor.capture());
        CustomerReceipt receipt = captor.getValue();
        assertEquals(ReceiptStatus.PENDING_CLEARANCE, receipt.getStatus());
        verify(salesInvoiceService, never()).recordPayment(anyLong(), anyLong(), anyLong(), any());

        when(receiptRepository.findByTenantIdAndCompanyIdAndIdForUpdate(1L, 2L, 901L))
                .thenReturn(Optional.of(receipt));
        service.clearCheque(1L, 2L, 901L);
        assertEquals(ReceiptStatus.POSTED, receipt.getStatus());
        verify(salesInvoiceService).recordPayment(eq(1L), eq(2L), eq(10L), argThat(v -> v.compareTo(bd("50.00")) == 0));

        service.bounceCheque(1L, 2L, 901L, "insufficient funds");
        assertEquals(ReceiptStatus.BOUNCED, receipt.getStatus());
        assertEquals("insufficient funds", receipt.getBounceReason());
        verify(salesInvoiceService).reversePayment(eq(1L), eq(2L), eq(10L), argThat(v -> v.compareTo(bd("50.00")) == 0));
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(event.capture());
        assertTrue(event.getAllValues().stream().anyMatch(CustomerReceiptPostedEvent.class::isInstance));
        assertTrue(event.getAllValues().stream().anyMatch(CustomerReceiptCancelledEvent.class::isInstance));
    }

    private SalesInvoiceResponse invoice(Long id, String number, LocalDate date, LocalDate dueDate, String balance) {
        return new SalesInvoiceResponse(id, 1L, 2L, number, 3L, 4L, null, null, null, null,
                42L, "ACME", "Acme", null, date, null, dueDate, true, "NPR",
                SalesInvoiceStatus.ISSUED, bd(balance), bd(balance), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, bd(balance), BigDecimal.ZERO, bd(balance), null, List.of(), 0);
    }

    private BigDecimal bd(String value) { return new BigDecimal(value); }
}
