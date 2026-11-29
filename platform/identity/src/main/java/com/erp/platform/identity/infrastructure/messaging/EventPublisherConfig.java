package com.erp.platform.identity.infrastructure.messaging;

import com.erp.platform.events.EventPublisher;
import com.erp.platform.events.domain.DomainEvent;
import com.erp.platform.events.integration.IntegrationEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Wires the {@link EventPublisher} infrastructure bean.
 *
 * <p>Provides a Kafka-backed {@link EventPublisher} implementation when Kafka is configured,
 * or a no-op fallback when running in local/monolith mode without a broker.
 *
 * @since 1.0.0
 */
@Configuration
public class EventPublisherConfig {

    @Bean
    public EventPublisher<DomainEvent<?>> eventPublisher(
            @Autowired(required = false) KafkaTemplate<String, Object> kafkaTemplate) {
        if (kafkaTemplate != null) {
            return new KafkaEventPublisher(kafkaTemplate);
        }
        return new EventPublisher<>() {
            @Override
            public void publish(DomainEvent<?> event) {}
            @Override
            public void publish(IntegrationEvent<?> event) {}
            @Override
            public void publishAsync(DomainEvent<?> event) {}
            @Override
            public void publishAsync(IntegrationEvent<?> event) {}
        };
    }
}
