package com.erp.business.finance.application.cheque;

import com.erp.business.finance.application.cheque.ChequePrintDtos.ChequePrintTemplateResponse;
import com.erp.business.finance.application.cheque.ChequePrintDtos.SaveChequeTemplateRequest;
import com.erp.business.finance.application.pdc.PdcChequeRepository;
import com.erp.business.finance.domain.cheque.ChequeDateFormat;
import com.erp.business.finance.domain.cheque.ChequePrintTemplate;
import com.erp.business.finance.domain.pdc.PdcCheque;
import com.erp.business.finance.domain.pdc.PdcDirection;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.util.NepaliAmountWords;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.security.annotation.RequiresPermission;
import com.lowagie.text.Document;
import com.lowagie.text.Rectangle;
import com.lowagie.text.Utilities;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChequePrintServiceImpl implements ChequePrintService {

    private static final ZoneId KTM_ZONE = ZoneId.of("Asia/Kathmandu");
    private static final DateTimeFormatter DDMMYYYY_FMT = DateTimeFormatter.ofPattern("ddMMyyyy");
    private static final DateTimeFormatter SLASH_AD_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ChequePrintTemplateRepository templateRepository;
    private final PdcChequeRepository pdcRepository;

    private BranchScopeGuard branchScopeGuard;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public List<ChequePrintTemplateResponse> listTemplates(Long tenantId, Long companyId) {
        List<ChequePrintTemplate> existing = ensureDefaultTemplates(tenantId, companyId);
        return existing.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CREATE)
    public ChequePrintTemplateResponse createTemplate(
            Long tenantId, Long companyId, SaveChequeTemplateRequest request, String actor) {
        ensureDefaultTemplates(tenantId, companyId);
        if (templateRepository.existsByTenantIdAndCompanyIdAndTemplateNameIgnoreCase(
                tenantId, companyId, request.templateName().trim())) {
            throw new ConflictException("A cheque template named '" + request.templateName().trim() + "' already exists");
        }
        boolean makeDefault = Boolean.TRUE.equals(request.isDefault());
        if (makeDefault) {
            clearDefaultFlag(tenantId, companyId);
        }
        ChequePrintTemplate tpl = ChequePrintTemplate.create(
                tenantId, companyId,
                request.bankName(), request.templateName(),
                request.pageWidthMm(), request.pageHeightMm(), request.dateFormat(),
                request.dateXMm(), request.dateYMm(),
                request.payeeXMm(), request.payeeYMm(), request.payeeWidthMm(),
                request.amountWordsLine1XMm(), request.amountWordsLine1YMm(), request.amountWordsLine1WidthMm(),
                request.amountWordsLine2XMm(), request.amountWordsLine2YMm(),
                request.amountFiguresXMm(), request.amountFiguresYMm(),
                request.acPayeeXMm(), request.acPayeeYMm(),
                makeDefault, actor
        );
        if (request.isActive() != null) {
            tpl.setIsActive(request.isActive());
        }
        return toResponse(templateRepository.save(tpl));
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public ChequePrintTemplateResponse updateTemplate(
            Long tenantId, Long companyId, Long templateId, SaveChequeTemplateRequest request, String actor) {
        ChequePrintTemplate tpl = templateRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, templateId)
                .orElseThrow(() -> new ResourceNotFoundException("Cheque print template " + templateId + " not found"));

        if (!tpl.getTemplateName().equalsIgnoreCase(request.templateName().trim())
                && templateRepository.existsByTenantIdAndCompanyIdAndTemplateNameIgnoreCase(
                        tenantId, companyId, request.templateName().trim())) {
            throw new ConflictException("A cheque template named '" + request.templateName().trim() + "' already exists");
        }

        if (Boolean.TRUE.equals(request.isDefault())) {
            clearDefaultFlag(tenantId, companyId);
            tpl.setIsDefault(true);
        } else if (request.isDefault() != null) {
            tpl.setIsDefault(false);
        }

        tpl.setBankName(request.bankName().trim());
        tpl.setTemplateName(request.templateName().trim());
        tpl.setPageWidthMm(request.pageWidthMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setPageHeightMm(request.pageHeightMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setDateFormat(request.dateFormat());
        tpl.setDateXMm(request.dateXMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setDateYMm(request.dateYMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setPayeeXMm(request.payeeXMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setPayeeYMm(request.payeeYMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setPayeeWidthMm(request.payeeWidthMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setAmountWordsLine1XMm(request.amountWordsLine1XMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setAmountWordsLine1YMm(request.amountWordsLine1YMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setAmountWordsLine1WidthMm(request.amountWordsLine1WidthMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setAmountWordsLine2XMm(request.amountWordsLine2XMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setAmountWordsLine2YMm(request.amountWordsLine2YMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setAmountFiguresXMm(request.amountFiguresXMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setAmountFiguresYMm(request.amountFiguresYMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setAcPayeeXMm(request.acPayeeXMm().setScale(2, RoundingMode.HALF_UP));
        tpl.setAcPayeeYMm(request.acPayeeYMm().setScale(2, RoundingMode.HALF_UP));
        if (request.isActive() != null) {
            tpl.setIsActive(request.isActive());
        }
        tpl.setUpdatedBy(actor);
        return toResponse(templateRepository.save(tpl));
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public ChequePrintTemplateResponse setDefaultTemplate(Long tenantId, Long companyId, Long templateId, String actor) {
        ChequePrintTemplate tpl = templateRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, templateId)
                .orElseThrow(() -> new ResourceNotFoundException("Cheque print template " + templateId + " not found"));
        clearDefaultFlag(tenantId, companyId);
        tpl.setIsDefault(true);
        tpl.setIsActive(true);
        tpl.setUpdatedBy(actor);
        return toResponse(templateRepository.save(tpl));
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public byte[] printPdcChequePdf(
            Long tenantId,
            Long companyId,
            Long pdcId,
            Long templateId,
            Boolean acPayee,
            String payeeOverride,
            String actor
    ) {
        PdcCheque pdc = pdcRepository.findByIdForUpdate(tenantId, companyId, pdcId)
                .orElseThrow(() -> new ResourceNotFoundException("PDC entry " + pdcId + " not found"));
        if (branchScopeGuard != null && pdc.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(pdc.getBranchId());
        }
        if (pdc.getDirection() != PdcDirection.ISSUED) {
            throw new ValidationException("Cheque printing is only supported for ISSUED cheques");
        }

        ChequePrintTemplate template = resolveTemplate(tenantId, companyId, templateId);
        String effectivePayee = (payeeOverride != null && !payeeOverride.isBlank())
                ? payeeOverride.trim()
                : (pdc.getPayeeName() != null && !pdc.getPayeeName().isBlank()
                        ? pdc.getPayeeName().trim() : pdc.getPartyName());
        boolean effectiveAcPayee = acPayee != null
                ? acPayee
                : (pdc.getAcPayeeOnly() == null || Boolean.TRUE.equals(pdc.getAcPayeeOnly()));

        byte[] pdf = renderChequePdf(template, effectivePayee, pdc.getAmount(), pdc.getChequeDate(), effectiveAcPayee);

        pdc.recordChequePrinted(payeeOverride, acPayee, actor);
        pdcRepository.save(pdc);
        return pdf;
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public byte[] generatePreviewPdf(
            Long tenantId,
            Long companyId,
            Long templateId,
            String payee,
            BigDecimal amount,
            LocalDate date,
            Boolean acPayee
    ) {
        ChequePrintTemplate template = resolveTemplate(tenantId, companyId, templateId);
        String samplePayee = (payee != null && !payee.isBlank()) ? payee.trim() : "Himalayan Trading Suppliers Pvt Ltd";
        BigDecimal sampleAmount = (amount != null && amount.signum() > 0)
                ? amount.setScale(2, RoundingMode.HALF_UP) : new BigDecimal("125450.50");
        LocalDate sampleDate = date != null ? date : LocalDate.now(KTM_ZONE);
        boolean sampleAcPayee = acPayee == null || acPayee;

        return renderChequePdf(template, samplePayee, sampleAmount, sampleDate, sampleAcPayee);
    }

    private byte[] renderChequePdf(
            ChequePrintTemplate tpl,
            String payeeName,
            BigDecimal amount,
            LocalDate chequeDate,
            boolean acPayee
    ) {
        float widthPt = Utilities.millimetersToPoints(tpl.getPageWidthMm().floatValue());
        float heightPt = Utilities.millimetersToPoints(tpl.getPageHeightMm().floatValue());

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(new Rectangle(widthPt, heightPt), 0, 0, 0, 0);
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.open();

            PdfContentByte cb = writer.getDirectContent();
            BaseFont regular = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
            BaseFont bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);

            // 1. Date
            renderDate(cb, bold, tpl, chequeDate, tpl.getPageHeightMm().floatValue());

            // 2. A/C Payee Stamp
            if (acPayee) {
                renderAcPayeeStamp(cb, bold, tpl, tpl.getPageHeightMm().floatValue());
            }

            // 3. Payee Name
            String formattedPayee = "** " + sanitizeText(payeeName) + " **";
            float payeeX = mmToPt(tpl.getPayeeXMm());
            float payeeY = topMmToBottomPt(tpl.getPageHeightMm().floatValue(), tpl.getPayeeYMm().floatValue());
            float payeeMaxWidthPt = mmToPt(tpl.getPayeeWidthMm());
            String fittedPayee = fitTextToWidth(bold, 10.5f, formattedPayee, payeeMaxWidthPt);
            drawText(cb, bold, 10.5f, payeeX, payeeY, fittedPayee);

            // 4. Amount in Words (South Asian Crore/Lakh/Thousand + Paisa)
            String words = "** " + NepaliAmountWords.toWords(amount) + " **";
            float line1WidthPt = mmToPt(tpl.getAmountWordsLine1WidthMm());
            String[] wrapped = wrapTwoLines(regular, 9.5f, words, line1WidthPt);

            drawText(cb, regular, 9.5f,
                    mmToPt(tpl.getAmountWordsLine1XMm()),
                    topMmToBottomPt(tpl.getPageHeightMm().floatValue(), tpl.getAmountWordsLine1YMm().floatValue()),
                    wrapped[0]);
            if (wrapped[1] != null && !wrapped[1].isBlank()) {
                drawText(cb, regular, 9.5f,
                        mmToPt(tpl.getAmountWordsLine2XMm()),
                        topMmToBottomPt(tpl.getPageHeightMm().floatValue(), tpl.getAmountWordsLine2YMm().floatValue()),
                        wrapped[1]);
            }

            // 5. Amount in Figures
            String figures = "** " + formatSouthAsianNumber(amount) + "/- **";
            drawText(cb, bold, 11f,
                    mmToPt(tpl.getAmountFiguresXMm()),
                    topMmToBottomPt(tpl.getPageHeightMm().floatValue(), tpl.getAmountFiguresYMm().floatValue()),
                    figures);

            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate Cheque PDF", ex);
        }
    }

    private void renderDate(
            PdfContentByte cb,
            BaseFont font,
            ChequePrintTemplate tpl,
            LocalDate date,
            float pageHeightMm
    ) {
        float baseX = tpl.getDateXMm().floatValue();
        float baseY = topMmToBottomPt(pageHeightMm, tpl.getDateYMm().floatValue());
        ChequeDateFormat fmt = tpl.getDateFormat() != null ? tpl.getDateFormat() : ChequeDateFormat.DDMMYYYY;

        switch (fmt) {
            case DDMMYYYY -> {
                String digits = DDMMYYYY_FMT.format(date);
                float pitchMm = 4.3f;
                for (int i = 0; i < digits.length(); i++) {
                    drawText(cb, font, 10f, Utilities.millimetersToPoints(baseX + i * pitchMm), baseY,
                            String.valueOf(digits.charAt(i)));
                }
            }
            case BS -> {
                String bs = NepaliDateConverter.isConvertible(date)
                        ? NepaliDateConverter.format(date) : SLASH_AD_FMT.format(date);
                drawText(cb, font, 10f, Utilities.millimetersToPoints(baseX), baseY, bs + " BS");
            }
            case AD -> drawText(cb, font, 10f, Utilities.millimetersToPoints(baseX), baseY, SLASH_AD_FMT.format(date));
            case DUAL -> {
                String bs = NepaliDateConverter.isConvertible(date) ? NepaliDateConverter.format(date) : "";
                String dual = bs.isEmpty() ? SLASH_AD_FMT.format(date) : bs + " (" + SLASH_AD_FMT.format(date) + ")";
                drawText(cb, font, 8.5f, Utilities.millimetersToPoints(baseX), baseY, dual);
            }
        }
    }

    private void renderAcPayeeStamp(PdfContentByte cb, BaseFont bold, ChequePrintTemplate tpl, float pageHeightMm) {
        float xPt = mmToPt(tpl.getAcPayeeXMm());
        float yPt = topMmToBottomPt(pageHeightMm, tpl.getAcPayeeYMm().floatValue());

        cb.saveState();
        cb.setColorStroke(new Color(15, 23, 42));
        cb.setColorFill(new Color(15, 23, 42));
        cb.setLineWidth(0.7f);

        float cos = (float) Math.cos(Math.toRadians(22));
        float sin = (float) Math.sin(Math.toRadians(22));
        // Diagonal double crossing lines around "A/C PAYEE ONLY"
        cb.concatCTM(cos, sin, -sin, cos, xPt, yPt);
        cb.moveTo(0f, 9f);
        cb.lineTo(68f, 9f);
        cb.moveTo(0f, -4f);
        cb.lineTo(68f, -4f);
        cb.stroke();

        cb.beginText();
        cb.setFontAndSize(bold, 7.5f);
        cb.setTextMatrix(2f, 0.5f);
        cb.showText("A/C PAYEE ONLY");
        cb.endText();
        cb.restoreState();
    }

    private String[] wrapTwoLines(BaseFont font, float fontSize, String text, float maxWidthPt) {
        String clean = sanitizeText(text);
        if (font.getWidthPoint(clean, fontSize) <= maxWidthPt) {
            return new String[]{clean, ""};
        }
        String[] words = clean.split("\\s+");
        StringBuilder line1 = new StringBuilder();
        StringBuilder line2 = new StringBuilder();
        boolean overflow = false;

        for (String w : words) {
            if (!overflow) {
                String candidate = line1.isEmpty() ? w : line1 + " " + w;
                if (font.getWidthPoint(candidate, fontSize) <= maxWidthPt || line1.isEmpty()) {
                    if (!line1.isEmpty()) line1.append(' ');
                    line1.append(w);
                } else {
                    overflow = true;
                    line2.append(w);
                }
            } else {
                if (!line2.isEmpty()) line2.append(' ');
                line2.append(w);
            }
        }
        return new String[]{line1.toString(), line2.toString()};
    }

    private String fitTextToWidth(BaseFont font, float fontSize, String text, float maxWidthPt) {
        if (font.getWidthPoint(text, fontSize) <= maxWidthPt) {
            return text;
        }
        String trimmed = text;
        while (trimmed.length() > 4 && font.getWidthPoint(trimmed + "...", fontSize) > maxWidthPt) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + "...";
    }

    private void drawText(PdfContentByte cb, BaseFont font, float size, float xPt, float yPt, String text) {
        cb.saveState();
        cb.beginText();
        cb.setFontAndSize(font, size);
        cb.setTextMatrix(xPt, yPt);
        cb.showText(text);
        cb.endText();
        cb.restoreState();
    }

    private float mmToPt(BigDecimal mm) {
        return Utilities.millimetersToPoints(mm != null ? mm.floatValue() : 0f);
    }

    private float topMmToBottomPt(float pageHeightMm, float topYMm) {
        return Utilities.millimetersToPoints(Math.max(2f, pageHeightMm - topYMm));
    }

    private String formatSouthAsianNumber(BigDecimal amount) {
        BigDecimal scaled = amount.abs().setScale(2, RoundingMode.HALF_UP);
        String plain = scaled.toPlainString();
        int dot = plain.indexOf('.');
        String intPart = dot >= 0 ? plain.substring(0, dot) : plain;
        String decPart = dot >= 0 ? plain.substring(dot) : ".00";
        if (intPart.length() <= 3) {
            return intPart + decPart;
        }
        String lastThree = intPart.substring(intPart.length() - 3);
        String prefix = intPart.substring(0, intPart.length() - 3);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < prefix.length(); i++) {
            int rem = prefix.length() - i;
            sb.append(prefix.charAt(i));
            if (rem > 1 && rem % 2 == 1) {
                sb.append(',');
            }
        }
        sb.append(',').append(lastThree).append(decPart);
        return sb.toString();
    }

    private String sanitizeText(String raw) {
        return raw == null ? "" : raw.replaceAll("[\\r\\n]+", " ").trim();
    }

    private ChequePrintTemplate resolveTemplate(Long tenantId, Long companyId, Long templateId) {
        ensureDefaultTemplates(tenantId, companyId);
        if (templateId != null) {
            return templateRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, templateId)
                    .orElseThrow(() -> new ResourceNotFoundException("Cheque print template " + templateId + " not found"));
        }
        return templateRepository.findFirstByTenantIdAndCompanyIdAndIsDefaultTrueAndIsActiveTrue(tenantId, companyId)
                .orElseGet(() -> templateRepository
                        .findByTenantIdAndCompanyIdOrderByIsDefaultDescBankNameAsc(tenantId, companyId)
                        .stream().findFirst()
                        .orElseThrow(() -> new ResourceNotFoundException("No cheque print template available")));
    }

    private List<ChequePrintTemplate> ensureDefaultTemplates(Long tenantId, Long companyId) {
        List<ChequePrintTemplate> current = templateRepository
                .findByTenantIdAndCompanyIdOrderByIsDefaultDescBankNameAsc(tenantId, companyId);
        if (!current.isEmpty()) {
            return current;
        }

        List<ChequePrintTemplate> seeds = new ArrayList<>();
        seeds.add(preset(tenantId, companyId, "Nabil Bank", "Nabil Bank Standard (CTS-2010)", ChequeDateFormat.DDMMYYYY, "151.00", "11.50", "25.00", "27.00", "128.00", "34.00", "36.00", "112.00", "18.00", "44.00", "155.00", "41.00", true));
        seeds.add(preset(tenantId, companyId, "NIC Asia Bank", "NIC Asia Standard (CTS-2010)", ChequeDateFormat.DDMMYYYY, "150.00", "12.00", "24.00", "26.50", "128.00", "33.00", "35.50", "114.00", "18.00", "43.50", "156.00", "40.50", false));
        seeds.add(preset(tenantId, companyId, "Global IME Bank", "Global IME Standard (CTS-2010)", ChequeDateFormat.DDMMYYYY, "152.00", "11.00", "24.00", "27.50", "126.00", "34.00", "36.50", "112.00", "18.00", "44.50", "155.00", "41.50", false));
        seeds.add(preset(tenantId, companyId, "Nepal Investment Mega Bank (NIMB)", "NIMB Standard (CTS-2010)", ChequeDateFormat.DDMMYYYY, "149.00", "12.00", "25.00", "27.00", "128.00", "35.00", "36.00", "112.00", "18.00", "44.00", "154.00", "41.00", false));
        seeds.add(preset(tenantId, companyId, "Siddhartha Bank", "Siddhartha Bank Standard (CTS-2010)", ChequeDateFormat.DDMMYYYY, "151.00", "11.50", "24.00", "26.50", "128.00", "33.00", "35.50", "112.00", "18.00", "43.50", "156.00", "40.50", false));
        seeds.add(preset(tenantId, companyId, "Everest Bank", "Everest Bank Standard (CTS-2010)", ChequeDateFormat.DDMMYYYY, "150.00", "12.50", "24.00", "28.00", "126.00", "34.00", "37.00", "110.00", "18.00", "45.00", "155.00", "42.00", false));
        seeds.add(preset(tenantId, companyId, "Rastriya Banijya Bank (RBB)", "Rastriya Banijya Bank (CTS-2010)", ChequeDateFormat.BS, "146.00", "12.00", "26.00", "27.50", "125.00", "35.00", "36.50", "110.00", "18.00", "44.50", "154.00", "41.50", false));

        return templateRepository.saveAll(seeds);
    }

    private ChequePrintTemplate preset(
            Long tenantId, Long companyId,
            String bankName, String templateName, ChequeDateFormat fmt,
            String dateX, String dateY, String payeeX, String payeeY, String payeeW,
            String w1X, String w1Y, String w1W, String w2X, String w2Y,
            String figX, String figY, boolean isDefault
    ) {
        return ChequePrintTemplate.create(
                tenantId, companyId, bankName, templateName,
                new BigDecimal("203.00"), new BigDecimal("92.00"), fmt,
                new BigDecimal(dateX), new BigDecimal(dateY),
                new BigDecimal(payeeX), new BigDecimal(payeeY), new BigDecimal(payeeW),
                new BigDecimal(w1X), new BigDecimal(w1Y), new BigDecimal(w1W),
                new BigDecimal(w2X), new BigDecimal(w2Y),
                new BigDecimal(figX), new BigDecimal(figY),
                new BigDecimal("15.00"), new BigDecimal("11.00"),
                isDefault, "system"
        );
    }

    private void clearDefaultFlag(Long tenantId, Long companyId) {
        List<ChequePrintTemplate> all = templateRepository
                .findByTenantIdAndCompanyIdOrderByIsDefaultDescBankNameAsc(tenantId, companyId);
        for (ChequePrintTemplate t : all) {
            if (Boolean.TRUE.equals(t.getIsDefault())) {
                t.setIsDefault(false);
                templateRepository.save(t);
            }
        }
    }

    private ChequePrintTemplateResponse toResponse(ChequePrintTemplate t) {
        return new ChequePrintTemplateResponse(
                t.getId(),
                t.getBankName(),
                t.getTemplateName(),
                t.getPageWidthMm(),
                t.getPageHeightMm(),
                t.getDateFormat(),
                t.getDateXMm(),
                t.getDateYMm(),
                t.getPayeeXMm(),
                t.getPayeeYMm(),
                t.getPayeeWidthMm(),
                t.getAmountWordsLine1XMm(),
                t.getAmountWordsLine1YMm(),
                t.getAmountWordsLine1WidthMm(),
                t.getAmountWordsLine2XMm(),
                t.getAmountWordsLine2YMm(),
                t.getAmountFiguresXMm(),
                t.getAmountFiguresYMm(),
                t.getAcPayeeXMm(),
                t.getAcPayeeYMm(),
                Boolean.TRUE.equals(t.getIsDefault()),
                Boolean.TRUE.equals(t.getIsActive()),
                t.getUpdatedAt()
        );
    }
}
