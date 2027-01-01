package com.socialhub.feed.messaging;

import com.socialhub.platform.common.outbox.OutboxService;
import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeedMessagingConfig {

    public static final String FEED_EVENTS_QUEUE = "feed.events";
    public static final String FEED_EVENTS_DLQ = "feed.events.dlq";
    public static final String DEAD_LETTER_EXCHANGE = "socialhub.events.dlx";

    private static final List<String> ROUTING_KEYS = List.of(
            "PostPublished",
            "PostUpdated",
            "PostDeleted",
            "ProfilePrivacyChanged",
            "FriendshipEstablished",
            "FriendshipRemoved",
            "FollowAccepted",
            "FollowRemoved",
            "UserBlocked");

    @Bean
    public Declarables feedMessagingDeclarables() {
        Queue queue = QueueBuilder.durable(FEED_EVENTS_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(FEED_EVENTS_QUEUE)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(FEED_EVENTS_DLQ).build();
        TopicExchange eventsExchange = new TopicExchange(OutboxService.EXCHANGE_NAME, true, false);
        TopicExchange deadLetterExchange = new TopicExchange(DEAD_LETTER_EXCHANGE, true, false);

        List<Declarable> declarables = new ArrayList<>();
        declarables.add(queue);
        declarables.add(deadLetterQueue);
        declarables.add(eventsExchange);
        declarables.add(deadLetterExchange);
        for (String key : ROUTING_KEYS) {
            declarables.add(BindingBuilder.bind(queue).to(eventsExchange).with(key));
        }
        declarables.add(BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(FEED_EVENTS_QUEUE));
        return new Declarables(declarables);
    }
}
