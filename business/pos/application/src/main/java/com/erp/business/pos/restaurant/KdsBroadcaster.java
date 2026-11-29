package com.erp.business.pos.restaurant;

import com.erp.business.pos.restaurant.domain.KitchenOrder;
import com.erp.business.pos.restaurant.domain.KitchenOrderLine;
import com.erp.business.pos.restaurant.dto.KdsOrderEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class KdsBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;

    public void broadcastOrderFired(Long tenantId, Long companyId, KitchenOrder order, List<KitchenOrderLine> lines) {
        if (messagingTemplate == null || order == null) return;
        try {
            List<KdsOrderEvent.KitchenOrderLineDto> lineDtos = lines != null
                    ? lines.stream().map(KdsOrderEvent.KitchenOrderLineDto::from).toList()
                    : Collections.emptyList();

            KdsOrderEvent event = KdsOrderEvent.builder()
                    .eventType("ORDER_FIRED")
                    .kitchenOrderId(order.getId())
                    .kotNumber(order.getKotNumber())
                    .tableId(order.getTableId())
                    .sessionId(order.getSessionId())
                    .waiter(order.getWaiter())
                    .orderType(order.getOrderType())
                    .tokenNumber(order.getTokenNumber())
                    .deliveryPartner(order.getDeliveryPartner())
                    .customerPhone(order.getCustomerPhone())
                    .course(order.getCourse())
                    .status(order.getStatus())
                    .firedAt(order.getFiredAt())
                    .timestamp(Instant.now())
                    .companyId(companyId)
                    .tenantId(tenantId)
                    .lines(lineDtos)
                    .build();

            // Broadcast to company-wide KDS topic
            String companyTopic = "/topic/kitchen-orders/" + companyId;
            messagingTemplate.convertAndSend(companyTopic, event);
            messagingTemplate.convertAndSend("/topic/companies/" + companyId + "/kds", event);

            // Broadcast to individual station topics
            Set<String> stations = lineDtos.stream()
                    .map(KdsOrderEvent.KitchenOrderLineDto::getStation)
                    .filter(s -> s != null && !s.isBlank())
                    .collect(Collectors.toSet());

            for (String station : stations) {
                messagingTemplate.convertAndSend(companyTopic + "/" + station.toUpperCase(), event);
            }
            log.debug("Broadcasted ORDER_FIRED event for KOT: {} to company: {}", order.getKotNumber(), companyId);
        } catch (Exception ex) {
            log.warn("Failed to broadcast ORDER_FIRED for order {}: {}", order.getId(), ex.getMessage());
        }
    }

    public void broadcastStatusChanged(Long tenantId, Long companyId, KitchenOrder order, List<KitchenOrderLine> lines) {
        if (messagingTemplate == null || order == null) return;
        try {
            List<KdsOrderEvent.KitchenOrderLineDto> lineDtos = lines != null
                    ? lines.stream().map(KdsOrderEvent.KitchenOrderLineDto::from).toList()
                    : Collections.emptyList();

            KdsOrderEvent event = KdsOrderEvent.builder()
                    .eventType("STATUS_UPDATED")
                    .kitchenOrderId(order.getId())
                    .kotNumber(order.getKotNumber())
                    .tableId(order.getTableId())
                    .sessionId(order.getSessionId())
                    .waiter(order.getWaiter())
                    .orderType(order.getOrderType())
                    .tokenNumber(order.getTokenNumber())
                    .deliveryPartner(order.getDeliveryPartner())
                    .customerPhone(order.getCustomerPhone())
                    .course(order.getCourse())
                    .status(order.getStatus())
                    .firedAt(order.getFiredAt())
                    .timestamp(Instant.now())
                    .companyId(companyId)
                    .tenantId(tenantId)
                    .lines(lineDtos)
                    .build();

            String companyTopic = "/topic/kitchen-orders/" + companyId;
            messagingTemplate.convertAndSend(companyTopic, event);
            messagingTemplate.convertAndSend("/topic/companies/" + companyId + "/kds", event);

            Set<String> stations = lineDtos.stream()
                    .map(KdsOrderEvent.KitchenOrderLineDto::getStation)
                    .filter(s -> s != null && !s.isBlank())
                    .collect(Collectors.toSet());

            for (String station : stations) {
                messagingTemplate.convertAndSend(companyTopic + "/" + station.toUpperCase(), event);
            }
            log.debug("Broadcasted STATUS_UPDATED event for KOT: {} status: {} to company: {}",
                    order.getKotNumber(), order.getStatus(), companyId);
        } catch (Exception ex) {
            log.warn("Failed to broadcast STATUS_UPDATED for order {}: {}", order.getId(), ex.getMessage());
        }
    }
}

