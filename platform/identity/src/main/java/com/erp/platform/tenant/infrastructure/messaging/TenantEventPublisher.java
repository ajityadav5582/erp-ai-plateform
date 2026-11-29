package com.erp.platform.tenant.infrastructure.messaging;

import com.erp.platform.events.domain.DomainEvent;
import com.erp.platform.tenant.domain.TenantCreatedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Event publisher for tenant domain events.
 *
 * <p>Publishes tenant events to Kafka for consumption by other services.
 *
 * @since 1.0.0
 */
@Component
@Slf4j
public class TenantEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public TenantEventPublisher(@org.springframework.beans.factory.annotation.Autowired(required = false) KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @EventListener
    public void handle(TenantCreatedEvent event) {
        log.info("Publishing tenant created event: {}", event.tenantCode());
        if (kafkaTemplate != null) {
            kafkaTemplate.send("tenant.created", event.tenantCode(), event);
        } else {
            log.debug("KafkaTemplate not configured; skipping Kafka publish for {}", event.tenantCode());
        }
    }
}
