import { Component, ElementRef, computed, effect, inject, signal, viewChild } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, debounceTime, finalize, map, of, switchMap } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { MediaService } from '../../core/media.service';
import { ProfileService } from '../../core/profile.service';
import { SocialGraphService } from '../../core/social-graph.service';
import { MessagingService } from '../../core/messaging.service';
import { MessagingInboxService } from '../../core/messaging-inbox.service';
import {
  ConversationSummary,
  MessageAck,
  MessageCursorResponse,
  MessageItem,
  MediaAsset,
  PublicProfile,
  ReadReceipt,
  SendMessageRequest,
  SendMessageWsRequest,
  TypingIndicator,
  WebSocketMessage,
} from '../../core/api.models';
import { Icon } from '../../shared/icon';
import { getAvatarTone, getInitials, formatRelativeTime } from '../../shared/avatar-utils';

const MAX_MESSAGE_LENGTH = 2000;
const MAX_ATTACHMENT_BYTES = 50 * 1024 * 1024;

function formatRecordingTime(seconds: number): string {
  const safe = Math.max(0, Math.floor(seconds));
  const mins = Math.floor(safe / 60);
  const secs = safe % 60;
  return `${mins}:${secs.toString().padStart(2, '0')}`;
}

interface ChatMessage extends MessageItem {
  pending?: boolean;
  failed?: boolean;
  mediaId: string | null;
  durationSeconds?: number | null;
}

interface ComposeUser {
  userId: string;
  displayName: string;
  username: string;
}

interface LightboxMedia {
  url: string;
  mimeType: string | null;
  caption: string | null;
}

