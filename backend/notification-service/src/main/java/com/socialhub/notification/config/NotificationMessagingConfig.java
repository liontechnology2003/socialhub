package com.socialhub.notification.config;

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
public class NotificationMessagingConfig {

    public static final String NOTIFICATION_EVENTS_QUEUE = "notification.events";
    public static final String NOTIFICATION_EVENTS_DLQ = "notification.events.dlq";
    public static final String DEAD_LETTER_EXCHANGE = "socialhub.events.dlx";

    private static final java.util.List<String> ROUTING_KEYS =
            java.util.List.of(
                    "UserRegistered",
                    "FriendRequestCreated",
                    "FriendshipEstablished",
                    "FollowAccepted",
                    "PostPublished",
                    "StoryPublished",
                    "MessageSent",
                    "PostLiked",
                    "CommentCreated");

    @Bean
    public Declarables notificationMessagingDeclarables() {
        Queue queue = QueueBuilder.durable(NOTIFICATION_EVENTS_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(NOTIFICATION_EVENTS_QUEUE)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(NOTIFICATION_EVENTS_DLQ).build();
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
        declarables.add(BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(NOTIFICATION_EVENTS_QUEUE));
        return new Declarables(declarables);
    }
}
