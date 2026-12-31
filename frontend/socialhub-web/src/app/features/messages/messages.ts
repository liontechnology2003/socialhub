import { CommonModule, DatePipe } from '@angular/common';
import { Component, computed, effect, inject, signal, viewChild } from '@angular/core';
import { ActivatedRoute, Router, RouterLink, RouterOutlet } from '@angular/router';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import { ProfileService } from '../../core/profile.service';
import { SocialGraphService } from '../../core/social-graph.service';
import { MessagingService } from '../../core/messaging.service';
import { MessagingInboxService } from '../../core/messaging-inbox.service';
import { ConversationSummary, ConversationResponse, MessageItem, MessagePageResponse, PublicProfile } from '../../core/api.models';
import { finalize } from 'rxjs';
import { Icon } from '../../shared/icon';
import { getAvatarTone, getInitials, formatRelativeTime } from '../../shared/avatar-utils';

@Component({
  selector: 'app-messages',
  imports: [CommonModule, DatePipe, ReactiveFormsModule, RouterLink, RouterOutlet, Icon],
  templateUrl: './messages.html',
  styleUrl: './messages.scss',
})
export class MessagesPage {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);
  private readonly profileService = inject(ProfileService);
  private readonly social = inject(SocialGraphService);
  private readonly messaging = inject(MessagingService);
  private readonly inbox = inject(MessagingInboxService);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;
  protected readonly formatRelativeTime = formatRelativeTime;

  // State
  protected readonly selectedConversationId = signal<string | null>(null);
  protected readonly messages = signal<MessageItem[]>([]);
  protected readonly loadingMessages = signal(false);
  protected readonly messagesPage = signal(0);
  protected readonly messagesHasMore = signal(false);
  protected readonly activeThreadPollHandle = signal<ReturnType<typeof setInterval> | null>(null);
  protected readonly composeOpen = signal(false);
  protected readonly composeSearch = new FormControl('');
  protected readonly composeUsers = signal<Array<{ userId: string; displayName: string; username: string }>>([]);
  protected readonly composeLoading = signal(false);
  protected readonly composeError = signal<string | null>(null);

  // Computed
  protected readonly conversations = this.inbox.conversations;
  protected readonly unreadTotal = this.inbox.unreadTotal;
  protected readonly loading = this.inbox.loading;
  protected readonly error = this.inbox.error;

  protected readonly selectedConversation = computed(() => {
    const id = this.selectedConversationId();
    return this.conversations().find((c) => c.id === id) ?? null;
  });

  protected readonly otherParticipant = computed(() => {
    const conv = this.selectedConversation();
    if (!conv || !this.auth.currentUser()) return null;
    const myId = this.auth.currentUser()!.id;
    const otherId = conv.participantIds.find((pid) => pid !== myId);
    if (!otherId) return null;
    return this.conversations()
      .flatMap((c) => c.participantIds)
      .find((pid) => pid === otherId);
  });

  protected readonly otherParticipantProfile = signal<PublicProfile | null>(null);
  protected readonly otherParticipantLoading = signal(false);

  constructor() {
    // Handle deep link to conversation
    this.route.paramMap.subscribe((params) => {
      const convId = params.get('conversationId');
      if (convId) {
        this.selectConversation(convId);
      }
    });
  }

  ngOnDestroy(): void {
    this.stopThreadPolling();
  }

  // Inbox actions
  protected selectConversation(conversationId: string): void {
    this.selectedConversationId.set(conversationId);
    this.messages.set([]);
    this.messagesPage.set(0);
    this.loadMessages(conversationId, 0, true);
    this.startThreadPolling(conversationId);
    // Update URL without navigation
    this.router.navigate([], { relativeTo: this.route, queryParams: { conv: conversationId }, queryParamsHandling: 'merge' });
    // Fetch other participant's profile for display name
    const conv = this.conversations().find((c) => c.id === conversationId);
    if (conv && this.auth.currentUser()) {
      const myId = this.auth.currentUser()!.id;
      const otherId = conv.participantIds.find((pid) => pid !== myId);
      if (otherId) {
        this.otherParticipantLoading.set(true);
        this.profileService.getPublicProfile(otherId).subscribe({
          next: (profile) => {
            this.otherParticipantProfile.set(profile);
            this.otherParticipantLoading.set(false);
          },
          error: () => {
            this.otherParticipantProfile.set(null);
            this.otherParticipantLoading.set(false);
          },
        });
      }
    }
  }

  protected closeThread(): void {
    this.selectedConversationId.set(null);
    this.stopThreadPolling();
    this.router.navigate([], { relativeTo: this.route, queryParams: { conv: null }, queryParamsHandling: 'merge' });
  }

  // Message loading
  protected loadMessages(conversationId: string, page: number, reset = false): void {
    this.loadingMessages.set(true);
    this.messaging.listMessages(conversationId, page, 50).pipe(
      finalize(() => this.loadingMessages.set(false)),
    ).subscribe({
      next: (res: MessagePageResponse) => {
        const newMessages = [...res.messages].reverse(); // API returns newest first; we want oldest first
        this.messages.update((current) => (reset ? newMessages : [...newMessages, ...current]));
        this.messagesPage.set(page);
        this.messagesHasMore.set(page < res.totalPages - 1);
        // Mark read when opening thread
        if (page === 0 && res.messages.length > 0) {
          const latestMsg = res.messages[0];
          this.messaging.markRead(conversationId, latestMsg.id).subscribe();
          // Update local unread count
          this.inbox.conversations.update((list) =>
            list.map((c) => (c.id === conversationId ? { ...c, unreadCount: 0 } : c)),
          );
        }
      },
    });
  }

  protected loadMoreMessages(): void {
    if (this.loadingMessages() || !this.messagesHasMore()) return;
    const nextPage = this.messagesPage() + 1;
    const convId = this.selectedConversationId();
    if (convId) this.loadMessages(convId, nextPage, false);
  }

  // Real-time polling for new messages in active thread
  private startThreadPolling(conversationId: string): void {
    this.stopThreadPolling();
    const handle = setInterval(() => {
      const lastMsg = this.messages()[this.messages().length - 1];
      if (lastMsg) {
        this.messaging.getMessagesSince(conversationId, lastMsg.createdAt).subscribe({
          next: (newMessages) => {
            if (newMessages.length > 0) {
              this.messages.update((current) => [...current, ...newMessages]);
              const latest = newMessages[newMessages.length - 1];
              this.messaging.markRead(conversationId, latest.id).subscribe();
              // Update inbox unread count
              this.inbox.conversations.update((list) =>
                list.map((c) => (c.id === conversationId ? { ...c, unreadCount: 0 } : c)),
              );
            }
          },
        });
      }
    }, 4000);
    this.activeThreadPollHandle.set(handle);
  }

  private stopThreadPolling(): void {
    const handle = this.activeThreadPollHandle();
    if (handle) {
      clearInterval(handle);
      this.activeThreadPollHandle.set(null);
    }
  }

  // Send message
  protected sendMessage(content: string): void {
    const convId = this.selectedConversationId();
    if (!convId || !content.trim()) return;
    const optimisticId = `temp-${Date.now()}`;
    const now = new Date().toISOString();
    const optimisticMsg: MessageItem = {
      id: optimisticId,
      conversationId: convId,
      senderId: this.auth.currentUser()!.id,
      content: content.trim(),
      messageType: 'TEXT',
      createdAt: now,
      editedAt: null,
    };
    this.messages.update((current) => [...current, optimisticMsg]);
    this.messaging.sendMessage(convId, { content: content.trim() }).subscribe({
      next: (serverMsg) => {
        this.messages.update((current) =>
          current.map((m) => (m.id === optimisticId ? serverMsg : m)),
        );
        // Update conversation list with new last message
        this.inbox.upsertConversation({
          ...this.selectedConversation()!,
          updatedAt: serverMsg.createdAt,
          lastMessage: { id: serverMsg.id, senderId: serverMsg.senderId, content: serverMsg.content, createdAt: serverMsg.createdAt },
          unreadCount: 0,
        });
      },
      error: () => {
        this.messages.update((current) => current.filter((m) => m.id !== optimisticId));
      },
    });
  }

  // Compose new DM
  protected openCompose(): void {
    this.composeOpen.set(true);
    this.searchUsers('');
  }

  protected closeCompose(): void {
    this.composeOpen.set(false);
    this.composeSearch.setValue('');
    this.composeUsers.set([]);
    this.composeError.set(null);
  }

  protected searchUsers(query: string): void {
    if (!query.trim()) {
      this.loadFriends();
      return;
    }
    this.composeLoading.set(true);
    this.composeError.set(null);
    this.auth.resolveUsernameToUuid(query.trim()).subscribe({
      next: (userId) => {
        this.profileService.getPublicProfile(userId).subscribe({
          next: (profile) => {
            this.composeUsers.set([{ userId, displayName: profile.displayName, username: profile.displayName }]);
            this.composeLoading.set(false);
          },
          error: () => {
            this.composeUsers.set([{ userId, displayName: userId, username: userId }]);
            this.composeLoading.set(false);
          },
        });
      },
      error: () => {
        this.loadFriends();
        this.composeLoading.set(false);
      },
    });
  }

  private loadFriends(): void {
    this.social.listFriends().subscribe({
      next: (res) => {
        this.composeUsers.set(
          res.items.map((f) => ({ userId: f.userId, displayName: f.userId, username: f.userId })),
        );
        // Enrich with display names
        res.items.forEach((f) => {
          this.profileService.getPublicProfile(f.userId).subscribe({
            next: (p) => {
              this.composeUsers.update((list) =>
                list.map((u) => (u.userId === f.userId ? { ...u, displayName: p.displayName, username: p.displayName } : u)),
              );
            },
          });
        });
      },
      error: () => this.composeUsers.set([]),
    });
  }

  protected startConversation(userId: string): void {
    this.messaging.createConversation({ otherUserId: userId }).subscribe({
      next: (conv) => {
        this.closeCompose();
        this.selectConversation(conv.id);
      },
      error: () => {
        this.composeError.set('Could not start conversation. Please try again.');
      },
    });
  }

  // Message grouping helpers
  protected isSameSender(i: number): boolean {
    if (i === 0) return false;
    return this.messages()[i]?.senderId === this.messages()[i - 1]?.senderId;
  }

  protected isNewDay(i: number): boolean {
    if (i === 0) return true;
    const prev = new Date(this.messages()[i - 1].createdAt);
    const curr = new Date(this.messages()[i].createdAt);
    return prev.toDateString() !== curr.toDateString();
  }

  protected onKeydownEnter(event: Event, composer: HTMLTextAreaElement): void {
    const kb = event as KeyboardEvent;
    if (!kb.shiftKey && composer.value.trim()) {
      kb.preventDefault();
      this.onSubmitMessage(composer);
    }
  }

  protected onSubmitMessage(composer: HTMLTextAreaElement): void {
    const content = composer.value.trim();
    if (content) {
      this.sendMessage(content);
      composer.value = '';
    }
  }

  protected formatTime(iso: string): string {
    const date = new Date(iso);
    return date.toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit' });
  }

  protected formatDay(iso: string): string {
    const date = new Date(iso);
    const today = new Date();
    const yesterday = new Date(today);
    yesterday.setDate(yesterday.getDate() - 1);

    if (date.toDateString() === today.toDateString()) return 'Today';
    if (date.toDateString() === yesterday.toDateString()) return 'Yesterday';
    return date.toLocaleDateString(undefined, { weekday: 'long', month: 'short', day: 'numeric' });
  }

  protected otherParticipantName(conv: ConversationSummary): string {
    const profile = this.otherParticipantProfile();
    if (profile) return profile.displayName;
    const otherId = this.otherParticipant();
    return otherId ?? 'Unknown';
  }

  protected otherParticipantId(conv: ConversationSummary): string {
    const myId = this.auth.currentUser()?.id;
    if (!myId) return '';
    return conv.participantIds.find((pid) => pid !== myId) ?? '';
  }
}