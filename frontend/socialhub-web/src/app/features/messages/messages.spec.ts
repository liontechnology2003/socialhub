import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth.service';
import { ProfileService } from '../../core/profile.service';
import { SocialGraphService } from '../../core/social-graph.service';
import { MessagingService } from '../../core/messaging.service';
import { MessagingInboxService } from '../../core/messaging-inbox.service';
import { ConversationSummary, MessageItem, ReadReceipt, TypingIndicator } from '../../core/api.models';
import { MessagesPage } from './messages';

const ALICE = '11111111-1111-1111-1111-111111111111';
const BOB = '22222222-2222-2222-2222-222222222222';
const CONVERSATION_ID = '33333333-3333-3333-3333-333333333333';

const CONVERSATION: ConversationSummary = {
  id: CONVERSATION_ID,
  type: 'DIRECT',
  title: null,
  updatedAt: '2026-01-01T00:00:00Z',
  participantIds: [ALICE, BOB],
  lastMessage: null,
  unreadCount: 0,
};

function message(id: string, senderId: string, createdAt: string, content: string): MessageItem {
  return {
    id,
    conversationId: CONVERSATION_ID,
    senderId,
    content,
    messageType: 'TEXT',
    mediaId: null,
    createdAt,
    editedAt: null,
  };
}

