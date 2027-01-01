package com.socialhub.messaging.config;

import com.socialhub.messaging.interceptor.JwtHandshakeInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP over WebSocket configuration with RabbitMQ message broker for distributed fan-out.
 *
 * Endpoints:
 * - /ws/messages (with SockJS fallback) - main messaging WebSocket endpoint
 *
 * Destination prefixes:
 * - /app - client-to-server messages (MessageMapping)
 * - /topic - server-to-client broadcast (subscribe for conversation messages)
 * - /user - user-specific messages (notifications, acks) - rewritten to /topic/user.* by JwtHandshakeInterceptor
 */
@Configuration
@EnableWebSocketMessageBroker
public class StompWebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtHandshakeInterceptor jwtHandshakeInterceptor;

    @Value("${spring.rabbitmq.host:localhost}")
    private String rabbitHost;

    @Value("${spring.rabbitmq.stomp-port:61613}")
    private int rabbitPort;

    @Value("${spring.rabbitmq.virtual-host:/}")
    private String rabbitVirtualHost;

    @Value("${spring.rabbitmq.username:socialhub}")
    private String rabbitUsername;

    @Value("${spring.rabbitmq.password:socialhub_dev_password}")
    private String rabbitPassword;

    @Value("${socialhub.messaging.allowed-origin-patterns:http://localhost:4200}")
    private String allowedOriginPatterns;

    public StompWebSocketConfig(JwtHandshakeInterceptor jwtHandshakeInterceptor) {
        this.jwtHandshakeInterceptor = jwtHandshakeInterceptor;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Application destination prefix (client -> server via @MessageMapping)
        registry.setApplicationDestinationPrefixes("/app");

        // Broker destination prefixes (server -> client via @SubscribeMapping / SimpMessagingTemplate)
        // Using STOMP broker relay with RabbitMQ for multi-instance fan-out
        // NOTE: /user is intentionally omitted - RabbitMQ's STOMP plugin doesn't support
        // Spring's /user namespace. JwtHandshakeInterceptor rewrites /user/queue/*
        // subscriptions to /topic/user.{userId}.* topics which RabbitMQ supports.
        registry.enableStompBrokerRelay("/topic", "/queue")
                .setRelayHost(rabbitHost)
                .setRelayPort(rabbitPort)
                .setVirtualHost(rabbitVirtualHost)
                .setClientLogin(rabbitUsername)
                .setClientPasscode(rabbitPassword)
                .setSystemLogin(rabbitUsername)
                .setSystemPasscode(rabbitPassword);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(jwtHandshakeInterceptor);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Main WebSocket endpoint with SockJS fallback for proxy/corporate environments
        registry.addEndpoint("/ws/messages")
                .addInterceptors(jwtHandshakeInterceptor)
                .setAllowedOriginPatterns(allowedOriginPatterns.split("\\s*,\\s*"))
                .withSockJS();
    }
}
