import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { Client, IMessage, StompSubscription } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { AuthService } from './auth.service';
import { WebSocketConnectionState } from './api.models';

type WebSocketChannel = 'messages' | 'notifications';

const ENDPOINTS: Record<WebSocketChannel, string> = {
  messages: '/ws/messages',
  notifications: '/ws/notifications',
};

/** Owns the authenticated STOMP connections used by messaging and notifications. */
@Injectable({ providedIn: 'root' })
export class WebSocketService {
  private readonly auth = inject(AuthService);

  readonly #states = {
    messages: signal<WebSocketConnectionState>('disconnected'),
    notifications: signal<WebSocketConnectionState>('disconnected'),
  };
  readonly #clients = new Map<WebSocketChannel, Client>();
  readonly #connectionTokens = new Map<WebSocketChannel, string>();
  readonly #subscriptions = new Map<WebSocketChannel, Map<string, StompSubscription>>();
  readonly #reconnectAttempts = new Map<WebSocketChannel, number>();
  readonly #reconnectTimers = new Map<WebSocketChannel, ReturnType<typeof setTimeout>>();
  readonly #maxReconnectAttempts = 10;
  readonly #baseReconnectDelay = 1000;
  readonly #maxReconnectDelay = 30000;

  readonly state = computed(() => this.#states.messages());
  readonly isConnected = computed(() => this.#states.messages() === 'connected');
  readonly notificationsState = computed(() => this.#states.notifications());
  readonly notificationsConnected = computed(() => this.#states.notifications() === 'connected');

  constructor() {
    effect(() => {
      const authenticated = this.auth.isAuthenticated();
      const token = this.auth.token();
      if (authenticated && token) {
        for (const channel of ['messages', 'notifications'] as const) {
          if (this.#connectionTokens.get(channel) === token) continue;
          this.disconnect(channel);
          this.#connectionTokens.set(channel, token);
          this.#reconnectAttempts.set(channel, 0);
          this.connect(channel);
        }
      } else {
        this.disconnect('messages');
        this.disconnect('notifications');
        this.#connectionTokens.clear();
      }
    });
  }

  connect(channel: WebSocketChannel = 'messages'): void {
    const currentState = this.#states[channel]();
    if (currentState === 'connected' || currentState === 'connecting') {
      return;
    }

    const existing = this.#clients.get(channel);
    if (existing) {
      this.#clients.delete(channel);
      void existing.deactivate();
    }

    this.#states[channel].set('connecting');
    if (!this.#reconnectAttempts.has(channel)) {
      this.#reconnectAttempts.set(channel, 0);
    }

    const token = this.auth.token();
    const client = new Client({
      webSocketFactory: () => new SockJS(ENDPOINTS[channel]),
      reconnectDelay: 0,
      debug: (message) => {
        if (typeof ngDevMode !== 'undefined' && ngDevMode) {
          console.log(`[STOMP ${channel}]`, message);
        }
      },
      onConnect: (frame) => {
        if (this.#clients.get(channel) !== client) return;
        console.log(`[WebSocket ${channel}] Connected:`, frame.headers['session'] ?? 'unknown');
        this.#states[channel].set('connected');
        this.#reconnectAttempts.set(channel, 0);
        this.#clearReconnectTimer(channel);
      },
      onDisconnect: () => this.#handleClose(channel, client),
      onWebSocketClose: () => this.#handleClose(channel, client),
      onWebSocketError: (event) => {
        if (this.#clients.get(channel) !== client) return;
        console.error(`[WebSocket ${channel}] Error:`, event);
        this.#states[channel].set('error');
      },
      onStompError: (frame) => {
        if (this.#clients.get(channel) !== client) return;
        console.error(`[WebSocket ${channel}] STOMP error:`, frame.headers['message'], frame.body);
        this.#states[channel].set('error');
        this.#scheduleReconnect(channel, client);
      },
    });

    if (token) {
      client.connectHeaders = { Authorization: `Bearer ${token}` };
    }

    this.#clients.set(channel, client);
    client.activate();
  }

  disconnect(channel: WebSocketChannel = 'messages'): void {
    this.#clearReconnectTimer(channel);
    this.#clearSubscriptions(channel);
    const client = this.#clients.get(channel);
    this.#clients.delete(channel);
    if (client) {
      void client.deactivate();
    }
    this.#states[channel].set('disconnected');
  }

  subscribe<T>(
    destination: string,
    callback: (message: T) => void,
    channel: WebSocketChannel = 'messages',
  ): () => void {
    const client = this.#clients.get(channel);
    if (!client?.connected) {
      console.warn(`[WebSocket ${channel}] Cannot subscribe: not connected`);
      return () => {};
    }

    const subscription = client.subscribe(destination, (message: IMessage) => {
      try {
        callback(JSON.parse(message.body) as T);
      } catch (error) {
        console.error(`[WebSocket ${channel}] Failed to parse message:`, error, message.body);
      }
    });

    const subscriptions = this.#subscriptions.get(channel) ?? new Map<string, StompSubscription>();
    const id = `${destination}:${crypto.randomUUID()}`;
    subscriptions.set(id, subscription);
    this.#subscriptions.set(channel, subscriptions);

    return () => {
      subscription.unsubscribe();
      subscriptions.delete(id);
    };
  }

  send(destination: string, body: object, channel: WebSocketChannel = 'messages'): void {
    const client = this.#clients.get(channel);
    if (!client?.connected) {
      console.warn(`[WebSocket ${channel}] Cannot send: not connected`);
      return;
    }
    client.publish({ destination, body: JSON.stringify(body) });
  }

  getClient(channel: WebSocketChannel = 'messages'): Client | null {
    return this.#clients.get(channel) ?? null;
  }

  #handleClose(channel: WebSocketChannel, client: Client): void {
    if (this.#clients.get(channel) !== client) return;
    this.#states[channel].set('disconnected');
    this.#clearSubscriptions(channel);
    this.#scheduleReconnect(channel, client);
  }

  #scheduleReconnect(channel: WebSocketChannel, client: Client): void {
    if (this.#clients.get(channel) !== client || !this.auth.isAuthenticated()) return;
    if (this.#reconnectTimers.has(channel)) return;

    const attempt = (this.#reconnectAttempts.get(channel) ?? 0) + 1;
    if (attempt > this.#maxReconnectAttempts) {
      this.#states[channel].set('error');
      console.error(`[WebSocket ${channel}] Maximum reconnection attempts reached`);
      return;
    }

    this.#reconnectAttempts.set(channel, attempt);
    this.#clearReconnectTimer(channel);
    const delay = Math.min(this.#baseReconnectDelay * 2 ** (attempt - 1), this.#maxReconnectDelay);
    const timer = setTimeout(() => {
      if (this.#clients.get(channel) !== client || !this.auth.isAuthenticated()) return;
      this.#clients.delete(channel);
      void client.deactivate();
      this.connect(channel);
    }, delay);
    this.#reconnectTimers.set(channel, timer);
  }

  #clearReconnectTimer(channel: WebSocketChannel): void {
    const timer = this.#reconnectTimers.get(channel);
    if (timer) {
      clearTimeout(timer);
      this.#reconnectTimers.delete(channel);
    }
  }

  #clearSubscriptions(channel: WebSocketChannel): void {
    const subscriptions = this.#subscriptions.get(channel);
    if (!subscriptions) return;
    for (const subscription of subscriptions.values()) {
      subscription.unsubscribe();
    }
    subscriptions.clear();
  }
}
