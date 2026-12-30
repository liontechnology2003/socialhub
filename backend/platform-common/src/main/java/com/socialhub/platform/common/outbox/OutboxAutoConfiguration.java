package com.socialhub.platform.common.outbox;

import tools.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables the transactional outbox for services that opt in with
 * {@code socialhub.outbox.enabled=true}. Entities in the service package and
 * the shared outbox entity are scanned together.
 */
@AutoConfiguration(after = {HibernateJpaAutoConfiguration.class, RabbitAutoConfiguration.class})
@ConditionalOnClass({EntityManager.class, RabbitTemplate.class})
@ConditionalOnProperty(prefix = "socialhub.outbox", name = "enabled", havingValue = "true")
@EntityScan(basePackages = "com.socialhub")
@EnableScheduling
public class OutboxAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public TopicExchange socialHubEventsExchange() {
        return new TopicExchange(OutboxService.EXCHANGE_NAME, true, false);
    }

    @Bean
    @ConditionalOnMissingBean
    public OutboxService outboxService(
            EntityManager entityManager,
            ObjectMapper objectMapper,
            @Value("${spring.application.name:unknown-service}") String producer) {
        return new OutboxService(entityManager, objectMapper, producer);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(RabbitTemplate.class)
    @ConditionalOnProperty(
            prefix = "socialhub.outbox",
            name = "publisher-enabled",
            havingValue = "true",
            matchIfMissing = true)
    public OutboxPublisher outboxPublisher(
            EntityManager entityManager,
            RabbitTemplate rabbitTemplate,
            @Value("${socialhub.outbox.batch-size:50}") int batchSize,
            @Value("${socialhub.outbox.max-attempts:5}") int maxAttempts) {
        return new OutboxPublisher(entityManager, rabbitTemplate, batchSize, maxAttempts);
    }
}
