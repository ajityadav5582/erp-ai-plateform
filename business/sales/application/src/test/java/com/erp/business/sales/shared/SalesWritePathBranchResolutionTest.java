package com.erp.business.sales.shared;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.sales.customer.CustomerCreditService;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.domain.CustomerType;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.SalesInvoiceService;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.SalesInvoiceLineResponse;
import com.erp.business.sales.invoice.dto.SalesInvoiceResponse;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.quotation.SalesQuotationServiceImpl;
import com.erp.business.sales.quotation.domain.SalesQuotation;
import com.erp.business.sales.quotation.domain.SalesQuotationLine;
import com.erp.business.sales.quotation.dto.SalesQuotationResponse;
import com.erp.business.sales.quotation.infrastructure.persistence.SalesQuotationRepository;
import com.erp.business.sales.quotation.mapper.SalesQuotationMapper;
import com.erp.business.sales.receipt.CustomerReceiptServiceImpl;
import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.domain.PaymentMethod;
import com.erp.business.sales.receipt.dto.CreateReceiptRequest;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptAllocationRepository;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.business.sales.receipt.mapper.CustomerReceiptMapper;
import com.erp.business.sales.salesorder.SalesOrderService;
import com.erp.business.sales.salesorder.SalesOrderServiceImpl;
import com.erp.business.sales.salesorder.domain.SalesOrder;
import com.erp.business.sales.salesorder.dto.CreateSalesOrderRequest;
import com.erp.business.sales.salesorder.dto.SalesOrderLineRequest;
import com.erp.business.sales.salesorder.dto.SalesOrderResponse;
import com.erp.business.sales.salesorder.infrastructure.persistence.SalesOrderRepository;
import com.erp.business.sales.salesorder.mapper.SalesOrderMapper;
import com.erp.business.sales.salesreturn.SalesReturnServiceImpl;
import com.erp.business.sales.salesreturn.domain.SalesReturn;
import com.erp.business.sales.salesreturn.dto.CreateReturnRequest;
import com.erp.business.sales.salesreturn.dto.ReturnLineRequest;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.business.sales.salesreturn.mapper.SalesReturnMapper;
import com.erp.business.sales.shared.numbering.SalesDocumentNumberService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.domain.Branch;
import com.erp.platform.identity.infrastructure.persistence.BranchRepository;
import com.erp.platform.identity.infrastructure.persistence.UserBranchRepository;
import com.erp.platform.identity.application.IdentityBranchContextResolver;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SalesWritePathBranchResolutionTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long HO_BRANCH_ID = 55L;
    private static final Long WH_BRANCH_ID = 66L;

    @Mock private SalesOrderRepository orderRepository;
    @Mock private SalesQuotationRepository quotationRepository;
    @Mock private SalesQuotationMapper quotationMapper;
    @Mock private SalesOrderService salesOrderService;
    @Mock private SalesOrderMapper orderMapper;
    @Mock private SalesReturnRepository returnRepository;
    @Mock private SalesInvoiceService salesInvoiceService;
    @Mock private SalesInvoiceRepository invoiceRepository;
    @Mock private CustomerReceiptRepository receiptRepository;
    @Mock private CustomerReceiptAllocationRepository allocationRepository;
    @Mock private CustomerReceiptMapper receiptMapper;
    @Mock private CustomerRepository customerRepository;
    @Mock private ItemService itemService;
    @Mock private StockMovementService stockMovementService;
    @Mock private WarehouseService warehouseService;
    @Mock private CustomerCreditService customerCreditService;
    @Mock private IrdOutboxService irdOutboxService;
    @Mock private SalesDocumentNumberService documentNumberService;
    @Mock private BranchRepository branchRepository;
    @Mock private UserBranchRepository userBranchRepository;

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    private BusinessContextAccessor buildRealAccessorWithHo() {
        Branch ho = Branch.create(TENANT_ID, COMPANY_ID, "HO", "Head Office");
        ho.markAsHeadOffice();
        ReflectionTestUtils.setField(ho, "id", HO_BRANCH_ID);
        when(branchRepository.findByCompanyId(COMPANY_ID)).thenReturn(List.of(ho));

        BusinessContextAccessor accessor = new BusinessContextAccessor();
        accessor.setBranchContextResolver(new IdentityBranchContextResolver(branchRepository, userBranchRepository));
        return accessor;
    }

    @Test
    @DisplayName("SalesOrderServiceImpl.createOrder resolves HO branchId > 0 without BranchScopeGuard and passes it to sequence")
    void createOrderResolvesHoBranchWithoutGuardAndPassesToSequence() {
        BusinessContextAccessor accessor = buildRealAccessorWithHo();
        SalesOrderServiceImpl service = new SalesOrderServiceImpl(
                orderRepository, customerRepository, itemService, orderMapper,
                documentNumberService, accessor, stockMovementService, warehouseService, customerCreditService);

        Customer customer = Customer.builder().code("CUST-1").name("Customer One").currency("NPR")
                .type(CustomerType.WHOLESALE).isActive(true).build();
        customer.setId(7L);
        when(customerRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 7L))
                .thenReturn(Optional.of(customer));

        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(101L);
        when(item.getSku()).thenReturn("SKU-1");
        when(item.getName()).thenReturn("Item One");
        when(item.getIsActive()).thenReturn(true);
        when(item.getIsStockable()).thenReturn(false);
        when(itemService.findById(101L)).thenReturn(Optional.of(item));

        when(documentNumberService.nextNumber(TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "SALES_ORDER", "CY2027", "SO-"))
                .thenReturn("SO-000001");
        when(orderRepository.save(any(SalesOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderMapper.toResponse(any(SalesOrder.class))).thenReturn(mock(SalesOrderResponse.class));

        CreateSalesOrderRequest req = new CreateSalesOrderRequest(
                7L, LocalDate.of(2027, 1, 2), null, null, null, null, null, null,
                List.of(new SalesOrderLineRequest(101L, "PCS", BigDecimal.ONE, BigDecimal.TEN, null, null, "line")));

        service.createOrder(TENANT_ID, COMPANY_ID, req);

        verify(documentNumberService).nextNumber(TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "SALES_ORDER", "CY2027", "SO-");
        ArgumentCaptor<SalesOrder> captor = ArgumentCaptor.forClass(SalesOrder.class);
        verify(orderRepository).save(captor.capture());
        assertThat(captor.getValue().getBranchId()).isEqualTo(HO_BRANCH_ID);
    }

    @Test
    @DisplayName("SalesQuotationServiceImpl.convertToSalesOrder resolves valid branchId > 0 even when quotation.branchId is null")
    void convertToSalesOrderResolvesBranchFromWarehouseWhenQuotationBranchIsNull() {
        BusinessContextAccessor accessor = new BusinessContextAccessor();
        accessor.setBranchContextResolver(new IdentityBranchContextResolver(branchRepository, userBranchRepository));
        SalesQuotationServiceImpl service = new SalesQuotationServiceImpl(
                quotationRepository, customerRepository, itemService, salesOrderService,
                quotationMapper, documentNumberService, accessor);
        service.setWarehouseService(warehouseService);

        SalesQuotation quotation = SalesQuotation.draft(
                "QT-001", LocalDate.of(2027, 1, 2), LocalDate.of(2027, 2, 2),
                7L, "CUST-1", "Customer One", null, "NPR",
                null, null, 20L, null, null, null);
        quotation.assignScope(TENANT_ID, COMPANY_ID);
        quotation.addLine(SalesQuotationLine.create(1, 101L, "SKU-1", "Item", "PCS",
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, "desc"));
        when(quotationRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 300L))
                .thenReturn(Optional.of(quotation));

        WarehouseService.WarehouseResponse wh = mock(WarehouseService.WarehouseResponse.class);
        when(wh.getBranchId()).thenReturn(WH_BRANCH_ID);
        when(warehouseService.findById(20L)).thenReturn(Optional.of(wh));
        when(salesOrderService.createOrder(eq(TENANT_ID), eq(COMPANY_ID), any(CreateSalesOrderRequest.class)))
                .thenReturn(mock(SalesOrderResponse.class));

        service.convertToSalesOrder(TENANT_ID, COMPANY_ID, 300L);

        ArgumentCaptor<CreateSalesOrderRequest> reqCaptor = ArgumentCaptor.forClass(CreateSalesOrderRequest.class);
        verify(salesOrderService).createOrder(eq(TENANT_ID), eq(COMPANY_ID), reqCaptor.capture());
        assertThat(reqCaptor.getValue().branchId()).isEqualTo(WH_BRANCH_ID);
    }

    @Test
    @DisplayName("SalesReturnServiceImpl.createReturn resolves HO branchId > 0 for legacy NULL-branch invoice")
    void createReturnResolvesHoBranchForLegacyNullBranchInvoice() {
        BusinessContextAccessor accessor = buildRealAccessorWithHo();
        SalesReturnServiceImpl service = new SalesReturnServiceImpl(
                returnRepository, salesInvoiceService, itemService, stockMovementService,
                new SalesReturnMapper(), documentNumberService, accessor, irdOutboxService,
                invoiceRepository, receiptRepository);

        SalesInvoiceResponse legacyInvoice = new SalesInvoiceResponse(
                501L, TENANT_ID, COMPANY_ID, "INV-OLD", null, null, null, null, null, null,
                7L, "CUST-1", "Customer One", null, LocalDate.of(2027, 1, 1), null,
                LocalDate.of(2027, 1, 31), true, "NPR", SalesInvoiceStatus.ISSUED,
                new BigDecimal("100.00"), new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("13.00"), BigDecimal.ZERO, new BigDecimal("113.00"),
                BigDecimal.ZERO, new BigDecimal("113.00"), null,
                List.of(new SalesInvoiceLineResponse(1L, 1, 101L, "SKU-1", "Item", "PCS",
                        new BigDecimal("5"), new BigDecimal("20.00"), BigDecimal.ZERO,
                        VatType.TAXABLE, new BigDecimal("13.00"), new BigDecimal("100.00"),
                        new BigDecimal("13.00"), BigDecimal.ZERO, null, null, null, null, null)),
                0);
        when(salesInvoiceService.getInvoiceById(TENANT_ID, COMPANY_ID, 501L)).thenReturn(legacyInvoice);

        ItemService.ItemResponse item = mock(ItemService.ItemResponse.class);
        when(item.getId()).thenReturn(101L);
        when(item.getSku()).thenReturn("SKU-1");
        when(item.getName()).thenReturn("Item");
        when(itemService.findById(101L)).thenReturn(Optional.of(item));

        when(documentNumberService.nextFormattedNumber(
                eq(TENANT_ID), eq(COMPANY_ID), eq(HO_BRANCH_ID), eq("SALES_RETURN"),
                eq("CY2027"), eq("SR"), any(), any(), eq(6)))
                .thenReturn("SR000001-HO-083/84");
        when(returnRepository.save(any(SalesReturn.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateReturnRequest req = new CreateReturnRequest(
                501L, 20L, LocalDate.of(2027, 1, 2), "Damaged goods",
                List.of(new ReturnLineRequest(
                        101L, "PCS", BigDecimal.ONE, new BigDecimal("20.00"),
                        VatType.TAXABLE, new BigDecimal("13.00"), "damaged")));

        service.createReturn(TENANT_ID, COMPANY_ID, req);

        verify(documentNumberService).nextFormattedNumber(
                eq(TENANT_ID), eq(COMPANY_ID), eq(HO_BRANCH_ID), eq("SALES_RETURN"),
                eq("CY2027"), eq("SR"), any(), any(), eq(6));
        ArgumentCaptor<SalesReturn> captor = ArgumentCaptor.forClass(SalesReturn.class);
        verify(returnRepository).save(captor.capture());
        assertThat(captor.getValue().getBranchId()).isEqualTo(HO_BRANCH_ID);
    }

    @Test
    @DisplayName("CustomerReceiptServiceImpl.createReceipt resolves HO branchId > 0 for legacy NULL-branch invoice")
    void createReceiptResolvesHoBranchForLegacyNullBranchInvoice() {
        BusinessContextAccessor accessor = buildRealAccessorWithHo();
        CustomerReceiptServiceImpl service = new CustomerReceiptServiceImpl(
                receiptRepository, allocationRepository, customerRepository,
                salesInvoiceService, receiptMapper, documentNumberService, accessor);

        SalesInvoiceResponse legacyInvoice = new SalesInvoiceResponse(
                502L, TENANT_ID, COMPANY_ID, "INV-OLD-2", null, null, null, null, null, null,
                7L, "CUST-1", "Customer One", null, LocalDate.of(2027, 1, 1), null,
                LocalDate.of(2027, 1, 31), true, "NPR", SalesInvoiceStatus.ISSUED,
                new BigDecimal("100.00"), new BigDecimal("100.00"), BigDecimal.ZERO,
                new BigDecimal("13.00"), BigDecimal.ZERO, new BigDecimal("113.00"),
                BigDecimal.ZERO, new BigDecimal("113.00"), null, List.of(), 0);
        when(salesInvoiceService.getInvoiceById(TENANT_ID, COMPANY_ID, 502L)).thenReturn(legacyInvoice);

        when(documentNumberService.nextNumber(
                TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "CUSTOMER_RECEIPT", "CY2027", "RCT-"))
                .thenReturn("RCT-000001");
        when(receiptRepository.save(any(CustomerReceipt.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateReceiptRequest req = new CreateReceiptRequest(
                502L, null, new BigDecimal("50.00"), PaymentMethod.CASH,
                LocalDate.of(2027, 1, 2), "REF-1", null, List.of(), false, false, null);

        service.createReceipt(TENANT_ID, COMPANY_ID, req);

        verify(documentNumberService).nextNumber(
                TENANT_ID, COMPANY_ID, HO_BRANCH_ID, "CUSTOMER_RECEIPT", "CY2027", "RCT-");
        ArgumentCaptor<CustomerReceipt> captor = ArgumentCaptor.forClass(CustomerReceipt.class);
        verify(receiptRepository).save(captor.capture());
        assertThat(captor.getValue().getBranchId()).isEqualTo(HO_BRANCH_ID);
    }
}
