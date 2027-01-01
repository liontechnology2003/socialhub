import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../core/auth.service';
import { MediaService } from '../../core/media.service';
import { ProfileService } from '../../core/profile.service';
import { SocialGraphService } from '../../core/social-graph.service';
import { MessagingService } from '../../core/messaging.service';
import { MessagingInboxService } from '../../core/messaging-inbox.service';
import {
  ConversationSummary,
  MediaAsset,
  MessageAck,
  MessageItem,
  PublicProfile,
  ReadReceipt,
  TypingIndicator,
  WebSocketMessage,
} from '../../core/api.models';
import { MessagesPage } from './messages';

const ALICE = '11111111-1111-1111-1111-111111111111';
const BOB = '22222222-2222-2222-2222-222222222222';
const CHARLIE = '44444444-4444-4444-4444-444444444444';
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

function message(
  id: string,
  senderId: string,
  createdAt: string,
  content: string | null,
  extra: Partial<MessageItem> = {},
): MessageItem {
  return {
    id,
    conversationId: CONVERSATION_ID,
    senderId,
    content,
    messageType: 'TEXT',
    mediaId: null,
    createdAt,
    editedAt: null,
    ...extra,
  };
}

function mediaAsset(id: string, mimeType = 'image/png', url = `https://cdn.local/${id}`): MediaAsset {
  return {
    id,
    ownerId: ALICE,
    mimeType,
    sizeBytes: 1234,
    width: 100,
    height: 100,
    checksum: 'abc',
    status: 'READY',
    createdAt: '2026-01-01T00:00:00Z',
    url,
  };
}

