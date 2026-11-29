package com.erp.business.pos.restaurant.dto;

import com.erp.business.pos.restaurant.domain.KitchenOrder;
import com.erp.business.pos.restaurant.domain.KitchenOrderLine;
import lombok.Builder;
import lombok.Value;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Value
@Builder
public class KdsOrderEvent {
    String eventType; // "ORDER_FIRED", "STATUS_UPDATED"
    Long kitchenOrderId;
    String kotNumber;
    Long tableId;
    Long sessionId;
    String waiter;
    String orderType;
    String tokenNumber;
    String deliveryPartner;
    String customerPhone;
    int course;
    KitchenOrder.Status status;
    Instant firedAt;
    Instant timestamp;
    Long companyId;
    Long tenantId;
    List<KitchenOrderLineDto> lines;

    @Value
    @Builder
    public static class KitchenOrderLineDto {
        Long id;
        Long itemId;
        String itemCode;
        String itemName;
        BigDecimal quantity;
        String notes;
        String modifiers;
        BigDecimal modifierPrice;
        String station;
        int course;

        public static KitchenOrderLineDto from(KitchenOrderLine line) {
            if (line == null) return null;
            return KitchenOrderLineDto.builder()
                    .id(line.getId())
                    .itemId(line.getItemId())
                    .itemCode(line.getItemCode())
                    .itemName(line.getItemName())
                    .quantity(line.getQuantity())
                    .notes(line.getNotes())
                    .modifiers(line.getModifiers())
                    .modifierPrice(line.getModifierPrice())
                    .station(line.getStation())
                    .course(line.getCourse())
                    .build();
        }
    }
}