@Component({
  selector: 'app-messages',
  imports: [ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './messages.html',
  styleUrl: './messages.scss',
})
export class MessagesPage {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);
  private readonly mediaService = inject(MediaService);
  private readonly profileService = inject(ProfileService);
  private readonly social = inject(SocialGraphService);
  private readonly messaging = inject(MessagingService);
  protected readonly inbox = inject(MessagingInboxService);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;
  protected readonly formatRelativeTime = formatRelativeTime;
  protected readonly formatRecordingTime = formatRecordingTime;
  protected readonly maxMessageLength = MAX_MESSAGE_LENGTH;

  // Template refs
  private readonly messagesScroller = viewChild<ElementRef<HTMLDivElement>>('messagesScroller');
  private readonly messagesEnd = viewChild<ElementRef<HTMLDivElement>>('messagesEnd');
  private readonly composeSearchInput = viewChild<ElementRef<HTMLInputElement>>('composeSearchInput');
  private readonly fileInput = viewChild<ElementRef<HTMLInputElement>>('fileInput');

  // Inbox state
  protected readonly conversations = this.inbox.conversations;
  protected readonly unreadTotal = this.inbox.unreadTotal;
  protected readonly loading = this.inbox.loading;
  protected readonly error = this.inbox.error;
  protected readonly wsConnected = this.messaging.wsConnected;
  protected readonly inboxQuery = signal('');
  protected readonly selectedConversationId = signal<string | null>(null);

  // Per-participant profile cache & resolved media cache
  private readonly profiles = signal<Record<string, PublicProfile>>({});
  private readonly requestedProfiles = new Set<string>();
  protected readonly mediaAssets = signal<Record<string, MediaAsset>>({});
  protected readonly failedMedia = signal<Record<string, boolean>>({});
  private readonly requestedMedia = new Set<string>();

  // Thread state
  protected readonly messages = signal<ChatMessage[]>([]);
  protected readonly loadingMessages = signal(false);
  protected readonly messagesError = signal<string | null>(null);
  protected readonly nextCursor = signal<string | null>(null);
  protected readonly messagesHasMore = signal(false);
  protected readonly peerTyping = signal(false);
  protected readonly showJumpToLatest = signal(false);
  protected readonly unreadWhileScrolledUp = signal(0);
  private readonly peerReadAt = signal<string | null>(null);
  protected readonly seenMessageId = computed(() => {
    const readAt = this.peerReadAt();
    const conv = this.selectedConversation();
    const myId = this.auth.currentUser()?.id;
    if (!readAt || !conv || conv.type !== 'DIRECT' || !myId) return null;
    const readTime = new Date(readAt).getTime();
    const list = this.messages();
    for (let i = list.length - 1; i >= 0; i--) {
      const msg = list[i];
      if (
        msg.senderId === myId &&
        !msg.pending &&
        !msg.failed &&
        new Date(msg.createdAt).getTime() <= readTime
      ) {
        return msg.id;
      }
    }
    return null;
  });
  protected readonly announcement = signal('');

  // Presence state
  protected readonly peerOnline = signal<boolean | null>(null);
  protected readonly peerLastSeenAt = signal<string | null>(null);
  private presencePollHandle: ReturnType<typeof setInterval> | null = null;

  private pollHandle: ReturnType<typeof setInterval> | null = null;
  private pollConversationId: string | null = null;
  private stickToBottom = true;
  private suppressAutoScroll = false;
  private wsWasConnected = false;
  private typingActive = false;
  private typingIdleTimer: ReturnType<typeof setTimeout> | null = null;
  private typingHideTimer: ReturnType<typeof setTimeout> | null = null;

  // Compose modal state
  protected readonly composeOpen = signal(false);
  protected readonly composeSearch = new FormControl('');
  protected readonly composeQuery = signal('');
  protected readonly friends = signal<string[]>([]);
  private friendsLoaded = false;
  private friendsLoading = false;
  protected readonly usernameMatch = signal<ComposeUser | null>(null);
  protected readonly composeLoading = signal(false);
  protected readonly composeCreating = signal(false);
  protected readonly composeError = signal<string | null>(null);
  private lastFocusedElement: HTMLElement | null = null;

  // Composer / attachment / audio state
  protected readonly composerLength = signal(0);
  protected readonly attaching = signal(false);
  protected readonly attachmentKind = signal<'MEDIA' | 'AUDIO' | null>(null);
  protected readonly attachmentPreview = signal<MediaAsset | null>(null);
  protected readonly attachmentError = signal<string | null>(null);
  private pendingMedia: MediaAsset | null = null;

  protected readonly recording = signal(false);
  protected readonly recordingTime = signal(0);
  protected readonly audioPreview = signal<string | null>(null);
  private mediaRecorder: MediaRecorder | null = null;
  private audioChunks: Blob[] = [];
  private recordingTimer: ReturnType<typeof setInterval> | null = null;
  private recordingCancelled = false;

  // Media lightbox state
  protected readonly lightboxMedia = signal<LightboxMedia | null>(null);

  // Computed views
  protected readonly selectedConversation = computed(() => {
    const id = this.selectedConversationId();
    return this.conversations().find((c) => c.id === id) ?? null;
  });

  protected readonly filteredConversations = computed(() => {
    const query = this.inboxQuery().trim().toLowerCase();
    const list = this.conversations();
    if (!query) return list;
    return list.filter((conv) => {
      const name = this.conversationName(conv).toLowerCase();
      const preview = this.lastMessagePreviewText(conv).toLowerCase();
      return name.includes(query) || preview.includes(query);
    });
  });

  protected readonly composeList = computed<ComposeUser[]>(() => {
    const query = this.composeQuery().trim().toLowerCase();
    const friends = this.friends();
    if (!query) {
      return friends.map((id) => ({ userId: id, displayName: this.profileName(id), username: '' }));
    }
    const local = friends.filter((id) => this.profileName(id).toLowerCase().includes(query));
    if (local.length > 0) {
      return local.map((id) => ({ userId: id, displayName: this.profileName(id), username: '' }));
    }
    const match = this.usernameMatch();
    return match ? [match] : [];
  });

  /** Formats the peer's presence for the thread header. */
  protected readonly peerPresence = computed(() => {
    const conv = this.selectedConversation();
    if (!conv || conv.type !== 'DIRECT') return '';
    const otherId = this.otherParticipantId(conv);
    if (!otherId) return '';
    const profile = this.profiles()[otherId];
    if (!profile) return '';

    if (profile.online === null && profile.lastSeenAt === null) {
      return 'Direct message';
    }
    if (profile.online === true) {
      return 'Online now';
    }
    if (profile.lastSeenAt) {
      return `Last seen ${formatRelativeTime(profile.lastSeenAt)}`;
    }
    return 'Direct message';
  });

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      const id = params.get('conversationId');
      if (id) {
        if (this.selectedConversationId() !== id) {
          this.activateConversation(id);
        }
      } else if (this.selectedConversationId()) {
        this.deactivateConversation();
      }
    });

    effect((onCleanup) => {
      const conversationId = this.selectedConversationId();
      const connected = this.messaging.wsConnected();
      if (!conversationId || !connected) return;

      const unsubscribeMessages = this.messaging.subscribeToMessages((message) => {
        if (message.conversationId === conversationId) {
          this.handleWebSocketMessage(message);
        }
      });
      const unsubscribeAcks = this.messaging.subscribeToAcks((ack) =>
        this.handleMessageAck(ack),
      );
      const unsubscribeTyping = this.messaging.subscribeToTyping(conversationId, (indicator) =>
        this.handleTypingIndicator(indicator),
      );
      const unsubscribeRead = this.messaging.subscribeToReadReceipts(conversationId, (receipt) =>
        this.handleReadReceipt(receipt),
      );
      this.messaging.joinConversation(conversationId);
      onCleanup(() => {
        unsubscribeMessages();
        unsubscribeAcks();
        unsubscribeTyping();
        unsubscribeRead();
      });
    });

    effect(() => {
      const connected = this.messaging.wsConnected();
      const conversationId = this.selectedConversationId();
      if (connected) {
        this.stopThreadPolling();
        if (!this.wsWasConnected) {
          this.wsWasConnected = true;
          if (this.auth.isAuthenticated()) {
            this.inbox.refresh();
            if (conversationId) {
              this.loadMessages(conversationId, true);
            }
          }
        }
      } else {
        this.wsWasConnected = false;
        if (conversationId) {
          this.startThreadPolling(conversationId);
        } else {
          this.stopThreadPolling();
        }
      }
    });

    effect(() => {
      const myId = this.auth.currentUser()?.id;
      if (!myId) return;
      for (const conv of this.conversations()) {
        for (const participantId of conv.participantIds) {
          if (participantId !== myId) this.ensureProfile(participantId);
        }
      }
      for (const friendId of this.friends()) {
        this.ensureProfile(friendId);
      }
    });

    this.composeSearch
      .valueChanges.pipe(debounceTime(300), takeUntilDestroyed())
      .subscribe((value) => {
        this.composeQuery.set(value ?? '');
        this.lookupUsername(value ?? '');
      });

    effect(() => {
      const list = this.messages();
      const loading = this.loadingMessages();
      const end = this.messagesEnd();
      if (loading || !end || list.length === 0) return;
      if (this.suppressAutoScroll) {
        this.suppressAutoScroll = false;
        return;
      }
      if (this.stickToBottom) {
        setTimeout(() => this.scrollToBottom(), 0);
      }
    });

    effect(() => {
      if (this.composeOpen()) {
        setTimeout(() => this.composeSearchInput()?.nativeElement.focus(), 0);
      }
    });
  }

  ngOnDestroy(): void {
    this.stopThreadPolling();
    this.stopPresencePolling();
    this.stopTyping();
    this.clearTypingTimers();
    this.cancelRecording();
    this.revokeAudioPreview();
    this.inbox.setActiveConversation(null);
  }

  // --- Profiles & Media resolution -------------------------------------------

  private ensureProfile(userId: string): void {
    if (!userId || this.requestedProfiles.has(userId) || this.profiles()[userId]) return;
    this.requestedProfiles.add(userId);
    this.profileService.getPublicProfile(userId).subscribe({
      next: (profile) => {
        this.profiles.update((map) => ({ ...map, [userId]: profile }));
        if (profile.avatarMediaId) {
          this.ensureMedia(profile.avatarMediaId);
        }
      },
      error: () => {
        this.requestedProfiles.delete(userId);
      },
    });
  }

  private ensureMediaForMessages(list: MessageItem[]): void {
    for (const msg of list) {
      if (msg.mediaId) {
        this.ensureMedia(msg.mediaId);
      }
    }
  }

  private ensureMedia(mediaId: string): void {
    if (!mediaId || this.requestedMedia.has(mediaId) || this.mediaAssets()[mediaId]) return;
    this.requestedMedia.add(mediaId);
    this.mediaService.getMedia(mediaId).subscribe({
      next: (asset) => {
        this.mediaAssets.update((map) => ({ ...map, [mediaId]: asset }));
        this.failedMedia.update((map) => {
          if (!map[mediaId]) return map;
          const copy = { ...map };
          delete copy[mediaId];
          return copy;
        });
      },
      error: () => {
        this.failedMedia.update((map) => ({ ...map, [mediaId]: true }));
      },
    });
  }

  protected profileName(userId: string): string {
    const profile = this.profiles()[userId];
    return profile?.displayName?.trim() || 'User';
  }

  protected profileAvatarUrl(userId: string): string | null {
    const avatarId = this.profiles()[userId]?.avatarMediaId;
    if (!avatarId) return null;
    return this.mediaAssets()[avatarId]?.url ?? null;
  }

  protected conversationName(conv: ConversationSummary): string {
    if (conv.type === 'GROUP') {
      return conv.title || 'Group conversation';
    }
    const otherId = this.otherParticipantId(conv);
    if (!otherId) return conv.title || 'Conversation';
    const profile = this.profiles()[otherId];
    if (profile?.displayName?.trim()) return profile.displayName;
    return 'User';
  }

  protected otherParticipantId(conv: ConversationSummary): string {
    const myId = this.auth.currentUser()?.id;
    if (!myId) return '';
    return conv.participantIds.find((pid) => pid !== myId) ?? '';
  }

  protected getPeerOnline(conv: ConversationSummary): boolean {
    if (conv.type !== 'DIRECT') return false;
    const otherId = this.otherParticipantId(conv);
    if (!otherId) return false;
    const profile = this.profiles()[otherId];
    return profile?.online === true;
  }

  protected getPeerLastSeen(conv: ConversationSummary): string | null {
    if (conv.type !== 'DIRECT') return null;
    const otherId = this.otherParticipantId(conv);
    if (!otherId) return null;
    const profile = this.profiles()[otherId];
    if (profile?.online === true) return null;
    if (profile?.online === null && profile?.lastSeenAt === null) return null;
    return profile?.lastSeenAt ?? null;
  }

  protected lastMessagePreviewText(conv: ConversationSummary): string {
    const last = conv.lastMessage;
    if (!last) return '';
    if (last.content && last.content.trim()) return last.content;
    if (last.messageType === 'AUDIO') return 'Voice message';
    if (last.messageType === 'MEDIA') return 'Sent an attachment';
    return '';
  }

  // --- Routing / conversation lifecycle --------------------------------------

  protected openConversation(conversationId: string): void {
    if (this.selectedConversationId() === conversationId) return;
    void this.router.navigate(['/messages', conversationId]);
  }

  private activateConversation(conversationId: string): void {
    this.stopTyping();
    this.stopThreadPolling();
    this.stopPresencePolling();
    this.cancelRecording();
    this.clearAttachment();
    this.removeAudioPreview();
    this.inbox.setActiveConversation(conversationId);
    this.selectedConversationId.set(conversationId);
    this.messages.set([]);
    this.messagesError.set(null);
    this.nextCursor.set(null);
    this.messagesHasMore.set(false);
    this.peerTyping.set(false);
    this.peerReadAt.set(null);
    this.peerOnline.set(null);
    this.peerLastSeenAt.set(null);
    this.showJumpToLatest.set(false);
    this.unreadWhileScrolledUp.set(0);
    this.composerLength.set(0);
    this.clearTypingTimers();
    this.stickToBottom = true;
    this.suppressAutoScroll = false;
    this.announcement.set('');
    this.loadMessages(conversationId, true);
    this.refreshPeerPresence(conversationId);
    this.startPresencePolling(conversationId);
  }

  private deactivateConversation(): void {
    this.stopTyping();
    this.stopThreadPolling();
    this.stopPresencePolling();
    this.cancelRecording();
    this.clearAttachment();
    this.removeAudioPreview();
    this.inbox.setActiveConversation(null);
    this.selectedConversationId.set(null);
    this.messages.set([]);
    this.messagesError.set(null);
    this.nextCursor.set(null);
    this.messagesHasMore.set(false);
    this.peerTyping.set(false);
    this.peerReadAt.set(null);
    this.peerOnline.set(null);
    this.peerLastSeenAt.set(null);
    this.showJumpToLatest.set(false);
    this.unreadWhileScrolledUp.set(0);
    this.composerLength.set(0);
    this.clearTypingTimers();
  }

  private refreshPeerPresence(conversationId: string): void {
    const conv = this.conversations().find((c) => c.id === conversationId);
    if (!conv) return;
    const otherId = this.otherParticipantId(conv);
    if (!otherId) return;
    this.profileService.getPublicProfile(otherId).subscribe({
      next: (profile) => {
        this.profiles.update((map) => ({ ...map, [otherId]: profile }));
        this.peerOnline.set(profile.online ?? null);
        this.peerLastSeenAt.set(profile.lastSeenAt ?? null);
      },
      error: () => {},
    });
  }

  private startPresencePolling(conversationId: string): void {
    if (this.presencePollHandle) return;
    this.presencePollHandle = setInterval(() => {
      this.refreshPeerPresence(conversationId);
    }, 30000);
  }

  private stopPresencePolling(): void {
    if (this.presencePollHandle) {
      clearInterval(this.presencePollHandle);
      this.presencePollHandle = null;
    }
  }

  protected closeThread(): void {
    void this.router.navigate(['/messages']);
  }

  // --- Message loading -------------------------------------------------------

  protected loadMessages(conversationId: string, reset = true): void {
    const before = reset ? null : this.nextCursor();
    if (!reset && !before) return;
    this.loadingMessages.set(true);
    this.messagesError.set(null);
    const scroller = !reset ? this.messagesScroller()?.nativeElement : null;
    const previousHeight = scroller?.scrollHeight ?? 0;
    const previousTop = scroller?.scrollTop ?? 0;

    this.messaging
      .listMessagesCursor(conversationId, before, 50)
      .pipe(finalize(() => this.loadingMessages.set(false)))
      .subscribe({
        next: (res: MessageCursorResponse) => {
          if (this.selectedConversationId() !== conversationId) return;
          const batch = [...res.items].reverse() as ChatMessage[];
          this.ensureMediaForMessages(batch);
          this.messages.update((current) => (reset ? batch : [...batch, ...current]));
          this.nextCursor.set(res.nextCursor);
          this.messagesHasMore.set(!!res.nextCursor);

          if (!reset && scroller) {
            this.suppressAutoScroll = true;
            requestAnimationFrame(() => {
              const el = this.messagesScroller()?.nativeElement;
              if (el) {
                el.scrollTop = previousTop + (el.scrollHeight - previousHeight);
              }
              this.suppressAutoScroll = false;
            });
          }

          if (reset) {
            this.stickToBottom = true;
            this.showJumpToLatest.set(false);
            this.unreadWhileScrolledUp.set(0);
            this.peerReadAt.set(null);
          }

          if (reset && res.items.length > 0) {
            this.markRead(conversationId, res.items[0].id);
          }
        },
        error: () => {
          if (this.selectedConversationId() === conversationId) {
            this.messagesError.set('Could not load messages.');
          }
        },
      });
  }

  protected reloadMessages(): void {
    const id = this.selectedConversationId();
    if (id) this.loadMessages(id, true);
  }

  protected loadMoreMessages(): void {
    if (this.loadingMessages() || !this.messagesHasMore()) return;
    const convId = this.selectedConversationId();
    if (convId) this.loadMessages(convId, false);
  }

  protected onMessagesScroll(event: Event): void {
    const el = event.target as HTMLElement;
    const distance = el.scrollHeight - el.scrollTop - el.clientHeight;
    this.stickToBottom = distance < 80;
    if (this.stickToBottom) {
      this.showJumpToLatest.set(false);
      this.unreadWhileScrolledUp.set(0);
    } else if (distance > 280) {
      this.showJumpToLatest.set(true);
    }
  }

  protected jumpToLatest(): void {
    this.stickToBottom = true;
    this.showJumpToLatest.set(false);
    this.unreadWhileScrolledUp.set(0);
    this.scrollToBottom();
  }

  private scrollToBottom(): void {
    const el = this.messagesScroller()?.nativeElement;
    if (el) {
      el.scrollTop = el.scrollHeight;
    }
  }

  private markRead(conversationId: string, messageId: string): void {
    this.messaging.markRead(conversationId, messageId).subscribe({ error: () => {} });
    this.inbox.conversations.update((list) =>
      list.map((conv) => (conv.id === conversationId ? { ...conv, unreadCount: 0 } : conv)),
    );
  }

  // --- Thread polling --------------------------------------------------------

  private startThreadPolling(conversationId: string): void {
    if (this.messaging.wsConnected()) return;
    if (this.pollHandle && this.pollConversationId === conversationId) return;
    this.stopThreadPolling();
    this.pollConversationId = conversationId;
    this.pollHandle = setInterval(() => this.pollThread(conversationId), 15000);
  }

  private stopThreadPolling(): void {
    if (this.pollHandle) {
      clearInterval(this.pollHandle);
      this.pollHandle = null;
    }
    this.pollConversationId = null;
  }

  private pollThread(conversationId: string): void {
    if (this.selectedConversationId() !== conversationId) return;
    if (this.messaging.wsConnected()) return;
    const current = this.messages();
    const lastReal = [...current].reverse().find((m) => !m.pending && !m.failed);

    if (!lastReal) {
      this.messaging.listMessages(conversationId, 0, 50).subscribe({
        next: (res) => {
          if (this.selectedConversationId() !== conversationId || res.messages.length === 0) return;
          if (this.messages().some((m) => !m.pending && !m.failed)) return;
          const batch = [...res.messages].reverse() as ChatMessage[];
          this.ensureMediaForMessages(batch);
          this.messages.update((existing) => [
            ...batch,
            ...existing.filter((m) => m.pending || m.failed),
          ]);
          this.stickToBottom = true;
          this.markRead(conversationId, res.messages[0].id);
          this.updateInboxPreview(conversationId, res.messages[0]);
        },
        error: () => {},
      });
      return;
    }

    this.messaging.getMessagesSince(conversationId, lastReal.createdAt).subscribe({
      next: (incoming) => {
        if (this.selectedConversationId() !== conversationId || incoming.length === 0) return;
        const known = new Set(this.messages().map((m) => m.id));
        const fresh = incoming.filter((m) => !known.has(m.id));
        if (fresh.length === 0) return;
        this.ensureMediaForMessages(fresh);
        this.messages.update((list) => [...list, ...fresh]);
        const latest = fresh[fresh.length - 1];
        this.markRead(conversationId, latest.id);
        this.updateInboxPreview(conversationId, latest);
        if (!this.stickToBottom) {
          this.showJumpToLatest.set(true);
          this.unreadWhileScrolledUp.update((count) => count + fresh.length);
        }
        if (latest.senderId !== this.auth.currentUser()?.id) {
          const conv = this.selectedConversation();
          this.announcement.set(
            `New message from ${conv ? this.conversationName(conv) : 'someone'}`,
          );
        }
      },
      error: () => {},
    });
  }

  private updateInboxPreview(conversationId: string, message: MessageItem): void {
    const conv = this.conversations().find((c) => c.id === conversationId);
    if (!conv) return;
    this.inbox.upsertConversation({
      ...conv,
      updatedAt: message.createdAt,
      lastMessage: {
        id: message.id,
        senderId: message.senderId,
        content: message.content ?? null,
        messageType: message.messageType,
        createdAt: message.createdAt,
      },
      unreadCount: 0,
    });
  }

  private handleWebSocketMessage(message: WebSocketMessage): void {
    if (message.conversationId !== this.selectedConversationId()) return;

    const incoming: ChatMessage = {
      id: message.id,
      conversationId: message.conversationId,
      senderId: message.senderId,
      content: message.content,
      messageType: message.type as MessageItem['messageType'],
      mediaId: message.mediaId ?? null,
      durationSeconds: message.durationSeconds ?? null,
      createdAt: message.createdAt,
      editedAt: null,
    };
    if (incoming.mediaId) {
      this.ensureMedia(incoming.mediaId);
    }

    let added = false;
    this.messages.update((current) => {
      if (current.some((item) => item.id === incoming.id)) return current;
      const pendingIndex = current.findIndex(
        (item) =>
          item.pending &&
          item.senderId === incoming.senderId &&
          (incoming.mediaId
            ? item.mediaId === incoming.mediaId
            : !item.mediaId && item.content === incoming.content),
      );
      if (pendingIndex >= 0) {
        const updated = [...current];
        updated[pendingIndex] = incoming;
        return updated;
      }
      added = true;
      return [...current, incoming];
    });

    this.updateInboxPreview(message.conversationId, incoming);
    if (added && !this.stickToBottom) {
      this.showJumpToLatest.set(true);
      this.unreadWhileScrolledUp.update((count) => count + 1);
    }
    if (message.senderId !== this.auth.currentUser()?.id) {
      this.peerTyping.set(false);
      this.markRead(message.conversationId, message.id);
      const conversation = this.selectedConversation();
      this.announcement.set(
        `New message from ${conversation ? this.conversationName(conversation) : 'someone'}`,
      );
    }
  }

  private handleMessageAck(ack: MessageAck): void {
    if (!ack.tempId) return;
    if (ack.status === 'ERROR') {
      this.messages.update((list) =>
        list.map((m) => (m.id === ack.tempId ? { ...m, pending: false, failed: true } : m)),
      );
      return;
    }
    if (ack.status === 'SENT' && ack.messageId) {
      this.messages.update((list) => {
        const alreadyHasReal = list.some((m) => m.id === ack.messageId);
        if (alreadyHasReal) {
          return list.filter((m) => m.id !== ack.tempId);
        }
        return list.map((m) =>
          m.id === ack.tempId ? { ...m, id: ack.messageId!, pending: false, failed: false } : m,
        );
      });
    }
  }

  private handleTypingIndicator(indicator: TypingIndicator): void {
    if (indicator.conversationId !== this.selectedConversationId()) return;
    const myId = this.auth.currentUser()?.id;
    if (!myId || indicator.userId === myId) return;

    if (this.typingHideTimer) {
      clearTimeout(this.typingHideTimer);
      this.typingHideTimer = null;
    }
    this.peerTyping.set(indicator.isTyping);
    if (indicator.isTyping) {
      this.typingHideTimer = setTimeout(() => {
        this.peerTyping.set(false);
        this.typingHideTimer = null;
      }, 5000);
    }
  }

  private handleReadReceipt(receipt: ReadReceipt): void {
    if (receipt.conversationId !== this.selectedConversationId()) return;
    const myId = this.auth.currentUser()?.id;
    if (!myId || receipt.userId === myId) return;

    const current = this.peerReadAt();
    if (current && new Date(receipt.readAt).getTime() <= new Date(current).getTime()) {
      return;
    }
    this.peerReadAt.set(receipt.readAt);
  }

  // --- Sending ---------------------------------------------------------------

  protected sendMessage(content: string): void {
    const convId = this.selectedConversationId();
    const trimmed = content.trim();
    const user = this.auth.currentUser();
    if (!convId || !trimmed || !user || trimmed.length > MAX_MESSAGE_LENGTH) return;
    this.stopTyping();

    const tempId = this.createTempId();
    const optimistic: ChatMessage = {
      id: tempId,
      conversationId: convId,
      senderId: user.id,
      content: trimmed,
      messageType: 'TEXT',
      mediaId: null,
      createdAt: new Date().toISOString(),
      editedAt: null,
      pending: true,
    };
    this.messages.update((list) => [...list, optimistic]);
    this.stickToBottom = true;

    this.sendViaRest(convId, tempId, { content: trimmed });
  }

  private sendViaRest(convId: string, tempId: string, request: SendMessageRequest): void {
    this.messaging.sendMessage(convId, request).subscribe({
      next: (serverMsg) => {
        if (serverMsg.mediaId) {
          this.ensureMedia(serverMsg.mediaId);
        }
        this.messages.update((list) => {
          const withoutDuplicate = list.filter((m) => m.id !== tempId && m.id !== serverMsg.id);
          return [...withoutDuplicate, { ...serverMsg, pending: false, failed: false }];
        });
        this.updateInboxPreview(convId, serverMsg);
      },
      error: () => {
        this.messages.update((list) =>
          list.map((m) => (m.id === tempId ? { ...m, pending: false, failed: true } : m)),
        );
      },
    });
  }

  protected retryMessage(message: ChatMessage): void {
    if (!message.failed) return;
    this.messages.update((list) => list.filter((m) => m.id !== message.id));
    if (message.messageType === 'AUDIO' && message.mediaId) {
      this.sendAudioMessage(message.mediaId, message.durationSeconds ?? 0);
    } else if (message.messageType === 'MEDIA' && message.mediaId) {
      this.sendMediaMessage(message.mediaId, message.content ?? null);
    } else {
      this.sendMessage(message.content ?? '');
    }
  }

  // --- Composer --------------------------------------------------------------

  protected autoGrow(el: HTMLTextAreaElement): void {
    el.style.height = 'auto';
    el.style.height = `${Math.min(el.scrollHeight, 120)}px`;
  }

  protected onComposerInput(composer: HTMLTextAreaElement): void {
    this.autoGrow(composer);
    this.composerLength.set(composer.value.length);
    const conversationId = this.selectedConversationId();
    if (!conversationId) return;

    if (!composer.value.trim()) {
      this.stopTyping();
      return;
    }
    if (!this.messaging.wsConnected()) return;

    if (!this.typingActive) {
      this.typingActive = true;
      this.messaging.sendTyping(conversationId, true);
    }
    if (this.typingIdleTimer) {
      clearTimeout(this.typingIdleTimer);
    }
    this.typingIdleTimer = setTimeout(() => {
      this.stopTyping();
    }, 3000);
  }

  private stopTyping(): void {
    if (this.typingIdleTimer) {
      clearTimeout(this.typingIdleTimer);
      this.typingIdleTimer = null;
    }
    if (!this.typingActive) return;
    this.typingActive = false;
    const conversationId = this.selectedConversationId();
    if (conversationId && this.messaging.wsConnected()) {
      this.messaging.sendTyping(conversationId, false);
    }
  }

  private clearTypingTimers(): void {
    if (this.typingIdleTimer) {
      clearTimeout(this.typingIdleTimer);
      this.typingIdleTimer = null;
    }
    if (this.typingHideTimer) {
      clearTimeout(this.typingHideTimer);
      this.typingHideTimer = null;
    }
    this.typingActive = false;
  }

  protected onKeydownEnter(event: Event, composer: HTMLTextAreaElement): void {
    const kb = event as KeyboardEvent;
    if (kb.isComposing) return;
    if (!kb.shiftKey) {
      kb.preventDefault();
      this.onSubmitMessage(composer);
    }
  }

  protected onSubmitMessage(composer: HTMLTextAreaElement): void {
    if (this.attaching()) return;
    const content = composer.value.trim();
    const kind = this.attachmentKind();
    const media = this.pendingMedia;
    if (!content && !media) return;
    if (content.length > MAX_MESSAGE_LENGTH) return;

    composer.value = '';
    this.composerLength.set(0);
    this.autoGrow(composer);
    this.stopTyping();

    if (media && kind === 'AUDIO') {
      const duration = this.recordingTime();
      this.sendAudioMessage(media.id, duration);
      this.clearAttachment();
      this.removeAudioPreview();
    } else if (media && kind === 'MEDIA') {
      this.sendMediaMessage(media.id, content || null);
      this.clearAttachment();
    } else {
      this.sendMessage(content);
    }
  }

  // --- Attachment handling ---------------------------------------------------

  protected triggerFileInput(): void {
    this.fileInput()?.nativeElement.click();
  }

  protected onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;

    if (!file.type.startsWith('image/') && !file.type.startsWith('video/')) {
      this.attachmentError.set('Please select an image or video file.');
      input.value = '';
      return;
    }

    if (file.size > MAX_ATTACHMENT_BYTES) {
      this.attachmentError.set('File size must be less than 50MB.');
      input.value = '';
      return;
    }

    this.removeAudioPreview();
    this.attachmentError.set(null);
    this.attaching.set(true);

    this.mediaService.uploadImage(file).subscribe({
      next: (media) => {
        this.cacheMedia(media);
        this.pendingMedia = media;
        this.attachmentKind.set('MEDIA');
        this.attachmentPreview.set(media);
        this.attaching.set(false);
      },
      error: (err) => {
        this.attachmentError.set(apiErrorMessage(err, 'Failed to upload file. Please try again.'));
        this.attaching.set(false);
      },
    });

    input.value = '';
  }

  protected removeAttachment(): void {
    this.clearAttachment();
  }

  private clearAttachment(): void {
    this.pendingMedia = null;
    this.attachmentKind.set(null);
    this.attachmentPreview.set(null);
    this.attachmentError.set(null);
  }

  // --- Voice recording -------------------------------------------------------

  protected toggleRecording(): void {
    if (this.recording()) {
      this.stopRecording();
    } else {
      this.startRecording();
    }
  }

  protected startRecording(): void {
    if (this.recording() || this.attaching()) return;
    if (typeof navigator === 'undefined' || !navigator.mediaDevices?.getUserMedia) {
      this.attachmentError.set('Voice recording is not supported in this browser.');
      return;
    }

    this.clearAttachment();
    this.removeAudioPreview();
    this.recordingCancelled = false;

    navigator.mediaDevices
      .getUserMedia({ audio: true })
      .then((stream) => {
        this.mediaRecorder = new MediaRecorder(stream);
        this.audioChunks = [];

        this.mediaRecorder.ondataavailable = (event) => {
          if (event.data.size > 0) {
            this.audioChunks.push(event.data);
          }
        };

        this.mediaRecorder.onstop = () => {
          if (this.recordingCancelled || this.audioChunks.length === 0) {
            this.audioChunks = [];
            return;
          }
          const audioBlob = new Blob(this.audioChunks, { type: 'audio/webm' });
          const audioUrl = URL.createObjectURL(audioBlob);
          this.revokeAudioPreview();
          this.audioPreview.set(audioUrl);
          this.uploadAudio(audioBlob);
        };

        this.mediaRecorder.start();
        this.recording.set(true);
        this.recordingTime.set(0);
        this.recordingTimer = setInterval(() => {
          this.recordingTime.update((t) => t + 1);
        }, 1000);
      })
      .catch(() => {
        this.attachmentError.set('Could not access microphone. Please check permissions.');
      });
  }

  protected stopRecording(): void {
    if (!this.recording() || !this.mediaRecorder) return;
    this.recordingCancelled = false;
    this.mediaRecorder.stop();
    this.mediaRecorder.stream.getTracks().forEach((track) => track.stop());
    this.recording.set(false);
    this.clearRecordingTimer();
  }

  protected cancelRecording(): void {
    this.recordingCancelled = true;
    if (this.mediaRecorder && this.recording()) {
      this.mediaRecorder.stop();
      this.mediaRecorder.stream.getTracks().forEach((track) => track.stop());
    }
    this.recording.set(false);
    this.audioChunks = [];
    this.removeAudioPreview();
    this.clearRecordingTimer();
  }

  protected removeAudioPreview(): void {
    this.revokeAudioPreview();
    if (this.attachmentKind() === 'AUDIO') {
      this.clearAttachment();
    }
    this.recordingTime.set(0);
  }

  private revokeAudioPreview(): void {
    const existing = this.audioPreview();
    if (existing) {
      URL.revokeObjectURL(existing);
    }
    this.audioPreview.set(null);
  }

  private clearRecordingTimer(): void {
    if (this.recordingTimer) {
      clearInterval(this.recordingTimer);
      this.recordingTimer = null;
    }
  }

  private uploadAudio(audioBlob: Blob): void {
    this.attaching.set(true);
    this.attachmentError.set(null);

    const file = new File([audioBlob], `voice-${Date.now()}.webm`, { type: 'audio/webm' });

    this.mediaService.uploadImage(file).subscribe({
      next: (media) => {
        this.cacheMedia(media);
        this.pendingMedia = media;
        this.attachmentKind.set('AUDIO');
        this.attaching.set(false);
      },
      error: (err) => {
        this.attachmentError.set(apiErrorMessage(err, 'Failed to upload voice message.'));
        this.attaching.set(false);
        this.removeAudioPreview();
      },
    });
  }

  private cacheMedia(media: MediaAsset): void {
    this.requestedMedia.add(media.id);
    this.mediaAssets.update((map) => ({ ...map, [media.id]: media }));
  }

  protected getMediaUrl(media: MediaAsset): string | null {
    return media.url ?? this.mediaAssets()[media.id]?.url ?? null;
  }

  protected getMediaUrlById(mediaId: string): string | null {
    return this.mediaAssets()[mediaId]?.url ?? null;
  }

  protected isMediaFailed(mediaId: string | null): boolean {
    return !!mediaId && !!this.failedMedia()[mediaId];
  }

  protected isImageMessage(msg: ChatMessage): boolean {
    return msg.messageType === 'MEDIA' && msg.mediaId !== null && !this.isVideoMessage(msg);
  }

  protected isVideoMessage(msg: ChatMessage): boolean {
    if (msg.messageType !== 'MEDIA' || !msg.mediaId) return false;
    return this.mediaAssets()[msg.mediaId]?.mimeType?.startsWith('video/') ?? false;
  }

  protected openMediaViewer(mediaId: string, caption: string | null = null): void {
    const asset = this.mediaAssets()[mediaId];
    if (!asset?.url) return;
    this.lightboxMedia.set({ url: asset.url, mimeType: asset.mimeType, caption });
  }

  protected closeMediaViewer(): void {
    this.lightboxMedia.set(null);
  }

  protected onLightboxKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      event.preventDefault();
      this.closeMediaViewer();
    }
  }

  private sendMediaMessage(mediaId: string, caption: string | null): void {
    const convId = this.selectedConversationId();
    const user = this.auth.currentUser();
    if (!convId || !user) return;

    const tempId = this.createTempId();
    const optimistic: ChatMessage = {
      id: tempId,
      conversationId: convId,
      senderId: user.id,
      content: caption,
      messageType: 'MEDIA',
      mediaId,
      createdAt: new Date().toISOString(),
      editedAt: null,
      pending: true,
    };
    this.messages.update((list) => [...list, optimistic]);
    this.stickToBottom = true;

    if (this.messaging.wsConnected()) {
      const request: SendMessageWsRequest = {
        conversationId: convId,
        content: caption || null,
        tempId,
        mediaId,
        caption: caption || null,
      };
      this.messaging.sendMessageWs(request);
    } else {
      this.sendViaRest(convId, tempId, { mediaId, caption: caption || null });
    }
  }

  private sendAudioMessage(mediaId: string, durationSeconds: number): void {
    const convId = this.selectedConversationId();
    const user = this.auth.currentUser();
    if (!convId || !user) return;

    const tempId = this.createTempId();
    const optimistic: ChatMessage = {
      id: tempId,
      conversationId: convId,
      senderId: user.id,
      content: null,
      messageType: 'AUDIO',
      mediaId,
      durationSeconds,
      createdAt: new Date().toISOString(),
      editedAt: null,
      pending: true,
    };
    this.messages.update((list) => [...list, optimistic]);
    this.stickToBottom = true;

    if (this.messaging.wsConnected()) {
      const request: SendMessageWsRequest = {
        conversationId: convId,
        content: null,
        tempId,
        mediaId,
        caption: null,
        durationSeconds,
      };
      this.messaging.sendMessageWs(request);
    } else {
      this.sendViaRest(convId, tempId, { mediaId, durationSeconds });
    }
  }

  private createTempId(): string {
    return `temp-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
  }

  // --- Inbox filtering -------------------------------------------------------

  protected onInboxSearch(event: Event): void {
    this.inboxQuery.set((event.target as HTMLInputElement).value);
  }

  protected clearInboxSearch(): void {
    this.inboxQuery.set('');
  }

  // --- Compose modal ---------------------------------------------------------

  protected openCompose(): void {
    this.lastFocusedElement =
      typeof document !== 'undefined' ? (document.activeElement as HTMLElement | null) : null;
    this.composeOpen.set(true);
    this.composeError.set(null);
    this.composeCreating.set(false);
    this.composeQuery.set('');
    this.usernameMatch.set(null);
    this.composeSearch.setValue('', { emitEvent: false });
    this.loadFriends();
  }

  protected closeCompose(): void {
    if (!this.composeOpen()) return;
    this.composeOpen.set(false);
    this.composeError.set(null);
    this.composeQuery.set('');
    this.usernameMatch.set(null);
    this.composeLoading.set(false);
    this.composeSearch.setValue('', { emitEvent: false });
    const target = this.lastFocusedElement;
    this.lastFocusedElement = null;
    if (target && typeof target.focus === 'function') {
      setTimeout(() => target.focus(), 0);
    }
  }

  protected onComposeInput(): void {
    this.composeQuery.set(this.composeSearch.value ?? '');
    this.usernameMatch.set(null);
  }

  private loadFriends(): void {
    if (this.friendsLoaded || this.friendsLoading) return;
    this.friendsLoading = true;
    this.social.listFriends().subscribe({
      next: (res) => {
        const ids = res.items.map((f) => f.userId);
        this.friends.set(ids);
        this.friendsLoaded = true;
        this.friendsLoading = false;
        for (const id of ids) this.ensureProfile(id);
      },
      error: () => {
        this.friendsLoading = false;
      },
    });
  }

  private lookupUsername(raw: string): void {
    const query = raw.trim().replace(/^@/, '');
    this.composeError.set(null);
    if (query.length < 2) {
      this.usernameMatch.set(null);
      this.composeLoading.set(false);
      return;
    }
    const lower = query.toLowerCase();
    const hasLocalMatch = this.friends().some((id) =>
      this.profileName(id).toLowerCase().includes(lower),
    );
    if (hasLocalMatch) {
      this.usernameMatch.set(null);
      this.composeLoading.set(false);
      return;
    }

    this.composeLoading.set(true);
    this.auth
      .resolveUsernameToUuid(query)
      .pipe(
        switchMap((userId) =>
          this.profileService.getPublicProfile(userId).pipe(
            map((profile) => ({
              userId,
              displayName: profile.displayName?.trim() || query,
              username: query,
            })),
            catchError(() => of({ userId, displayName: query, username: query })),
          ),
        ),
        catchError(() => of(null)),
        finalize(() => {
          if (this.composeQuery().trim().replace(/^@/, '').toLowerCase() === lower) {
            this.composeLoading.set(false);
          }
        }),
      )
      .subscribe((match) => {
        if (this.composeQuery().trim().replace(/^@/, '').toLowerCase() !== lower) return;
        this.usernameMatch.set(match);
        if (match) this.ensureProfile(match.userId);
      });
  }

  protected startConversation(userId: string): void {
    if (this.composeCreating()) return;
    this.composeCreating.set(true);
    this.composeError.set(null);
    this.messaging.createConversation({ otherUserId: userId }).subscribe({
      next: (conv) => {
        this.inbox.upsertConversation({
          id: conv.id,
          type: conv.type,
          title: conv.title,
          updatedAt: conv.updatedAt,
          participantIds: conv.participantIds,
          lastMessage: null,
          unreadCount: 0,
        });
        this.composeCreating.set(false);
        this.closeCompose();
        void this.router.navigate(['/messages', conv.id]);
      },
      error: (err) => {
        this.composeCreating.set(false);
        this.composeError.set(
          apiErrorMessage(err, 'Could not start conversation. Please try again.'),
        );
      },
    });
  }

  protected onModalKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      event.preventDefault();
      event.stopPropagation();
      this.closeCompose();
      return;
    }
    if (event.key !== 'Tab') return;
    const dialog = event.currentTarget as HTMLElement | null;
    if (!dialog) return;
    const focusable = Array.from(
      dialog.querySelectorAll<HTMLElement>(
        'button:not(:disabled), input:not(:disabled), a[href], [tabindex]:not([tabindex="-1"])',
      ),
    );
    if (focusable.length === 0) return;
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    const active = document.activeElement;
    if (event.shiftKey) {
      if (active === first || !dialog.contains(active)) {
        event.preventDefault();
        last.focus();
      }
    } else if (active === last) {
      event.preventDefault();
      first.focus();
    }
  }

  // --- Message rendering helpers ---------------------------------------------

  protected isOwnMessage(message: MessageItem): boolean {
    return message.senderId === this.auth.currentUser()?.id;
  }

  protected isSeen(message: MessageItem): boolean {
    return this.seenMessageId() === message.id;
  }

  protected isNewDay(index: number): boolean {
    if (index <= 0) return true;
    const list = this.messages();
    const prev = list[index - 1];
    const curr = list[index];
    if (!prev || !curr) return false;
    return new Date(prev.createdAt).toDateString() !== new Date(curr.createdAt).toDateString();
  }

  protected isSameSender(index: number): boolean {
    if (index <= 0) return false;
    const list = this.messages();
    const prev = list[index - 1];
    const curr = list[index];
    if (!prev || !curr) return false;
    if (this.isNewDay(index)) return false;
    return prev.senderId === curr.senderId;
  }

  protected isGroupEnd(index: number): boolean {
    const list = this.messages();
    const curr = list[index];
    const next = list[index + 1];
    if (!curr) return false;
    if (!next) return true;
    if (next.senderId !== curr.senderId) return true;
    return this.isNewDay(index + 1);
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
}
