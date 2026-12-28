package com.erp.business.inventory.items;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.infrastructure.persistence.BrandRepository;
import com.erp.business.inventory.infrastructure.persistence.CategoryRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemBarcodeRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.StockBalanceRepository;
import com.erp.business.inventory.infrastructure.persistence.StockMovementRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.interfaces.adapter.ItemServiceAdapter;
import com.erp.business.inventory.items.mapper.ItemMapper;
import com.erp.business.inventory.interfaces.recipe.RecipePort;
import com.erp.business.inventory.stock.StockMovementService;
import com.erp.platform.business.context.BusinessContextAccessor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ItemServiceAdapterTransactionTest {

    @Test
    void findByBarcodeMissFollowedByFindBySkuDoesNotMarkOuterTransactionRollbackOnly() {
        ItemRepository itemRepo = mock(ItemRepository.class);
        Unit uom = Unit.create(1L, 10L, "Pieces", "PCS", UnitDimension.COUNT, "pcs", 0, null, null, null);
        Item skuItem = Item.create(1L, 10L, "ITM-3642", "Scanned Widget", uom, new BigDecimal("250.00"), null);

        when(itemRepo.findByTenantIdAndCompanyIdAndAnyBarcode(1L, 10L, "ITM-3642"))
                .thenReturn(Optional.empty());
        when(itemRepo.findByTenantIdAndCompanyIdAndSku(1L, 10L, "ITM-3642"))
                .thenReturn(Optional.of(skuItem));

        ItemServiceImpl rawService = new ItemServiceImpl(
                itemRepo,
                mock(CategoryRepository.class),
                mock(BrandRepository.class),
                mock(ItemBarcodeRepository.class),
                mock(UnitRepository.class),
                new ItemMapper(),
                mock(StockMovementService.class),
                mock(StockMovementRepository.class),
                mock(StockBalanceRepository.class),
                mock(RecipePort.class));

        RecordingTxManager txManager = new RecordingTxManager();
        TransactionInterceptor txInterceptor = new TransactionInterceptor();
        txInterceptor.setTransactionManager((TransactionManager) txManager);
        txInterceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        ProxyFactory pf = new ProxyFactory(rawService);
        pf.addAdvice(txInterceptor);
        ItemService proxiedInternalService = (ItemService) pf.getProxy();

        BusinessContextAccessor context = mock(BusinessContextAccessor.class);
        when(context.getTenantId()).thenReturn(1L);
        when(context.getCompanyId()).thenReturn(10L);

        ItemServiceAdapter adapter = new ItemServiceAdapter(proxiedInternalService, context);

        com.erp.business.inventory.interfaces.item.ItemService.ItemResponse result =
                new TransactionTemplate(txManager).execute(status -> {
                    Optional<com.erp.business.inventory.interfaces.item.ItemService.ItemResponse> resolved =
                            adapter.findByBarcode("ITM-3642").or(() -> adapter.findBySku("ITM-3642"));
                    assertThat(status.isRollbackOnly()).isFalse();
                    return resolved.orElse(null);
                });

        assertThat(result).isNotNull();
        assertThat(result.getSku()).isEqualTo("ITM-3642");
        assertThat(txManager.rolledBackCount).isZero();
        assertThat(txManager.committedCount).isEqualTo(1);
    }

    private static final class RecordingTxManager extends AbstractPlatformTransactionManager {
        private static final long serialVersionUID = 1L;
        private boolean active;
        int committedCount;
        int rolledBackCount;

        @Override
        protected Object doGetTransaction() {
            return this;
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            return active;
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            active = true;
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            active = false;
            committedCount++;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            active = false;
            rolledBackCount++;
        }
    }
}
