package com.erp.business.pos.session;

import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosSession;
import com.erp.business.pos.domain.PosSessionStatus;
import com.erp.business.pos.register.exception.PosRegisterOperationException;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.session.dto.CloseSessionRequest;
import com.erp.business.pos.session.dto.OpenSessionRequest;
import com.erp.business.pos.session.dto.PosSessionResponse;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.business.pos.session.mapper.PosSessionMapper;
import com.erp.business.pos.shared.numbering.PosDocumentNumberService;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.shared.event.PosSessionClosedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PosSessionServiceImplTest {

    @Mock
    private PosSessionRepository sessionRepository;
    @Mock
    private PosRegisterRepository registerRepository;
    @Mock
    private PosSessionMapper sessionMapper;
    @Mock
    private PosDocumentNumberService documentNumberService;
    @Mock
    private BusinessContextAccessor context;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private PosSessionServiceImpl sessionService;

    private final Long tenantId = 1L;
    private final Long companyId = 10L;
    private final Long registerId = 100L;
    private final Long branchId = 5L;

    @BeforeEach
    void setUp() {
        sessionService = new PosSessionServiceImpl(
                sessionRepository, registerRepository, sessionMapper,
                documentNumberService, context, eventPublisher
        );
    }

    @Test
    @DisplayName("closeSession records register close and publishes PosSessionClosedEvent when variance exists")
    void closeSession_withVariance_clearsRegisterAndPublishesEvent() {
        // Given
        Long sessionId = 42L;
        PosRegister register = PosRegister.create("REG-01", "Counter 1", 200L, "WH-01", "Main Warehouse", branchId, "Main Branch", null);
        register.assignScope(tenantId, companyId);
        register.recordSessionOpened(sessionId);
        assertEquals(sessionId, register.getCurrentSessionId());

        PosSession session = PosSession.open(
                "SES-2026-0001", registerId, "REG-01", "Counter 1",
                "1001", "Cashier Test", new BigDecimal("2000.00"), 1L, "Shift 1"
        );
        ReflectionTestUtils.setField(session, "id", sessionId);
        session.assignScope(tenantId, companyId);
        // Simulate cash sales of 3,000 => Expected Cash = 2,000 + 3,000 = 5,000
        session.recordCompletedTransaction(
                com.erp.business.pos.domain.PosPaymentMethod.CASH,
                new BigDecimal("3000.00"),
                new BigDecimal("390.00")
        );

        when(sessionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, sessionId))
                .thenReturn(Optional.of(session));
        when(registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, registerId))
                .thenReturn(Optional.of(register));
        when(sessionRepository.save(any(PosSession.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        // When cashier counts 4,800 => Shortage of 200
        CloseSessionRequest request = new CloseSessionRequest(new BigDecimal("4800.00"), "Shortage of 200 counted");
        sessionService.closeSession(tenantId, companyId, sessionId, request);

        // Then
        // 1. Register session pointer must be cleared so next session can open
        assertNull(register.getCurrentSessionId(), "Register currentSessionId must be cleared on session close");
        verify(registerRepository).save(register);

        // 2. Session must be CLOSED with calculated variance
        assertEquals(PosSessionStatus.CLOSED, session.getStatus());
        assertEquals(0, new BigDecimal("-200.00").compareTo(session.getCashVariance()));
        assertEquals("Z-" + sessionId, session.getZReportNumber());

        // 3. Domain event must be published for Finance GL posting
        ArgumentCaptor<PosSessionClosedEvent> eventCaptor = ArgumentCaptor.forClass(PosSessionClosedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());

        PosSessionClosedEvent captured = eventCaptor.getValue();
        assertEquals(tenantId, captured.tenantId());
        assertEquals(companyId, captured.companyId());
        assertEquals(branchId, captured.branchId());
        assertEquals(sessionId, captured.sessionId());
        assertEquals("Z-42", captured.zReportNumber());
        assertEquals(0, new BigDecimal("2000.00").compareTo(captured.openingCash()));
        assertEquals(0, new BigDecimal("4800.00").compareTo(captured.closingCash()));
        assertEquals(0, new BigDecimal("5000.00").compareTo(captured.expectedCash()));
        assertEquals(0, new BigDecimal("-200.00").compareTo(captured.variance()));
    }

    @Test
    @DisplayName("closeSession with exact balanced cash does NOT publish variance event")
    void closeSession_withZeroVariance_doesNotPublishVarianceEvent() {
        // Given
        Long sessionId = 43L;
        PosRegister register = PosRegister.create("REG-01", "Counter 1", 200L, "WH-01", "Main Warehouse", branchId, "Main Branch", null);
        register.assignScope(tenantId, companyId);
        register.recordSessionOpened(sessionId);

        PosSession session = PosSession.open(
                "SES-2026-0002", registerId, "REG-01", "Counter 1",
                "1001", "Cashier Test", new BigDecimal("1000.00"), 1L, "Shift 2"
        );
        ReflectionTestUtils.setField(session, "id", sessionId);
        session.assignScope(tenantId, companyId);

        when(sessionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, sessionId))
                .thenReturn(Optional.of(session));
        when(registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, registerId))
                .thenReturn(Optional.of(register));
        when(sessionRepository.save(any(PosSession.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        // When cashier counts exactly 1,000 (0 variance)
        CloseSessionRequest request = new CloseSessionRequest(new BigDecimal("1000.00"), "Balanced drawer");
        sessionService.closeSession(tenantId, companyId, sessionId, request);

        // Then register is closed, but no GL variance event is needed
        assertNull(register.getCurrentSessionId());
        verify(eventPublisher, never()).publishEvent(any(PosSessionClosedEvent.class));
    }

    @Test
    @DisplayName("openSession rejects register linked to inactive warehouse")
    void openSession_rejectsInactiveWarehouse() {
        PosRegister register = PosRegister.create("REG-01", "Counter 1", 200L, "WH-01", "Main Warehouse", branchId, "Main Branch", null);
        register.assignScope(tenantId, companyId);
        WarehouseService warehouseService = mock(WarehouseService.class);
        WarehouseService.WarehouseResponse wh = mock(WarehouseService.WarehouseResponse.class);
        when(wh.getCode()).thenReturn("WH-01");
        when(wh.getIsActive()).thenReturn(false);
        when(warehouseService.findById(200L)).thenReturn(Optional.of(wh));
        when(registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, registerId))
                .thenReturn(Optional.of(register));

        sessionService.setWarehouseService(warehouseService);

        assertThrows(PosRegisterOperationException.class, () ->
                sessionService.openSession(tenantId, companyId, new OpenSessionRequest(registerId, new BigDecimal("500.00"), null)));
    }
}
