import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AuthService } from './auth.service';
import { MessagingService } from './messaging.service';
import { WebSocketService } from './websocket.service';
import { MessagingInboxService } from './messaging-inbox.service';
import { ConversationSummary, WebSocketMessage } from './api.models';

const ALICE = '11111111-1111-1111-1111-111111111111';
const BOB = '22222222-2222-2222-2222-222222222222';

describe('MessagingInboxService', () => {
  let isAuthenticated: ReturnType<typeof signal<boolean>>;
  let wsConnected: ReturnType<typeof signal<boolean>>;
  let wsSubscribe: ReturnType<typeof vi.fn>;
  let listConversations: ReturnType<typeof vi.fn>;
  let service: MessagingInboxService;

  const baseConversations: ConversationSummary[] = [
    {
      id: 'conv-1',
      type: 'DIRECT',
      title: null,
      updatedAt: '2026-01-01T10:00:00Z',
      participantIds: [ALICE, BOB],
      lastMessage: null,
      unreadCount: 1,
    },
    {
      id: 'conv-2',
      type: 'DIRECT',
      title: null,
      updatedAt: '2026-01-01T09:00:00Z',
      participantIds: [ALICE, '33333333-3333-3333-3333-333333333333'],
      lastMessage: null,
      unreadCount: 0,
    },
  ];

  beforeEach(() => {
    isAuthenticated = signal(true);
    wsConnected = signal(false);
    wsSubscribe = vi.fn(() => vi.fn());
    listConversations = vi.fn(() => of(baseConversations));

    TestBed.configureTestingModule({
      providers: [
        {
          provide: AuthService,
          useValue: {
            isAuthenticated,
            currentUser: signal({ id: ALICE }),
          },
        },
        {
          provide: MessagingService,
          useValue: { listConversations },
        },
        {
          provide: WebSocketService,
          useValue: {
            isConnected: wsConnected,
            subscribe: wsSubscribe,
          },
        },
      ],
    });

    service = TestBed.inject(MessagingInboxService);
    TestBed.flushEffects();
  });

  it('loads conversations on auth and computes unreadTotal', () => {
    expect(service.conversations()).toHaveLength(2);
    expect(service.unreadTotal()).toBe(1);
  });

  it('increments unreadCount for inactive conversation and re-sorts on WS message', () => {
    wsConnected.set(true);
    TestBed.flushEffects();

    const wsCallback = wsSubscribe.mock.calls[0][1] as (msg: WebSocketMessage) => void;
    wsCallback({
      id: 'm-10',
      conversationId: 'conv-2',
      senderId: BOB,
      content: 'ping',
      type: 'TEXT',
      createdAt: '2026-01-01T12:00:00Z',
      status: 'SENT',
    });

    expect(service.conversations()[0].id).toBe('conv-2');
    expect(service.conversations()[0].unreadCount).toBe(1);
    expect(service.conversations()[0].lastMessage?.content).toBe('ping');
    expect(service.unreadTotal()).toBe(2);
  });

  it('does not increment unreadCount for own messages or the active conversation', () => {
    wsConnected.set(true);
    TestBed.flushEffects();
    const wsCallback = wsSubscribe.mock.calls[0][1] as (msg: WebSocketMessage) => void;

    service.setActiveConversation('conv-2');
    wsCallback({
      id: 'm-11',
      conversationId: 'conv-2',
      senderId: BOB,
      content: 'hi active',
      type: 'TEXT',
      createdAt: '2026-01-01T12:01:00Z',
      status: 'SENT',
    });
    expect(service.conversations().find((c) => c.id === 'conv-2')?.unreadCount).toBe(0);

    service.setActiveConversation(null);
    wsCallback({
      id: 'm-12',
      conversationId: 'conv-2',
      senderId: ALICE,
      content: 'my own msg',
      type: 'TEXT',
      createdAt: '2026-01-01T12:02:00Z',
      status: 'SENT',
    });
    expect(service.conversations().find((c) => c.id === 'conv-2')?.unreadCount).toBe(0);
  });

  it('refreshes conversations when a WS message arrives for an unknown conversation', () => {
    wsConnected.set(true);
    TestBed.flushEffects();
    const callsBefore = listConversations.mock.calls.length;

    const wsCallback = wsSubscribe.mock.calls[0][1] as (msg: WebSocketMessage) => void;
    wsCallback({
      id: 'm-new',
      conversationId: 'conv-brand-new',
      senderId: BOB,
      content: 'first message',
      type: 'TEXT',
      createdAt: '2026-01-01T12:05:00Z',
      status: 'SENT',
    });

    expect(listConversations).toHaveBeenCalledTimes(callsBefore + 1);
  });
});
