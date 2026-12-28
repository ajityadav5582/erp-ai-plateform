package com.erp.business.inventory.items.barcode;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.TaxabilityType;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.items.exception.ItemNotFoundException;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.Utilities;
import com.lowagie.text.pdf.Barcode;
import com.lowagie.text.pdf.Barcode128;
import com.lowagie.text.pdf.BarcodeEAN;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates printable barcode sticker label PDFs for A4 24-up sheets ({@code 70x37 mm})
 * and thermal roll labels ({@code 50x25 mm}).
 */
@Service
@Slf4j
public class BarcodeLabelPdfService {

    private static final int MAX_LABELS_PER_REQUEST = 2400;
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final ItemRepository itemRepository;
    private final ObjectProvider<CompanyRepository> companyRepositoryProvider;
    private final InStoreBarcodeService inStoreBarcodeService;
    private CompanyRepository explicitCompanyRepository;

    @Autowired
    public BarcodeLabelPdfService(ItemRepository itemRepository,
                                  ObjectProvider<CompanyRepository> companyRepositoryProvider,
                                  InStoreBarcodeService inStoreBarcodeService) {
        this.itemRepository = itemRepository;
        this.companyRepositoryProvider = companyRepositoryProvider;
        this.inStoreBarcodeService = inStoreBarcodeService;
    }

    public BarcodeLabelPdfService(ItemRepository itemRepository,
                                  CompanyRepository companyRepository,
                                  InStoreBarcodeService inStoreBarcodeService) {
        this.itemRepository = itemRepository;
        this.companyRepositoryProvider = null;
        this.explicitCompanyRepository = companyRepository;
        this.inStoreBarcodeService = inStoreBarcodeService;
    }

    private record ExpandedLabel(
            String itemName,
            String sku,
            String barcode,
            String priceText
    ) {
    }

    @Transactional
    public byte[] generateLabelsPdf(Long tenantId, Long companyId, BarcodeLabelsPdfRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("At least one item is required for label printing");
        }

        BarcodeLabelPaperFormat format = request.paperFormat() != null
                ? request.paperFormat()
                : BarcodeLabelPaperFormat.A4_24UP;

        CompanyRepository companyRepo = explicitCompanyRepository != null
                ? explicitCompanyRepository
                : (companyRepositoryProvider != null ? companyRepositoryProvider.getIfAvailable() : null);
        boolean companyVatRegistered = companyRepo != null
                && companyRepo.findById(companyId)
                        .map(Company::isVatRegistered)
                        .orElse(false);

        List<ExpandedLabel> labels = new ArrayList<>();
        int totalCount = 0;

        for (BarcodeLabelsPdfRequest.LabelItemRequest line : request.items()) {
            if (line == null || line.itemId() == null) {
                continue;
            }
            int qty = line.quantity() != null ? line.quantity() : 1;
            if (qty < 1) {
                throw new IllegalArgumentException("Label quantity must be at least 1");
            }
            totalCount += qty;
            if (totalCount > MAX_LABELS_PER_REQUEST) {
                throw new IllegalArgumentException(
                        "Cannot print more than " + MAX_LABELS_PER_REQUEST + " labels in a single PDF");
            }

            Item item = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, line.itemId())
                    .orElseThrow(() -> new ItemNotFoundException(line.itemId()));

            String code = item.getBarcode() != null ? item.getBarcode().trim() : "";
            if (code.isEmpty()) {
                if (request.autoGenerateMissing()) {
                    code = inStoreBarcodeService.generateNextEan13(tenantId, companyId);
                    item.assignGeneratedBarcode(code);
                    itemRepository.save(item);
                } else {
                    throw new IllegalArgumentException(
                            "Item '" + item.getNameEn() + "' does not have a barcode. "
                                    + "Enable 'Create barcodes for items that have none' or assign one first.");
                }
            }

            String priceText = request.includePriceWithVat()
                    ? formatDisplayPrice(item, companyVatRegistered)
                    : null;

