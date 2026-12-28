package com.erp.business.pos.scan;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.pos.domain.PosVatType;
import com.erp.business.pos.pricing.PosPricingService;
import com.erp.business.pos.pricing.ResolvedPrice;
import com.erp.business.pos.scan.dto.ScannedItemResponse;
import com.erp.business.pos.scan.exception.ItemNotScannableException;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.TaxScheme;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PosItemLookupServiceImplTest {

    @Test
    void resolveFallsBackFromMissingBarcodeToSkuWithoutMarkingTransactionRollbackOnly() {
        ItemService itemService = mock(ItemService.class);
        PosPricingService pricingService = mock(PosPricingService.class);
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        BusinessContextAccessor context = mock(BusinessContextAccessor.class);

        ItemService.ItemResponse skuItem = mock(ItemService.ItemResponse.class);
        when(skuItem.getId()).thenReturn(3642L);
        when(skuItem.getSku()).thenReturn("ITM-3642");
        when(skuItem.getBarcode()).thenReturn(null);
        when(skuItem.getName()).thenReturn("Wireless Mouse");
        when(skuItem.getUnitCode()).thenReturn("PCS");
        when(skuItem.getIsStockable()).thenReturn(true);
        when(skuItem.getAvailableStock()).thenReturn(15L);

        when(itemService.findByBarcode("ITM-3642")).thenReturn(Optional.empty());
        when(itemService.findBySku("ITM-3642")).thenReturn(Optional.of(skuItem));

        when(context.getCompanyId()).thenReturn(10L);
        Company company = mock(Company.class);
        when(company.getTaxScheme()).thenReturn(TaxScheme.VAT_REGISTERED);
        when(companyRepository.findById(10L)).thenReturn(Optional.of(company));
        when(pricingService.resolvePrice(skuItem, true))
                .thenReturn(new ResolvedPrice(new BigDecimal("1200.00"), PosVatType.TAXABLE, new BigDecimal("13.00")));

        InventoryBarcodeResolver resolver = new InventoryBarcodeResolver(itemService);
        PosItemLookupServiceImpl service = new PosItemLookupServiceImpl(
                resolver, pricingService, companyRepository, context);

        assertThat(PosItemLookupServiceImpl.class.getAnnotation(Transactional.class)).isNull();

        RecordingTxManager txManager = new RecordingTxManager();
        TransactionTemplate txTemplate = new TransactionTemplate(txManager);
        ScannedItemResponse response = txTemplate.execute(status -> {
            ScannedItemResponse res = service.resolve("ITM-3642");
            assertThat(status.isRollbackOnly()).isFalse();
            return res;
        });

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(3642L);
        assertThat(response.sku()).isEqualTo("ITM-3642");
        assertThat(response.name()).isEqualTo("Wireless Mouse");
        assertThat(response.unitPrice()).isEqualByComparingTo("1200.00");
        assertThat(txManager.committedCount).isEqualTo(1);
        assertThat(txManager.rolledBackCount).isEqualTo(0);
    }

    @Test
    void resolveThrowsItemNotScannableWhenNeitherBarcodeNorSkuMatches() {
        ItemService itemService = mock(ItemService.class);
        PosPricingService pricingService = mock(PosPricingService.class);
        when(itemService.findByBarcode("UNKNOWN-999")).thenReturn(Optional.empty());
        when(itemService.findBySku("UNKNOWN-999")).thenReturn(Optional.empty());

        PosItemLookupServiceImpl service = new PosItemLookupServiceImpl(
                new InventoryBarcodeResolver(itemService), pricingService, null, null);

        assertThatThrownBy(() -> service.resolve("UNKNOWN-999"))
                .isInstanceOf(ItemNotScannableException.class)
                .hasMessageContaining("UNKNOWN-999");
    }

    private static final class RecordingTxManager extends AbstractPlatformTransactionManager {
        private static final long serialVersionUID = 1L;
        int committedCount;
        int rolledBackCount;

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            committedCount++;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rolledBackCount++;
        }
    }
}
