package com.erp.business.pos.session;

import com.erp.business.inventory.interfaces.warehouse.WarehouseService;
import com.erp.business.pos.domain.PosRegister;
import com.erp.business.pos.domain.PosSession;
import com.erp.business.pos.domain.PosSessionStatus;
import com.erp.business.pos.register.exception.PosRegisterNotFoundException;
import com.erp.business.pos.register.exception.PosRegisterOperationException;
import com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository;
import com.erp.business.pos.session.dto.CloseSessionRequest;
import com.erp.business.pos.session.dto.OpenSessionRequest;
import com.erp.business.pos.session.dto.PosSessionResponse;
import com.erp.business.pos.session.exception.PosSessionNotFoundException;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.business.pos.session.mapper.PosSessionMapper;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.business.pos.shared.numbering.PosDocumentNumberService;
import com.erp.business.pos.shared.security.PosSessionPermissions;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.shared.event.PosSessionClosedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * POS cashier session use-case implementation.
 *
 * <p>Opening a session is the coordination point: it allocates a gap-free session
 * number, persists the session, and flips the register's open-session pointer, all
 * inside one transaction — so a partial failure leaves neither a session without its
 * number nor a register pointing at a session that was never saved. Closing reverses
 * the pointer and records the cash variance.
 */
@Service
@Transactional
public class PosSessionServiceImpl implements PosSessionService {

    private static final String DOCUMENT_TYPE = "POS_SESSION";
    private static final String NUMBER_PREFIX = "SES";

    private final PosSessionRepository sessionRepository;
    private final PosRegisterRepository registerRepository;
    private final PosSessionMapper sessionMapper;
    private final PosDocumentNumberService documentNumberService;
    private final BusinessContextAccessor context;
    private final ApplicationEventPublisher eventPublisher;

