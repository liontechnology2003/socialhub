import { inject, Injectable, signal, computed, effect } from '@angular/core';
import { AuthService } from './auth.service';
import { MessagingService } from './messaging.service';
import { WebSocketService } from './websocket.service';
import { ConversationSummary, WebSocketMessage } from './api.models';

/** Shared inbox state with WebSocket real-time updates. */
@Injectable({ providedIn: 'root' })
export class MessagingInboxService {
  private readonly auth = inject(AuthService);
  private readonly messaging = inject(MessagingService);
  private readonly ws = inject(WebSocketService);

  readonly conversations = signal<ConversationSummary[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly wsConnected = this.ws.isConnected;

  readonly unreadTotal = computed(() =>
    this.conversations().reduce((sum, c) => sum + (c.unreadCount ?? 0), 0),
  );

  constructor() {
    // Subscribe to WebSocket events when connected; refresh on reconnect.
    effect(() => {
      if (!this.ws.isConnected()) {
        this.wsUnsubscribe?.();
        this.wsUnsubscribe = null;
        this.wasConnected = false;
      } else {
        if (!this.wsUnsubscribe) {
          this.wsUnsubscribe = this.ws.subscribe<WebSocketMessage>(
            '/user/queue/messages',
            (message) => this.handleNewMessage(message),
          );
        }
        if (!this.wasConnected) {
          this.wasConnected = true;
          if (this.auth.isAuthenticated()) {
            this.refresh();
          }
        }
      }
    });

    // Load conversations when authenticated
    effect(() => {
      if (this.auth.isAuthenticated()) {
        this.refresh();
      } else {
        this.conversations.set([]);
        this.error.set(null);
      }
    }, { allowSignalWrites: true });
  }

  private wsUnsubscribe: (() => void) | null = null;
  private activeConversationId: string | null = null;
  private wasConnected = false;

  private handleNewMessage(msg: WebSocketMessage): void {
    const isOwnMessage = msg.senderId === this.auth.currentUser()?.id;
    let found = false;
    // Update the conversation's last message and unread count
    this.conversations.update((list) => {
      const idx = list.findIndex((c) => c.id === msg.conversationId);
      if (idx >= 0) {
        found = true;
        const updated = [...list];
        updated[idx] = {
          ...updated[idx],
          lastMessage: {
            id: msg.id,
            senderId: msg.senderId,
            content: msg.content ?? null,
            messageType: msg.type,
            createdAt: msg.createdAt,
          },
          unreadCount:
            (updated[idx].unreadCount ?? 0) +
            (isOwnMessage || this.activeConversationId === msg.conversationId ? 0 : 1),
          updatedAt: msg.createdAt,
        };
        // Re-sort: most recent activity first
        updated.sort((a, b) => new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime());
        return updated;
      }
      return list;
    });
    if (!found && this.auth.isAuthenticated()) {
      this.refresh();
    }
  }

  refresh(): void {
    this.loading.set(true);
    this.error.set(null);
    this.messaging.listConversations().subscribe({
      next: (list) => {
        this.conversations.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(err?.message ?? 'Failed to load conversations');
        this.loading.set(false);
      },
    });
  }

  setActiveConversation(conversationId: string | null): void {
    this.activeConversationId = conversationId;
  }

  /** Update a single conversation locally after sending/receiving a message. */
  upsertConversation(conversation: ConversationSummary): void {
    this.conversations.update((list) => {
      const idx = list.findIndex((c) => c.id === conversation.id);
      if (idx >= 0) {
        const updated = [...list];
        updated[idx] = conversation;
        // Re-sort: most recent activity first
        updated.sort((a, b) => new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime());
        return updated;
      }
      return [conversation, ...list].sort(
        (a, b) => new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime(),
      );
    });
  }

  /** Remove a conversation locally (e.g., after delete — not implemented in v1). */
  removeConversation(conversationId: string): void {
    this.conversations.update((list) => list.filter((c) => c.id !== conversationId));
  }
}