describe('MessagesPage realtime state', () => {
  let wsConnected: ReturnType<typeof signal<boolean>>;
  let messaging: {
    wsConnected: ReturnType<typeof signal<boolean>>;
    subscribeToMessages: ReturnType<typeof vi.fn>;
    subscribeToTyping: ReturnType<typeof vi.fn>;
    subscribeToReadReceipts: ReturnType<typeof vi.fn>;
    subscribeToConversation: ReturnType<typeof vi.fn>;
    joinConversation: ReturnType<typeof vi.fn>;
    leaveConversation: ReturnType<typeof vi.fn>;
    listMessagesCursor: ReturnType<typeof vi.fn>;
    listMessages: ReturnType<typeof vi.fn>;
    getMessagesSince: ReturnType<typeof vi.fn>;
    markRead: ReturnType<typeof vi.fn>;
    sendMessage: ReturnType<typeof vi.fn>;
    sendTyping: ReturnType<typeof vi.fn>;
    createConversation: ReturnType<typeof vi.fn>;
    listConversations: ReturnType<typeof vi.fn>;
  };
  let inbox: {
    conversations: ReturnType<typeof signal<ConversationSummary[]>>;
    unreadTotal: ReturnType<typeof signal<number>>;
    loading: ReturnType<typeof signal<boolean>>;
    error: ReturnType<typeof signal<string | null>>;
    refresh: ReturnType<typeof vi.fn>;
    setActiveConversation: ReturnType<typeof vi.fn>;
    upsertConversation: ReturnType<typeof vi.fn>;
    removeConversation: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    vi.useFakeTimers();
    wsConnected = signal(false);
    messaging = {
      wsConnected,
      subscribeToMessages: vi.fn(() => () => {}),
      subscribeToTyping: vi.fn(() => () => {}),
      subscribeToReadReceipts: vi.fn(() => () => {}),
      subscribeToConversation: vi.fn(() => () => {}),
      joinConversation: vi.fn(),
      leaveConversation: vi.fn(),
      listMessagesCursor: vi.fn(() =>
        of({
          items: [message('m-1', ALICE, '2026-01-01T10:00:00Z', 'hello')],
          nextCursor: null,
        }),
      ),
      listMessages: vi.fn(() => of({ messages: [], page: 0, size: 50, totalElements: 0, totalPages: 0 })),
      getMessagesSince: vi.fn(() => of([])),
      markRead: vi.fn(() => of(void 0)),
      sendMessage: vi.fn(() => of(message('m-2', ALICE, '2026-01-01T10:01:00Z', 'sent'))),
      sendTyping: vi.fn(),
      createConversation: vi.fn(() => of({})),
      listConversations: vi.fn(() => of([])),
    };
    inbox = {
      conversations: signal([CONVERSATION]),
      unreadTotal: signal(0),
      loading: signal(false),
      error: signal<string | null>(null),
      refresh: vi.fn(),
      setActiveConversation: vi.fn(),
      upsertConversation: vi.fn(),
      removeConversation: vi.fn(),
    };

    TestBed.configureTestingModule({
      imports: [MessagesPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: of(convertToParamMap({ conversationId: CONVERSATION_ID })),
          },
        },
        {
          provide: AuthService,
          useValue: {
            currentUser: signal({
              id: ALICE,
              email: 'alice@example.com',
              username: 'alice',
              status: 'ACTIVE',
              createdAt: '2026-01-01T00:00:00Z',
            }),
            isAuthenticated: signal(true),
            resolveUsernameToUuid: vi.fn(() => of(BOB)),
          },
        },
        {
          provide: ProfileService,
          useValue: {
            getPublicProfile: vi.fn(() =>
              of({ userId: BOB, displayName: 'Bob', username: 'bob', avatarMediaId: null }),
            ),
          },
        },
        {
          provide: SocialGraphService,
          useValue: { listFriends: vi.fn(() => of({ items: [] })) },
        },
        { provide: MessagingService, useValue: messaging },
        { provide: MessagingInboxService, useValue: inbox },
      ],
    });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  function createPage() {
    const fixture = TestBed.createComponent(MessagesPage);
    fixture.detectChanges();
    return fixture;
  }

  it('uses cursor pagination and marks only the latest visible message read', () => {
    messaging.listMessagesCursor.mockReturnValue(
      of({
        items: [
          message('m-2', BOB, '2026-01-01T10:02:00Z', 'newest'),
          message('m-1', ALICE, '2026-01-01T10:00:00Z', 'oldest'),
        ],
        nextCursor: 'cursor-older',
      }),
    );
    const fixture = createPage();

    expect(messaging.listMessagesCursor).toHaveBeenCalledWith(CONVERSATION_ID, null, 50);
    expect(messaging.markRead).toHaveBeenCalledWith(CONVERSATION_ID, 'm-2');
    expect(fixture.nativeElement.textContent).toContain('Load earlier messages');

    messaging.listMessagesCursor.mockReturnValue(
      of({
        items: [message('m-0', BOB, '2026-01-01T09:59:00Z', 'oldest')],
        nextCursor: null,
      }),
    );
    const loadMore = fixture.nativeElement.querySelector('.ig-load-more') as HTMLButtonElement;
    loadMore.click();
    fixture.detectChanges();

    expect(messaging.listMessagesCursor).toHaveBeenLastCalledWith(
      CONVERSATION_ID,
      'cursor-older',
      50,
    );
    expect(fixture.nativeElement.textContent).toContain('oldest');
    expect(fixture.nativeElement.querySelector('.ig-load-more')).toBeNull();
  });

  it('polls slowly while disconnected and stops polling when the WebSocket connects', async () => {
    const fixture = createPage();
    await fixture.whenStable();

    vi.advanceTimersByTime(15000);
    expect(messaging.getMessagesSince).toHaveBeenCalledTimes(1);

    wsConnected.set(true);
    fixture.detectChanges();
    await fixture.whenStable();

    expect(messaging.subscribeToMessages).toHaveBeenCalled();
    expect(messaging.joinConversation).toHaveBeenCalledWith(CONVERSATION_ID);

    const pollsBefore = messaging.getMessagesSince.mock.calls.length;
    vi.advanceTimersByTime(60000);
    expect(messaging.getMessagesSince).toHaveBeenCalledTimes(pollsBefore);
    fixture.destroy();
  });

  it('renders peer typing state and emits debounced typing updates', async () => {
    wsConnected.set(true);
    const fixture = createPage();
    await fixture.whenStable();

    const typingCallback = messaging.subscribeToTyping.mock.calls[0][1] as (
      indicator: TypingIndicator,
    ) => void;
    typingCallback({
      conversationId: CONVERSATION_ID,
      userId: BOB,
      username: 'bob',
      isTyping: true,
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ig-thread-sub').textContent).toContain('typing…');

    vi.advanceTimersByTime(5000);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ig-thread-sub').textContent).not.toContain('typing…');

    const textarea = { value: 'hi', style: {}, scrollHeight: 10 } as unknown as HTMLTextAreaElement;
    (fixture.componentInstance as any).onComposerInput(textarea);
    expect(messaging.sendTyping).toHaveBeenCalledWith(CONVERSATION_ID, true);

    vi.advanceTimersByTime(3000);
    expect(messaging.sendTyping).toHaveBeenLastCalledWith(CONVERSATION_ID, false);
    fixture.destroy();
  });

  it('shows Seen for the latest own message covered by a read receipt and ignores stale receipts', async () => {
    wsConnected.set(true);
    const fixture = createPage();
    await fixture.whenStable();

    expect(fixture.nativeElement.querySelector('.ig-read-receipt')).toBeNull();

    const receiptCallback = messaging.subscribeToReadReceipts.mock.calls[0][1] as (
      receipt: ReadReceipt,
    ) => void;
    receiptCallback({
      conversationId: CONVERSATION_ID,
      userId: BOB,
      messageId: 'm-1',
      readAt: '2026-01-01T10:00:01Z',
    });
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.ig-read-receipt').textContent).toContain('Seen');

    // A stale receipt must not remove or regress the existing Seen state.
    receiptCallback({
      conversationId: CONVERSATION_ID,
      userId: BOB,
      messageId: 'm-1',
      readAt: '2026-01-01T09:00:00Z',
    });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ig-read-receipt')).not.toBeNull();
    fixture.destroy();
  });
});