    private BranchScopeGuard branchScopeGuard;
    private WarehouseService warehouseService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseService(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @Autowired
    public PosSessionServiceImpl(PosSessionRepository sessionRepository,
                                 PosRegisterRepository registerRepository,
                                 PosSessionMapper sessionMapper,
                                 PosDocumentNumberService documentNumberService,
                                 BusinessContextAccessor context,
                                 ApplicationEventPublisher eventPublisher) {
        this.sessionRepository = sessionRepository;
        this.registerRepository = registerRepository;
        this.sessionMapper = sessionMapper;
        this.documentNumberService = documentNumberService;
        this.context = context;
        this.eventPublisher = eventPublisher;
    }

    public PosSessionServiceImpl(PosSessionRepository sessionRepository,
                                 PosRegisterRepository registerRepository,
                                 PosSessionMapper sessionMapper,
                                 PosDocumentNumberService documentNumberService,
                                 BusinessContextAccessor context) {
        this(sessionRepository, registerRepository, sessionMapper, documentNumberService, context, null);
    }

    @Override
    @RequiresPermission(PosSessionPermissions.POS_SESSION_OPEN)
    public PosSessionResponse openSession(Long tenantId, Long companyId, OpenSessionRequest request) {
        PosRegister register = registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, request.registerId())
                .orElseThrow(() -> new PosRegisterNotFoundException(
                        "Register not found with ID: " + request.registerId()));

        if (branchScopeGuard != null) {
            if (register.getBranchId() != null) {
                branchScopeGuard.resolveWritableBranch(register.getBranchId());
            } else {
                branchScopeGuard.requireWritableBranch();
            }
        } else {
            Long selectedBranch = BranchReadScope.resolveReadBranchId();
            if (selectedBranch != null && register.getBranchId() != null
                    && !selectedBranch.equals(register.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Register " + request.registerId() + " does not belong to branch " + selectedBranch);
            }
        }

        if (warehouseService != null && register.getWarehouseId() != null) {
            WarehouseService.WarehouseResponse wh = warehouseService.findById(register.getWarehouseId())
                    .orElseThrow(() -> new PosRegisterOperationException(
                            HttpStatus.CONFLICT,
                            "POS_REGISTER_WAREHOUSE_INVALID",
                            "Linked warehouse for register '" + register.getRegisterCode() + "' was not found or is outside branch scope."));
            if (!Boolean.TRUE.equals(wh.getIsActive())) {
                throw new PosRegisterOperationException(
                        HttpStatus.CONFLICT,
                        "POS_REGISTER_WAREHOUSE_INACTIVE",
                        "Cannot open session on register '" + register.getRegisterCode()
                                + "' because its linked warehouse '" + wh.getCode() + "' is inactive.");
            }
            if (wh.getBranchId() != null && register.getBranchId() != null
                    && !register.getBranchId().equals(wh.getBranchId())) {
                throw new UnauthorizedBranchAccessException(
                        "Register warehouse '" + wh.getCode() + "' belongs to branch " + wh.getBranchId()
                                + " instead of register branch " + register.getBranchId());
            }
        }

        java.time.LocalDate todayNepal = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu"));
        Long fiscalYearId = BusinessContextAccessor.resolveWritableFiscalYear(context, todayNepal);
        String periodKey = "FY" + fiscalYearId;
        String prefix = NUMBER_PREFIX + "-" + periodKey;
        String sessionNumber;
        int attempts = 0;
        do {
            sessionNumber = documentNumberService.nextNumber(
                    tenantId, companyId, register.getBranchId(), DOCUMENT_TYPE, periodKey, prefix);
            attempts++;
            if (attempts > 100) {
                break;
            }
        } while (sessionRepository.existsByTenantIdAndCompanyIdAndSessionNumber(tenantId, companyId, sessionNumber));

        PosSession session = PosSession.open(
                sessionNumber, register.getId(), register.getRegisterCode(), register.getRegisterName(),
                context.getUserId(), context.getCurrentUserFullName(),
                request.openingCashAmount(), fiscalYearId, request.notes());
        session.assignBranch(register.getBranchId());
        session.assignScope(tenantId, companyId);

        PosSession saved = sessionRepository.save(session);
        register.recordSessionOpened(saved.getId());
        registerRepository.save(register);

        return sessionMapper.toResponse(saved);
    }

    private void assertSessionFiscalYearWritable(PosSession session) {
        if (context == null || session == null) {
            return;
        }
        java.time.ZoneId nepal = java.time.ZoneId.of("Asia/Kathmandu");
        LocalDate sessionDate = session.getOpenedAt() != null
                ? session.getOpenedAt().atZone(nepal).toLocalDate()
                : LocalDate.now(nepal);
        if (session.getFiscalYearId() != null && session.getFiscalYearId() > 0) {
            context.assertFiscalYearWritable(session.getFiscalYearId(), sessionDate);
        } else {
            BusinessContextAccessor.resolveWritableFiscalYear(context, LocalDate.now(nepal));
        }
    }

    @Override
    @RequiresPermission(PosSessionPermissions.POS_SESSION_CLOSE)
    public PosSessionResponse closeSession(Long tenantId, Long companyId, Long id, CloseSessionRequest request) {
        PosSession session = load(tenantId, companyId, id);
        assertSessionFiscalYearWritable(session);
        session.close(request.closingCashAmount(), request.closeNotes());
        if (session.getZReportNumber() == null || session.getZReportNumber().isBlank()) {
            session.setZReportNumber("Z-" + session.getId());
        }

        PosRegister register = registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, session.getRegisterId())
                .orElseThrow(() -> new PosRegisterNotFoundException(
                        "Register not found with ID: " + session.getRegisterId()));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && register.getBranchId() != null
                && !selectedBranch.equals(register.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Register " + session.getRegisterId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && register.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(register.getBranchId());
        }
        register.recordSessionClosed(session.getId());
        registerRepository.save(register);

        PosSession saved = sessionRepository.save(session);

        if (eventPublisher != null && saved.getCashVariance() != null && saved.getCashVariance().signum() != 0) {
            java.time.ZoneId nepal = java.time.ZoneId.of("Asia/Kathmandu");
            LocalDate sessionDate = saved.getClosedAt() != null
                    ? saved.getClosedAt().atZone(nepal).toLocalDate()
                    : LocalDate.now(nepal);
            eventPublisher.publishEvent(new PosSessionClosedEvent(
                    saved.getTenantId(),
                    saved.getCompanyId(),
                    register.getBranchId(),
                    saved.getFiscalYearId(),
                    saved.getId(),
                    saved.getZReportNumber(),
                    saved.getOpeningCashAmount(),
                    saved.getClosingCashAmount(),
                    saved.getExpectedCash(),
                    saved.getCashVariance(),
                    sessionDate,
                    saved.getClosedAt()
            ));
        }

        return sessionMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosSessionPermissions.POS_SESSION_VIEW)
    public PosSessionResponse getSessionById(Long tenantId, Long companyId, Long id) {
        return sessionMapper.toResponse(load(tenantId, companyId, id));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosSessionPermissions.POS_SESSION_VIEW)
    public PosSessionResponse getSessionByNumber(Long tenantId, Long companyId, String sessionNumber) {
        PosSession session = sessionRepository
                .findByTenantIdAndCompanyIdAndSessionNumber(tenantId, companyId, sessionNumber)
                .orElseThrow(() -> new PosSessionNotFoundException(
                        "Session not found with number: " + sessionNumber));

        PosRegister register = registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, session.getRegisterId())
                .orElseThrow(() -> new PosRegisterNotFoundException(
                        "Register not found with ID: " + session.getRegisterId()));
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && register.getBranchId() != null
                && !selectedBranch.equals(register.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Session " + session.getId() + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && register.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(register.getBranchId());
        }