            for (int i = 0; i < qty; i++) {
                labels.add(new ExpandedLabel(item.getNameEn(), item.getSku(), code, priceText));
            }
        }

        if (labels.isEmpty()) {
            throw new IllegalArgumentException("No labels selected to print");
        }

        return format == BarcodeLabelPaperFormat.ROLL_50X25
                ? renderRoll50x25Pdf(labels)
                : renderA424UpPdf(labels);
    }

    private byte[] renderA424UpPdf(List<ExpandedLabel> labels) {
        final int cols = 3;
        final int rows = 8;
        final int perPage = cols * rows;
        final float labelW = Utilities.millimetersToPoints(70f);
        final float labelH = Utilities.millimetersToPoints(37f);
        final float marginX = (PageSize.A4.getWidth() - cols * labelW) / 2f;
        final float marginY = (PageSize.A4.getHeight() - rows * labelH) / 2f;

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 0, 0, 0, 0);
            PdfWriter writer = PdfWriter.getInstance(doc, baos);
            doc.open();
            PdfContentByte cb = writer.getDirectContent();
            BaseFont baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
            BaseFont boldFont = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, false);

            for (int i = 0; i < labels.size(); i++) {
                if (i > 0 && i % perPage == 0) {
                    doc.newPage();
                }
                int idxInPage = i % perPage;
                int row = idxInPage / cols;
                int col = idxInPage % cols;
                float x = marginX + col * labelW;
                float y = PageSize.A4.getHeight() - marginY - (row + 1) * labelH;
                drawLabelCell(cb, baseFont, boldFont, labels.get(i), x, y, labelW, labelH, true);
            }

            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate A4 24-up barcode label PDF", ex);
        }
    }

    private byte[] renderRoll50x25Pdf(List<ExpandedLabel> labels) {
        final float labelW = Utilities.millimetersToPoints(50f);
        final float labelH = Utilities.millimetersToPoints(25f);
        Rectangle pageSize = new Rectangle(labelW, labelH);

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(pageSize, 0, 0, 0, 0);
            PdfWriter writer = PdfWriter.getInstance(doc, baos);
            doc.open();
            PdfContentByte cb = writer.getDirectContent();
            BaseFont baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
            BaseFont boldFont = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, false);

            for (int i = 0; i < labels.size(); i++) {
                if (i > 0) {
                    doc.newPage();
                }
                drawLabelCell(cb, baseFont, boldFont, labels.get(i), 0, 0, labelW, labelH, false);
            }

            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate 50x25mm thermal barcode label PDF", ex);
        }
    }

    private void drawLabelCell(PdfContentByte cb,
                               BaseFont baseFont,
                               BaseFont boldFont,
                               ExpandedLabel label,
                               float x, float y, float w, float h,
                               boolean isA4Sheet) throws Exception {
        float padX = isA4Sheet ? 8f : 4f;
        float topPad = isA4Sheet ? 6f : 3.5f;
        float bottomPad = isA4Sheet ? 5f : 3f;

        if (isA4Sheet) {
            cb.saveState();
            cb.setColorStroke(new Color(225, 228, 232));
            cb.setLineWidth(0.35f);
            cb.rectangle(x + 1f, y + 1f, w - 2f, h - 2f);
            cb.stroke();
            cb.restoreState();
        }

        float titleFontSize = isA4Sheet ? 8f : 6.8f;
        float priceFontSize = isA4Sheet ? 8f : 6.5f;
        int maxTitleChars = isA4Sheet ? 34 : 26;

        String title = abbreviate(label.itemName(), maxTitleChars);
        Font titleFont = new Font(boldFont, titleFontSize, Font.NORMAL, Color.BLACK);
        ColumnText.showTextAligned(
                cb,
                Element.ALIGN_CENTER,
                new Phrase(title, titleFont),
                x + w / 2f,
                y + h - topPad - titleFontSize,
                0
        );

        Image barcodeImg = buildBarcodeImage(cb, baseFont, label.barcode(), isA4Sheet);
        float maxBarcodeW = w - (padX * 2f);
        float reservedBottom = label.priceText() != null ? (bottomPad + priceFontSize + 3f) : bottomPad;
        float maxBarcodeH = Math.max(16f, h - topPad - titleFontSize - reservedBottom - 5f);
        barcodeImg.scaleToFit(maxBarcodeW, maxBarcodeH);
        float imgX = x + (w - barcodeImg.getScaledWidth()) / 2f;
        float imgY = y + reservedBottom + Math.max(0f, (maxBarcodeH - barcodeImg.getScaledHeight()) / 2f);
        barcodeImg.setAbsolutePosition(imgX, imgY);
        cb.addImage(barcodeImg);

        if (label.priceText() != null && !label.priceText().isBlank()) {
            Font priceFont = new Font(boldFont, priceFontSize, Font.NORMAL, Color.BLACK);
            ColumnText.showTextAligned(
                    cb,
                    Element.ALIGN_CENTER,
                    new Phrase(label.priceText(), priceFont),
                    x + w / 2f,
                    y + bottomPad + 1f,
                    0
            );
        }
    }

    private Image buildBarcodeImage(PdfContentByte cb, BaseFont font, String code, boolean isA4Sheet) {
        if (InStoreBarcodeServiceImpl.isValidEan13(code)) {
            BarcodeEAN ean = new BarcodeEAN();
            ean.setCodeType(Barcode.EAN13);
            ean.setCode(code);
            ean.setBarHeight(isA4Sheet ? 38f : 24f);
            ean.setX(isA4Sheet ? 1.05f : 0.85f);
            ean.setFont(font);
            ean.setSize(isA4Sheet ? 7.5f : 6f);
            ean.setBaseline(isA4Sheet ? 8f : 6.5f);
            return ean.createImageWithBarcode(cb, Color.BLACK, Color.BLACK);
        }

        Barcode128 code128 = new Barcode128();
        code128.setCodeType(Barcode.CODE128);
        code128.setCode(code);
        code128.setBarHeight(isA4Sheet ? 34f : 22f);
        code128.setX(isA4Sheet ? 0.9f : 0.75f);
        code128.setFont(font);
        code128.setSize(isA4Sheet ? 7f : 5.5f);
        return code128.createImageWithBarcode(cb, Color.BLACK, Color.BLACK);
    }

    private String formatDisplayPrice(Item item, boolean companyVatRegistered) {
        BigDecimal price = item.getSellingPrice();
        if (price == null) {
            return null;
        }
        boolean addVat = companyVatRegistered
                && item.getTaxabilityType() == TaxabilityType.TAXABLE
                && !Boolean.TRUE.equals(item.getIsVatInclusive());

        if (addVat) {
            BigDecimal vatRate = item.getVatRate() != null ? item.getVatRate() : Item.DEFAULT_VAT_RATE;
            BigDecimal factor = BigDecimal.ONE.add(vatRate.divide(ONE_HUNDRED, 6, RoundingMode.HALF_UP));
            BigDecimal inclVat = price.multiply(factor).setScale(2, RoundingMode.HALF_UP);
            return "NPR " + inclVat.toPlainString() + " (incl. VAT)";
        }
        return "NPR " + price.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String abbreviate(String value, int maxLen) {
        if (value == null) return "";
        String trimmed = value.trim();
        if (trimmed.length() <= maxLen) return trimmed;
        return trimmed.substring(0, Math.max(1, maxLen - 1)).trim() + "…";
    }
}
