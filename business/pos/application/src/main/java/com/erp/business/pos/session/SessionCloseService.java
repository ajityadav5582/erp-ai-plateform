package com.erp.business.pos.session;

import com.erp.business.pos.domain.PosSession;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.business.pos.session.infrastructure.persistence.PosSessionRepository;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.platform.shared.event.PosSessionClosedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

@Service
public class SessionCloseService {

    private final PosSessionRepository sessionRepository;
    private final PosTransactionRepository transactionRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    private com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository registerRepository;

    public void setRegisterRepository(com.erp.business.pos.register.infrastructure.persistence.PosRegisterRepository registerRepository) {
        this.registerRepository = registerRepository;
    }

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    private com.erp.platform.business.context.BusinessContextAccessor context;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setContext(com.erp.platform.business.context.BusinessContextAccessor context) {
        this.context = context;
    }

    @Autowired
    public SessionCloseService(PosSessionRepository sessionRepository,
                               PosTransactionRepository transactionRepository,
                               ApplicationEventPublisher eventPublisher) {
        this.sessionRepository = sessionRepository;
        this.transactionRepository = transactionRepository;
        this.eventPublisher = eventPublisher;
    }

    public SessionCloseService(PosSessionRepository sessionRepository, PosTransactionRepository transactionRepository) {
        this(sessionRepository, transactionRepository, null);
    }

    @Transactional
    public SessionCloseResponse close(Long sessionId, SessionCloseRequest req) {
        PosSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found: " + sessionId));

        BigDecimal closingCash = BigDecimal.valueOf(1000L * req.note1000() + 500L * req.note500() + 100L * req.note100()
                + 50L * req.note50() + 20L * req.note20() + 10L * req.note10() + 5L * req.note5() + req.coins());

        if (registerRepository != null && session.getRegisterId() != null) {
            com.erp.business.pos.domain.PosRegister register = registerRepository.findById(session.getRegisterId()).orElse(null);
            if (register != null) {
                Long selectedBranch = BranchReadScope.resolveReadBranchId();
                if (selectedBranch != null && register.getBranchId() != null
                        && !selectedBranch.equals(register.getBranchId())) {
                    throw new UnauthorizedBranchAccessException(
                            "Session " + sessionId + " does not belong to branch " + selectedBranch);
                }
                if (branchScopeGuard != null && register.getBranchId() != null) {
                    branchScopeGuard.assertBranchAccess(register.getBranchId());
                }
            }
        }

        if (context != null && context.findCompanyId() != null) {
            java.time.ZoneId nepal = java.time.ZoneId.of("Asia/Kathmandu");
            java.time.LocalDate sessionDate = session.getOpenedAt() != null
                    ? session.getOpenedAt().atZone(nepal).toLocalDate()
                    : java.time.LocalDate.now(nepal);
            if (session.getFiscalYearId() != null && session.getFiscalYearId() > 0) {
                context.assertFiscalYearWritable(session.getFiscalYearId(), sessionDate);
            } else {
                com.erp.platform.business.context.BusinessContextAccessor.resolveWritableFiscalYear(
                        context, java.time.LocalDate.now(nepal));
            }
        }

        Object[] agg = transactionRepository.aggregateBySession(sessionId);
        BigDecimal grossSales = toBd(agg[0]);
        BigDecimal taxableSales = toBd(agg[1]);
        BigDecimal vatTotal = toBd(agg[2]);
        BigDecimal cashSales = toBd(agg[3]);
        String startBill = (String) agg[6];
        String endBill = (String) agg[7];
        int count = ((Number) agg[8]).intValue();

        BigDecimal expectedCash = session.getOpeningCashAmount().add(cashSales);
        BigDecimal variance = closingCash.subtract(expectedCash);

        session.setClosingCashCounted(closingCash);
        session.setExpectedCash(expectedCash);
        session.setCashVariance(variance);
        session.setGrossSales(grossSales);
        session.setTaxableSales(taxableSales);
        session.setVatTotal(vatTotal);
        session.setStartBillNumber(startBill);
        session.setEndBillNumber(endBill);
        session.setTotalBillCount(count);
        session.setClosedAt(Instant.now());
        session.setStatus(com.erp.business.pos.domain.PosSessionStatus.CLOSED);
        session.setZReportNumber("Z-" + sessionId);
        sessionRepository.save(session);

        Long branchId = null;
        if (registerRepository != null && session.getRegisterId() != null) {
            com.erp.business.pos.domain.PosRegister register = registerRepository.findById(session.getRegisterId()).orElse(null);
            if (register != null) {
                branchId = register.getBranchId();
                register.recordSessionClosed(session.getId());
                registerRepository.save(register);
            }
        }

        if (eventPublisher != null && variance.signum() != 0) {
            java.time.ZoneId nepal = java.time.ZoneId.of("Asia/Kathmandu");
            java.time.LocalDate sessionDate = session.getClosedAt() != null
                    ? session.getClosedAt().atZone(nepal).toLocalDate()
                    : java.time.LocalDate.now(nepal);
            eventPublisher.publishEvent(new PosSessionClosedEvent(
                    session.getTenantId(),
                    session.getCompanyId(),
                    branchId,
                    session.getFiscalYearId(),
                    session.getId(),
                    session.getZReportNumber(),
                    session.getOpeningCashAmount(),
                    closingCash,
                    expectedCash,
                    variance,
                    sessionDate,
                    session.getClosedAt()
            ));
        }

        return new SessionCloseResponse(closingCash, expectedCash, variance, grossSales, taxableSales, vatTotal,
                startBill, endBill, count, session.getZReportNumber());
    }

    private BigDecimal toBd(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal) return (BigDecimal) o;
        return new BigDecimal(o.toString());
    }
}