        return sessionMapper.toResponse(session);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosSessionPermissions.POS_SESSION_VIEW)
    public Optional<PosSessionResponse> findOpenSessionForRegister(Long tenantId, Long companyId, Long registerId) {
        PosRegister register = registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, registerId)
                .orElseThrow(() -> new PosRegisterNotFoundException("Register not found with ID: " + registerId));
        assertRegisterBranchAccess(register);
        return sessionRepository
                .findByTenantIdAndCompanyIdAndRegisterIdAndStatus(tenantId, companyId, registerId, PosSessionStatus.OPEN)
                .map(sessionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosSessionPermissions.POS_SESSION_VIEW)
    public List<PosSessionResponse> listOpenSessionsForCurrentCashier(Long tenantId, Long companyId) {
        Long selectedBranch = resolveReadBranch();
        return sessionRepository
                .findByTenantIdAndCompanyIdAndCashierIdAndStatus(tenantId, companyId, context.getUserId(), PosSessionStatus.OPEN)
                .stream()
                .filter(s -> selectedBranch == null || s.getBranchId() == null || selectedBranch.equals(s.getBranchId()))
                .map(sessionMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosSessionPermissions.POS_SESSION_VIEW)
    public Page<PosSessionResponse> listSessions(Long tenantId, Long companyId, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return sessionRepository.findByTenantIdAndCompanyIdAndBranchOrNull(tenantId, companyId, selectedBranch, pageable)
                    .map(sessionMapper::toResponse);
        }
        return sessionRepository.findByTenantIdAndCompanyId(tenantId, companyId, pageable)
                .map(sessionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosSessionPermissions.POS_SESSION_VIEW)
    public Page<PosSessionResponse> listSessionsByStatus(Long tenantId, Long companyId,
                                                         PosSessionStatus status, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return sessionRepository.findByTenantIdAndCompanyIdAndStatusAndBranchOrNull(tenantId, companyId, status, selectedBranch, pageable)
                    .map(sessionMapper::toResponse);
        }
        return sessionRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, status, pageable)
                .map(sessionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosSessionPermissions.POS_SESSION_VIEW)
    public Page<PosSessionResponse> listSessionsByRegister(Long tenantId, Long companyId,
                                                           Long registerId, Pageable pageable) {
        PosRegister register = registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, registerId)
                .orElseThrow(() -> new PosRegisterNotFoundException("Register not found with ID: " + registerId));
        assertRegisterBranchAccess(register);
        return sessionRepository.findByTenantIdAndCompanyIdAndRegisterId(tenantId, companyId, registerId, pageable)
                .map(sessionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosSessionPermissions.POS_SESSION_VIEW)
    public Page<PosSessionResponse> searchSessions(Long tenantId, Long companyId, String term, Pageable pageable) {
        Long selectedBranch = resolveReadBranch();
        if (selectedBranch != null) {
            return sessionRepository.searchByBranchOrNull(tenantId, companyId, term, selectedBranch, pageable)
                    .map(sessionMapper::toResponse);
        }
        return sessionRepository.search(tenantId, companyId, term, pageable)
                .map(sessionMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(PosSessionPermissions.POS_SESSION_VIEW)
    public Page<PosSessionResponse> filterSessions(Long tenantId, Long companyId,
                                                   PosSessionStatus status,
                                                   Long registerId,
                                                   String term,
                                                   Pageable pageable) {
        String cleanTerm = (term != null && !term.isBlank()) ? term.trim() : null;
        Long selectedBranch = resolveReadBranch();
        if (cleanTerm == null) {
            if (selectedBranch != null) {
                return sessionRepository.filterSessionsNoTermAndBranchOrNull(tenantId, companyId, status, registerId, selectedBranch, pageable)
                        .map(sessionMapper::toResponse);
            }
            return sessionRepository.filterSessionsNoTerm(tenantId, companyId, status, registerId, pageable)
                    .map(sessionMapper::toResponse);
        }
        if (selectedBranch != null) {
            return sessionRepository.filterSessionsWithPatternAndBranchOrNull(tenantId, companyId, status, registerId, "%" + cleanTerm.toLowerCase() + "%", selectedBranch, pageable)
                    .map(sessionMapper::toResponse);
        }
        return sessionRepository.filterSessionsWithPattern(tenantId, companyId, status, registerId, "%" + cleanTerm.toLowerCase() + "%", pageable)
                .map(sessionMapper::toResponse);
    }

    private Long resolveReadBranch() {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranch(null, true);
        }
        return BranchReadScope.resolveReadBranchId();
    }

    private void assertRegisterBranchAccess(PosRegister register) {
        if (branchScopeGuard != null) {
            branchScopeGuard.assertEntityBranchAccess(register.getBranchId());
            return;
        }
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && register.getBranchId() != null
                && !selectedBranch.equals(register.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Register " + register.getId() + " does not belong to branch " + selectedBranch);
        }
    }

    private PosSession load(Long tenantId, Long companyId, Long id) {
        PosSession session = sessionRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new PosSessionNotFoundException("Session not found with ID: " + id));

        PosRegister register = registerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, session.getRegisterId())
                .orElseThrow(() -> new PosRegisterNotFoundException(
                        "Register not found with ID: " + session.getRegisterId()));
        assertRegisterBranchAccess(register);

        return session;
    }
}
