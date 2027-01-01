package com.socialhub.group.config;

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
public class GroupMessagingConfig {

    public static final String GROUP_EVENTS_QUEUE = "group.events";
    public static final String GROUP_EVENTS_DLQ = "group.events.dlq";
    public static final String DEAD_LETTER_EXCHANGE = "socialhub.events.dlx";

    private static final java.util.List<String> ROUTING_KEYS =
            java.util.List.of(
                    "GroupCreated",
                    "GroupUpdated",
                    "GroupDeleted",
                    "GroupMemberAdded",
                    "GroupMemberRemoved",
                    "GroupJoinRequested",
                    "GroupJoinRequestApproved",
                    "GroupJoinRequestRejected",
                    "GroupMembershipChanged");

    @Bean
    public Declarables groupMessagingDeclarables() {
        Queue queue = QueueBuilder.durable(GROUP_EVENTS_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(GROUP_EVENTS_QUEUE)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(GROUP_EVENTS_DLQ).build();
        TopicExchange eventsExchange = new TopicExchange(OutboxService.EXCHANGE_NAME, true, false);
        TopicExchange deadLetterExchange = new TopicExchange(DEAD_LETTER_EXCHANGE, true, false);

        var declarables = new java.util.ArrayList<org.springframework.amqp.core.Declarable>();
        declarables.add(queue);
        declarables.add(deadLetterQueue);
        declarables.add(eventsExchange);
        declarables.add(deadLetterExchange);
        for (String key : ROUTING_KEYS) {
            declarables.add(BindingBuilder.bind(queue).to(eventsExchange).with(key));
        }
        declarables.add(BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(GROUP_EVENTS_QUEUE));
        return new Declarables(declarables);
    }
}
