package com.erp.business.pos.register;

import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosRegisterStatus;
import com.erp.business.pos.domain.PosSession;
import com.erp.business.pos.domain.PosSessionStatus;
import com.erp.business.pos.register.dto.CreatePosRegisterRequest;
import com.erp.business.pos.register.dto.PosRegisterResponse;
import com.erp.business.pos.register.dto.UpdatePosRegisterRequest;
import com.erp.business.pos.register.exception.PosRegisterOperationException;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.register.mapper.PosRegisterMapper;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.identity.application.BranchAccessEvaluator;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.application.CurrentBranchProvider;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosRegisterServiceImplBranchWarehouseTest {

    @Mock private PosRegisterRepository registerRepository;
    @Mock private PosSessionRepository sessionRepository;
    @Mock private WarehouseService warehouseService;
    @Mock private BranchAccessEvaluator branchAccessEvaluator;

    private PosRegisterServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PosRegisterServiceImpl(registerRepository, new PosRegisterMapper());
        service.setBranchScopeGuard(new BranchScopeGuard(new CurrentBranchProvider(), branchAccessEvaluator));
        service.setWarehouseService(warehouseService);
        service.setSessionRepository(sessionRepository);
    }

    @AfterEach
    void tearDown() {
        BranchContext.clear();
    }

    @Test
    void filterRegistersRejectsMissingBranchForNonOwner() {
        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(5L), false));

        assertThatThrownBy(() -> service.filterRegisters(1L, 10L, null, null, PageRequest.of(0, 20)))
                .isInstanceOf(MissingBranchContextException.class);
    }

    @Test
    void filterRegistersScopesQueryToSelectedBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        PosRegister register = PosRegister.create("REG-5", "Branch 5 Counter", 20L, "WH-5", "KTM Store", 5L, "Kathmandu", null);
        register.assignScope(1L, 10L);
        when(registerRepository.filterRegistersByBranchNoTerm(1L, 10L, null, 5L, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(register)));

        Page<PosRegisterResponse> page = service.filterRegisters(1L, 10L, null, null, PageRequest.of(0, 20));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).branchId()).isEqualTo(5L);
        verify(registerRepository).filterRegistersByBranchNoTerm(1L, 10L, null, 5L, PageRequest.of(0, 20));
    }

    @Test
    void createRegisterRejectsInactiveOrNonSellableOrCrossBranchWarehouse() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L, 9L), false));

        WarehouseService.WarehouseResponse inactiveWh = mockWarehouse(20L, "WH-20", "Inactive Store", "GENERAL", false, 5L);
        when(warehouseService.findById(20L)).thenReturn(Optional.of(inactiveWh));
        assertThatThrownBy(() -> service.createRegister(1L, 10L,
                new CreatePosRegisterRequest("REG-1", "Counter 1", 20L, null, null, 5L, null, null)))
                .isInstanceOf(PosRegisterOperationException.class);

        WarehouseService.WarehouseResponse transitWh = mockWarehouse(21L, "WH-21", "Transit Hub", "TRANSIT", true, 5L);
        when(warehouseService.findById(21L)).thenReturn(Optional.of(transitWh));
        assertThatThrownBy(() -> service.createRegister(1L, 10L,
                new CreatePosRegisterRequest("REG-1", "Counter 1", 21L, null, null, 5L, null, null)))
                .isInstanceOf(PosRegisterOperationException.class);

        WarehouseService.WarehouseResponse otherBranchWh = mockWarehouse(22L, "WH-22", "Pokhara Store", "GENERAL", true, 9L);
        when(warehouseService.findById(22L)).thenReturn(Optional.of(otherBranchWh));
        assertThatThrownBy(() -> service.createRegister(1L, 10L,
                new CreatePosRegisterRequest("REG-1", "Counter 1", 22L, null, null, 5L, null, null)))
                .isInstanceOf(UnauthorizedBranchAccessException.class);
    }

    @Test
    void createRegisterResolvesAuthoritativeWarehouseSnapshotAndBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        WarehouseService.WarehouseResponse validWh = mockWarehouse(25L, "KTM-STORE", "Kathmandu Store", "GENERAL", true, 5L);
        when(warehouseService.findById(25L)).thenReturn(Optional.of(validWh));
        when(registerRepository.existsByTenantIdAndCompanyIdAndRegisterCode(1L, 10L, "REG-KTM-01")).thenReturn(false);
        when(registerRepository.save(any(PosRegister.class))).thenAnswer(inv -> inv.getArgument(0));

        PosRegisterResponse created = service.createRegister(1L, 10L,
                new CreatePosRegisterRequest("reg-ktm-01", "Counter 1", 25L, "SPOOFED", "Spoofed", null, "Kathmandu", null));

        assertThat(created.registerCode()).isEqualTo("REG-KTM-01");
        assertThat(created.branchId()).isEqualTo(5L);
        assertThat(created.warehouseCode()).isEqualTo("KTM-STORE");
        assertThat(created.warehouseName()).isEqualTo("Kathmandu Store");
        assertThat(created.status()).isEqualTo(PosRegisterStatus.ACTIVE);
    }

    @Test
    void updateRegisterRejectsReassigningBranchAwayFromWarehouseBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(9L, Set.of(5L, 9L), false));
        PosRegister existing = PosRegister.create("REG-5", "Counter 5", 25L, "KTM-STORE", "Kathmandu Store", 5L, "Kathmandu", null);
        existing.assignScope(1L, 10L);
        when(registerRepository.findByTenantIdAndCompanyIdAndId(1L, 10L, 100L)).thenReturn(Optional.of(existing));

        BranchContext.setScope(new BranchContext.BranchScope(null, Set.of(5L, 9L), true));
        WarehouseService.WarehouseResponse wh = mockWarehouse(25L, "KTM-STORE", "Kathmandu Store", "GENERAL", true, 5L);
        when(warehouseService.findById(25L)).thenReturn(Optional.of(wh));

        assertThatThrownBy(() -> service.updateRegister(1L, 10L, 100L,
                new UpdatePosRegisterRequest("Counter 5", 9L, "Pokhara", null)))
                .isInstanceOf(PosRegisterOperationException.class);
    }

    @Test
    void filterRegistersEnrichesOpenSessionMetadataScopedToBranch() {
        BranchContext.setScope(new BranchContext.BranchScope(5L, Set.of(5L), false));
        PosRegister register = PosRegister.create("JNK-REG-1", "Janakpur Counter 1", 20L, "WH-JNK", "Janakpur Store", 5L, "Janakpur Branch", null);
        register.setId(77L);
        register.assignScope(1L, 10L);
        register.recordSessionOpened(2L);

        PosSession openSession = PosSession.open(
                "SES-FY1-000002", 77L, "JNK-REG-1", "Janakpur Counter 1",
                "ry-user", "Ram Yadav", new BigDecimal("1000.00"), 1L, null);
        openSession.setId(2L);
        openSession.assignBranch(5L);
        openSession.assignScope(1L, 10L);

        when(registerRepository.filterRegistersByBranchNoTerm(1L, 10L, PosRegisterStatus.ACTIVE, 5L, PageRequest.of(0, 50)))
                .thenReturn(new PageImpl<>(List.of(register)));
        when(sessionRepository.findByTenantIdAndCompanyIdAndRegisterIdInAndStatus(
                1L, 10L, List.of(77L), PosSessionStatus.OPEN))
                .thenReturn(List.of(openSession));

        Page<PosRegisterResponse> page = service.filterRegisters(1L, 10L, PosRegisterStatus.ACTIVE, null, PageRequest.of(0, 50));

        assertThat(page.getContent()).hasSize(1);
        PosRegisterResponse dto = page.getContent().get(0);
        assertThat(dto.activeSessionId()).isEqualTo(2L);
        assertThat(dto.activeSessionNumber()).isEqualTo("SES-FY1-000002");
        assertThat(dto.openedByName()).isEqualTo("Ram Yadav");
    }

    private WarehouseService.WarehouseResponse mockWarehouse(
            Long id, String code, String name, String type, boolean active, Long branchId) {
        return new WarehouseService.WarehouseResponse() {
            @Override public Long getId() { return id; }
            @Override public String getCode() { return code; }
            @Override public String getName() { return name; }
            @Override public String getDescription() { return null; }
            @Override public String getAddress() { return null; }
            @Override public String getWarehouseType() { return type; }
            @Override public Boolean getIsActive() { return active; }
            @Override public Boolean getIsDefault() { return false; }
            @Override public Long getBranchId() { return branchId; }
            @Override public Boolean getAllowNegativeStock() { return false; }
        };
    }
}
