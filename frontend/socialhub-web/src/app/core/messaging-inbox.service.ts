import { inject, Injectable, signal, computed, effect } from '@angular/core';
import { AuthService } from './auth.service';
import { MessagingService } from './messaging.service';
import { ConversationSummary } from './api.models';

/** Shared inbox state with periodic polling for unread counts. */
@Injectable({ providedIn: 'root' })
export class MessagingInboxService {
  private readonly auth = inject(AuthService);
  private readonly messaging = inject(MessagingService);

  readonly conversations = signal<ConversationSummary[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly unreadTotal = computed(() =>
    this.conversations().reduce((sum, c) => sum + (c.unreadCount ?? 0), 0),
  );

  private pollHandle: ReturnType<typeof setInterval> | null = null;
  private readonly POLL_INTERVAL_MS = 15_000;

  constructor() {
    effect(() => {
      if (this.auth.isAuthenticated()) {
        this.startPolling();
      } else {
        this.stopPolling();
        this.conversations.set([]);
        this.error.set(null);
      }
    });
  }

  private startPolling(): void {
    this.refresh();
    if (!this.pollHandle) {
      this.pollHandle = setInterval(() => this.refresh(), this.POLL_INTERVAL_MS);
    }
  }

  private stopPolling(): void {
    if (this.pollHandle) {
      clearInterval(this.pollHandle);
      this.pollHandle = null;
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

  ngOnDestroy(): void {
    this.stopPolling();
  }
}