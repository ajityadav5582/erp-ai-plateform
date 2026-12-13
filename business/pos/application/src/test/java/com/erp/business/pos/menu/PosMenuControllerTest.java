package com.erp.business.pos.menu;

import com.erp.platform.business.context.BusinessContextAccessor;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class PosMenuControllerTest {

    @Test
    void menuIncludesAnalyticsDashboardLinkToPosRoot() {
        PosMenuController controller = new PosMenuController(mock(BusinessContextAccessor.class));

        PosMenuController.PosMenuResponse body = controller.getMenu().getBody();

        assertThat(body).isNotNull();
        assertThat(body.items()).isNotEmpty();
        assertThat(body.items().get(0).title()).isEqualTo("Analytics Dashboard");
        assertThat(body.items().get(0).href()).isEqualTo("/pos");
        assertThat(body.items().get(0).icon()).isEqualTo("dashboard");
    }
}
