import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MessageCursorResponse, ReadReceipt, TypingIndicator } from './api.models';
import { MessagingService } from './messaging.service';
import { WebSocketService } from './websocket.service';

describe('MessagingService', () => {
  let service: MessagingService;
  let http: HttpTestingController;
  let send: ReturnType<typeof vi.fn>;
  let subscribe: ReturnType<typeof vi.fn>;
  const isConnected = signal(false);

  beforeEach(() => {
    send = vi.fn();
    subscribe = vi.fn((_destination: string, _callback: (message: unknown) => void) => vi.fn());

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: WebSocketService,
          useValue: { isConnected, send, subscribe },
        },
      ],
    });
    service = TestBed.inject(MessagingService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('requests cursor-paginated history with before/limit params', () => {
    let result: MessageCursorResponse | undefined;
    service.listMessagesCursor('conv-1', 'cursor-1', 2).subscribe((page) => (result = page));

    const request = http.expectOne(
      (req) => req.url === '/api/v1/conversations/conv-1/messages/cursor',
    );
    expect(request.request.params.get('limit')).toBe('2');
    expect(request.request.params.get('before')).toBe('cursor-1');
    request.flush({ items: [], nextCursor: 'cursor-2' });

    expect(result?.nextCursor).toBe('cursor-2');
  });

  it('omits before for the first cursor page', () => {
    service.listMessagesCursor('conv-1').subscribe();

    const request = http.expectOne(
      (req) => req.url === '/api/v1/conversations/conv-1/messages/cursor',
    );
    expect(request.request.params.get('limit')).toBe('50');
    expect(request.request.params.has('before')).toBe(false);
    request.flush({ items: [], nextCursor: null });
  });

  it('subscribes to typing and read-receipt destinations', () => {
    const typing: TypingIndicator[] = [];
    const receipts: ReadReceipt[] = [];
    service.subscribeToTyping('conv-1', (indicator) => typing.push(indicator));
    service.subscribeToReadReceipts('conv-1', (receipt) => receipts.push(receipt));

    expect(subscribe).toHaveBeenNthCalledWith(
      1,
      '/topic/conversation.conv-1.typing',
      expect.any(Function),
    );
    expect(subscribe).toHaveBeenNthCalledWith(
      2,
      '/topic/conversation.conv-1.read',
      expect.any(Function),
    );

    const typingCallback = subscribe.mock.calls[0][1] as (message: TypingIndicator) => void;
    const receiptCallback = subscribe.mock.calls[1][1] as (message: ReadReceipt) => void;
    typingCallback({
      conversationId: 'conv-1',
      userId: 'bob',
      username: 'bob',
      isTyping: true,
    });
    receiptCallback({
      conversationId: 'conv-1',
      userId: 'bob',
      messageId: 'm-1',
      readAt: '2026-01-01T00:00:00Z',
    });

    expect(typing).toHaveLength(1);
    expect(typing[0].isTyping).toBe(true);
    expect(receipts).toHaveLength(1);
    expect(receipts[0].messageId).toBe('m-1');
  });

  it('sends typing and mark-read frames with the expected payloads', () => {
    service.sendTyping('conv-1', true);
    service.markReadWs('conv-1', 'm-1');

    expect(send).toHaveBeenNthCalledWith(1, '/app/chat.typing', {
      conversationId: 'conv-1',
      isTyping: true,
    });
    expect(send).toHaveBeenNthCalledWith(2, '/app/chat.read', {
      conversationId: 'conv-1',
      messageId: 'm-1',
    });
  });
});