describe('MessagesPage', () => {
  let wsConnected: ReturnType<typeof signal<boolean>>;
  let messaging: {
    wsConnected: ReturnType<typeof signal<boolean>>;
    subscribeToMessages: ReturnType<typeof vi.fn>;
    subscribeToAcks: ReturnType<typeof vi.fn>;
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
    sendMessageWs: ReturnType<typeof vi.fn>;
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
  let mediaService: {
    uploadImage: ReturnType<typeof vi.fn>;
    getMedia: ReturnType<typeof vi.fn>;
  };
  let profileService: {
    getPublicProfile: ReturnType<typeof vi.fn>;
  };
  let socialGraph: {
    listFriends: ReturnType<typeof vi.fn>;
  };
  let authService: {
    currentUser: ReturnType<typeof signal>;
    isAuthenticated: ReturnType<typeof signal<boolean>>;
    resolveUsernameToUuid: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    vi.useFakeTimers();
    wsConnected = signal(false);
    messaging = {
      wsConnected,
      subscribeToMessages: vi.fn(() => () => {}),
      subscribeToAcks: vi.fn(() => () => {}),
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
      listMessages: vi.fn(() =>
        of({ messages: [], page: 0, size: 50, totalElements: 0, totalPages: 0 }),
      ),
      getMessagesSince: vi.fn(() => of([])),
      markRead: vi.fn(() => of(void 0)),
      sendMessage: vi.fn(() => of(message('m-2', ALICE, '2026-01-01T10:01:00Z', 'sent'))),
      sendMessageWs: vi.fn(),
      sendTyping: vi.fn(),
      createConversation: vi.fn(() =>
        of({
          id: 'conv-new',
          type: 'DIRECT',
          title: null,
          createdAt: '2026-01-01T10:00:00Z',
          updatedAt: '2026-01-01T10:00:00Z',
          participantIds: [ALICE, CHARLIE],
        }),
      ),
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
    mediaService = {
      uploadImage: vi.fn((file: File) =>
        of(mediaAsset('media-1', file.type || 'image/png', 'https://cdn.local/media-1')),
      ),
      getMedia: vi.fn((id: string) => of(mediaAsset(id))),
    };
    profileService = {
      getPublicProfile: vi.fn((id: string) =>
        of<PublicProfile>({
          userId: id,
          displayName: id === BOB ? 'Bob' : 'Charlie',
          bio: null,
          avatarMediaId: null,
          coverMediaId: null,
          accountVisibility: 'PUBLIC',
          restricted: false,
          online: true,
          lastSeenAt: null,
        }),
      ),
    };
    socialGraph = {
      listFriends: vi.fn(() => of({ items: [{ userId: BOB, since: '2026-01-01T00:00:00Z' }] })),
    };
    authService = {
      currentUser: signal({
        id: ALICE,
        email: 'alice@example.com',
        username: 'alice',
        status: 'ACTIVE',
        createdAt: '2026-01-01T00:00:00Z',
      }),
      isAuthenticated: signal(true),
      resolveUsernameToUuid: vi.fn(() => of(CHARLIE)),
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
        { provide: AuthService, useValue: authService },
        { provide: MediaService, useValue: mediaService },
        { provide: ProfileService, useValue: profileService },
        { provide: SocialGraphService, useValue: socialGraph },
        { provide: MessagingService, useValue: messaging },
        { provide: MessagingInboxService, useValue: inbox },
      ],
    });
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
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

    expect(fixture.nativeElement.querySelector('.ig-ws-banner')).not.toBeNull();
    vi.advanceTimersByTime(15000);
    expect(messaging.getMessagesSince).toHaveBeenCalledTimes(1);

    wsConnected.set(true);
    fixture.detectChanges();
    await fixture.whenStable();

    expect(fixture.nativeElement.querySelector('.ig-ws-banner')).toBeNull();
    expect(messaging.subscribeToMessages).toHaveBeenCalled();
    expect(messaging.subscribeToAcks).toHaveBeenCalled();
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

  it('handles optimistic text send failure and retries successfully', () => {
    messaging.sendMessage.mockReturnValueOnce(throwError(() => new Error('network')));
    const fixture = createPage();

    const textarea = fixture.nativeElement.querySelector('.ig-composer-input') as HTMLTextAreaElement;
    textarea.value = 'Retry me';
    (fixture.componentInstance as any).onComposerInput(textarea);
    (fixture.componentInstance as any).onSubmitMessage(textarea);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Not sent');
    const retryBtn = fixture.nativeElement.querySelector('.ig-msg-retry') as HTMLButtonElement;
    expect(retryBtn).not.toBeNull();

    messaging.sendMessage.mockReturnValueOnce(
      of(message('m-99', ALICE, '2026-01-01T10:05:00Z', 'Retry me')),
    );
    retryBtn.click();
    fixture.detectChanges();

    expect(messaging.sendMessage).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.textContent).not.toContain('Not sent');
    expect(fixture.nativeElement.textContent).toContain('Retry me');
  });

  it('validates attachments, resolves presigned media URLs, sends MEDIA, and opens lightbox', async () => {
    wsConnected.set(true);
    const fixture = createPage();
    await fixture.whenStable();

    // Reject invalid file type
    const badFile = new File(['abc'], 'doc.txt', { type: 'text/plain' });
    (fixture.componentInstance as any).onFileSelected({
      target: { files: [badFile], value: 'doc.txt' },
    } as unknown as Event);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Please select an image or video file.');

    // Upload valid image and verify preview uses presigned URL
    const png = new File(['png'], 'photo.png', { type: 'image/png' });
    (fixture.componentInstance as any).onFileSelected({
      target: { files: [png], value: 'photo.png' },
    } as unknown as Event);
    fixture.detectChanges();

    const previewImg = fixture.nativeElement.querySelector('.ig-attachment-preview img') as HTMLImageElement;
    expect(previewImg).not.toBeNull();
    expect(previewImg.src).toContain('https://cdn.local/media-1');

    // Submit media message with caption via WebSocket
    const textarea = fixture.nativeElement.querySelector('.ig-composer-input') as HTMLTextAreaElement;
    textarea.value = 'Look at this';
    (fixture.componentInstance as any).onSubmitMessage(textarea);
    fixture.detectChanges();

    expect(messaging.sendMessageWs).toHaveBeenCalledWith(
      expect.objectContaining({
        conversationId: CONVERSATION_ID,
        mediaId: 'media-1',
        caption: 'Look at this',
      }),
    );

    // Clicking rendered image opens the in-app lightbox and Escape closes it
    const bubbleImgBtn = fixture.nativeElement.querySelector('.ig-media-zoom-btn') as HTMLButtonElement;
    expect(bubbleImgBtn).not.toBeNull();
    bubbleImgBtn.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ig-lightbox')).not.toBeNull();

    (fixture.componentInstance as any).onLightboxKeydown(
      new KeyboardEvent('keydown', { key: 'Escape' }),
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ig-lightbox')).toBeNull();
    fixture.destroy();
  });

  it('resolves mediaId on loaded history messages and detects video mime types', () => {
    mediaService.getMedia.mockImplementation((id: string) =>
      of(mediaAsset(id, id === 'vid-1' ? 'video/mp4' : 'image/jpeg', `https://cdn.local/${id}`)),
    );
    messaging.listMessagesCursor.mockReturnValue(
      of({
        items: [
          message('m-vid', BOB, '2026-01-01T10:02:00Z', null, {
            messageType: 'MEDIA',
            mediaId: 'vid-1',
          }),
          message('m-aud', BOB, '2026-01-01T10:01:00Z', null, {
            messageType: 'AUDIO',
            mediaId: 'aud-1',
            durationSeconds: 12,
          }),
        ],
        nextCursor: null,
      }),
    );

    const fixture = createPage();

    expect(mediaService.getMedia).toHaveBeenCalledWith('vid-1');
    expect(mediaService.getMedia).toHaveBeenCalledWith('aud-1');
    const videoEl = fixture.nativeElement.querySelector('.ig-msg-media video') as HTMLVideoElement;
    const audioEl = fixture.nativeElement.querySelector('.ig-msg-audio audio') as HTMLAudioElement;
    expect(videoEl).not.toBeNull();
    expect(videoEl.src).toContain('https://cdn.local/vid-1');
    expect(audioEl).not.toBeNull();
    expect(audioEl.src).toContain('https://cdn.local/aud-1');
    expect(fixture.nativeElement.textContent).toContain('0:12');
  });

  it('records, uploads, previews, and sends AUDIO messages with durationSeconds', async () => {
    wsConnected.set(true);
    const stopTrack = vi.fn();
    const fakeStream = { getTracks: () => [{ stop: stopTrack }] } as unknown as MediaStream;
    let recorderInstance: any;
    class FakeMediaRecorder {
      stream = fakeStream;
      ondataavailable: ((e: { data: Blob }) => void) | null = null;
      onstop: (() => void) | null = null;
      constructor(_stream: MediaStream) {
        recorderInstance = this;
      }
      start = vi.fn();
      stop = vi.fn(() => {
        this.ondataavailable?.({ data: new Blob(['audio'], { type: 'audio/webm' }) });
        this.onstop?.();
      });
    }
    vi.stubGlobal('MediaRecorder', FakeMediaRecorder);
    Object.defineProperty(navigator, 'mediaDevices', {
      configurable: true,
      value: { getUserMedia: vi.fn(() => Promise.resolve(fakeStream)) },
    });
    const createUrlSpy = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:voice-1');
    const revokeUrlSpy = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});

    mediaService.uploadImage.mockReturnValue(
      of(mediaAsset('voice-media-1', 'audio/webm', 'https://cdn.local/voice-media-1')),
    );

    const fixture = createPage();
    await fixture.whenStable();

    // Start recording
    (fixture.componentInstance as any).toggleRecording();
    await Promise.resolve();
    await Promise.resolve();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.ig-recording-indicator')).not.toBeNull();
    vi.advanceTimersByTime(4000);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('0:04');

    // Stop recording -> keeps audioPreview alive after upload completes
    (fixture.componentInstance as any).toggleRecording();
    fixture.detectChanges();

    expect(stopTrack).toHaveBeenCalled();
    expect(createUrlSpy).toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('.ig-audio-preview')).not.toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Voice message ready');

    // Send voice message -> sends AUDIO with durationSeconds: 4 (not MEDIA!)
    const textarea = fixture.nativeElement.querySelector('.ig-composer-input') as HTMLTextAreaElement;
    (fixture.componentInstance as any).onSubmitMessage(textarea);
    fixture.detectChanges();

    expect(messaging.sendMessageWs).toHaveBeenCalledWith(
      expect.objectContaining({
        conversationId: CONVERSATION_ID,
        mediaId: 'voice-media-1',
        durationSeconds: 4,
      }),
    );
    expect(revokeUrlSpy).toHaveBeenCalledWith('blob:voice-1');
    expect(recorderInstance.start).toHaveBeenCalled();
    fixture.destroy();
  });

  it('marks WebSocket sends failed on ERROR ACK and reconciles tempId on SENT ACK', async () => {
    wsConnected.set(true);
    const fixture = createPage();
    await fixture.whenStable();

    const ackCallback = messaging.subscribeToAcks.mock.calls[0][0] as (ack: MessageAck) => void;
    const png = new File(['png'], 'photo.png', { type: 'image/png' });
    (fixture.componentInstance as any).onFileSelected({
      target: { files: [png], value: 'photo.png' },
    } as unknown as Event);
    fixture.detectChanges();

    const textarea = fixture.nativeElement.querySelector('.ig-composer-input') as HTMLTextAreaElement;
    (fixture.componentInstance as any).onSubmitMessage(textarea);
    fixture.detectChanges();

    const sentPayload = messaging.sendMessageWs.mock.calls[0][0];
    ackCallback({ tempId: sentPayload.tempId, messageId: null, status: 'ERROR' });
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Not sent');

    // Retry triggers a fresh tempId and SENT ACK clears pending state
    (fixture.nativeElement.querySelector('.ig-msg-retry') as HTMLButtonElement).click();
    fixture.detectChanges();
    const retryPayload = messaging.sendMessageWs.mock.calls[1][0];
    ackCallback({ tempId: retryPayload.tempId, messageId: 'server-media-1', status: 'SENT' });
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).not.toContain('Not sent');
    expect(fixture.nativeElement.textContent).not.toContain('Sending…');
    fixture.destroy();
  });

  it('shows jump-to-latest pill when scrolled up and receiving a new WS message', async () => {
    wsConnected.set(true);
    const fixture = createPage();
    await fixture.whenStable();

    // Simulate user scrolled up far from bottom
    (fixture.componentInstance as any).onMessagesScroll({
      target: { scrollHeight: 1200, scrollTop: 200, clientHeight: 400 },
    } as unknown as Event);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ig-jump-latest')).not.toBeNull();

    const msgCallback = messaging.subscribeToMessages.mock.calls[0][0] as (
      msg: WebSocketMessage,
    ) => void;
    msgCallback({
      id: 'm-ws-1',
      conversationId: CONVERSATION_ID,
      senderId: BOB,
      content: 'Hey while you were reading history',
      type: 'TEXT',
      createdAt: '2026-01-01T10:10:00Z',
      status: 'SENT',
    });
    fixture.detectChanges();

    const jumpBtn = fixture.nativeElement.querySelector('.ig-jump-latest') as HTMLButtonElement;
    expect(jumpBtn.textContent).toContain('1 new message');
    jumpBtn.click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ig-jump-latest')).toBeNull();
    fixture.destroy();
  });

  it('filters inbox by search query, renders rich media previews, and displays peer presence', () => {
    inbox.conversations.set([
      CONVERSATION,
      {
        id: 'conv-audio',
        type: 'DIRECT',
        title: null,
        updatedAt: '2026-01-01T11:00:00Z',
        participantIds: [ALICE, CHARLIE],
        lastMessage: {
          id: 'm-a',
          senderId: CHARLIE,
          content: null,
          messageType: 'AUDIO',
          createdAt: '2026-01-01T11:00:00Z',
        },
        unreadCount: 2,
      },
    ]);
    const fixture = createPage();

    expect(fixture.nativeElement.textContent).toContain('Online now');
    expect(fixture.nativeElement.textContent).toContain('Voice message');

    const searchInput = fixture.nativeElement.querySelector('.ig-inbox-search input') as HTMLInputElement;
    searchInput.value = 'Charlie';
    searchInput.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const rows = fixture.nativeElement.querySelectorAll('.ig-inbox-row');
    expect(rows).toHaveLength(1);
    expect(rows[0].textContent).toContain('Charlie');
  });

  it('opens compose modal, looks up username, surfaces API errors, and closes on Escape', () => {
    const fixture = createPage();

    const newMsgBtn = fixture.nativeElement.querySelector('button[aria-label="New message"]') as HTMLButtonElement;
    newMsgBtn.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.ig-compose-modal')).not.toBeNull();

    // Lookup remote username after debounce
    const input = fixture.nativeElement.querySelector('.ig-compose-search input') as HTMLInputElement;
    input.value = '@charlie';
    input.dispatchEvent(new Event('input'));
    vi.advanceTimersByTime(300);
    fixture.detectChanges();

    expect(authService.resolveUsernameToUuid).toHaveBeenCalledWith('charlie');
    expect(fixture.nativeElement.textContent).toContain('@charlie');

    // API error on startConversation is surfaced cleanly
    messaging.createConversation.mockReturnValueOnce(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 403,
            error: { message: 'You cannot message this user.' },
          }),
      ),
    );
    const composeRow = fixture.nativeElement.querySelector('.ig-compose-row') as HTMLButtonElement;
    composeRow.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.ig-compose-error').textContent).toContain(
      'You cannot message this user.',
    );

    // Escape closes modal
    (fixture.componentInstance as any).onModalKeydown(
      new KeyboardEvent('keydown', { key: 'Escape' }),
    );
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ig-compose-modal')).toBeNull();
  });
});
