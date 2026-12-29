package com.erp.business.reports.export;

import com.erp.business.reports.vat.annex10.VatReturnResponse;
import com.erp.business.reports.tax.vat.VatSummaryReportResponse;
import com.erp.business.reports.vat.annex5.Annex5SalesBookResponse;
import com.erp.business.reports.vat.annex7.Annex7DebitNoteResponse;
import com.erp.business.reports.vat.annex8.Annex8PurchaseBookResponse;
import com.erp.business.reports.vat.annex9.Annex9CreditNoteResponse;

public interface VatReportExportService {
    byte[] exportAnnex5Excel(Annex5SalesBookResponse data);
    byte[] exportAnnex5Pdf(Annex5SalesBookResponse data);

    byte[] exportAnnex7Excel(Annex7DebitNoteResponse data);
    byte[] exportAnnex7Pdf(Annex7DebitNoteResponse data);

    byte[] exportAnnex8Excel(Annex8PurchaseBookResponse data);
    byte[] exportAnnex8Pdf(Annex8PurchaseBookResponse data);

    byte[] exportAnnex9Excel(Annex9CreditNoteResponse data);
    byte[] exportAnnex9Pdf(Annex9CreditNoteResponse data);

    byte[] exportAnnex10Excel(VatReturnResponse data, String companyName, String companyPan, String fiscalYearCode);
    byte[] exportAnnex10Pdf(VatReturnResponse data, String companyName, String companyPan, String fiscalYearCode);

    byte[] exportVatSummaryExcel(VatSummaryReportResponse data);

    byte[] exportToCsv(String[] headers, String[][] rows);
}

