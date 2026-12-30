package com.socialhub.profile.messaging;

import com.socialhub.platform.common.outbox.OutboxService;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ProfileMessagingConfig {

    public static final String USER_REGISTERED_QUEUE = "profile.user-registered";
    public static final String USER_REGISTERED_DLQ = "profile.user-registered.dlq";
    public static final String DEAD_LETTER_EXCHANGE = "socialhub.events.dlx";

    @Bean
    public Declarables profileMessagingDeclarables() {
        Queue queue = QueueBuilder.durable(USER_REGISTERED_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(USER_REGISTERED_QUEUE)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(USER_REGISTERED_DLQ).build();
        TopicExchange eventsExchange = new TopicExchange(OutboxService.EXCHANGE_NAME, true, false);
        TopicExchange deadLetterExchange = new TopicExchange(DEAD_LETTER_EXCHANGE, true, false);

        Binding binding = BindingBuilder.bind(queue).to(eventsExchange).with("UserRegistered");
        Binding deadLetterBinding =
                BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(USER_REGISTERED_QUEUE);
        return new Declarables(queue, deadLetterQueue, eventsExchange, deadLetterExchange, binding, deadLetterBinding);
    }
}
