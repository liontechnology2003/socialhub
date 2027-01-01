import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { WebSocketService } from './websocket.service';
import {
  ConversationResponse,
  ConversationSummary,
  CreateConversationRequest,
  MessageCursorResponse,
  MessageItem,
  MessagePageResponse,
  SendMessageRequest,
  SendMessageWsRequest,
  WebSocketMessage,
  MessageAck,
  TypingIndicator,
  MarkReadWsRequest,
  ReadReceipt,
} from './api.models';

/** Client for the messaging REST API with WebSocket real-time support. */
@Injectable({ providedIn: 'root' })
export class MessagingService {
  private readonly http = inject(HttpClient);
  private readonly ws = inject(WebSocketService);
  readonly wsConnected = this.ws.isConnected;

  listConversations(): Observable<ConversationSummary[]> {
    return this.http.get<ConversationSummary[]>('/api/v1/conversations');
  }

  createConversation(request: CreateConversationRequest): Observable<ConversationResponse> {
    return this.http.post<ConversationResponse>('/api/v1/conversations', request);
  }

  getConversation(conversationId: string): Observable<ConversationResponse> {
    return this.http.get<ConversationResponse>(`/api/v1/conversations/${encodeURIComponent(conversationId)}`);
  }

  listMessages(conversationId: string, page = 0, size = 50): Observable<MessagePageResponse> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<MessagePageResponse>(
      `/api/v1/conversations/${encodeURIComponent(conversationId)}/messages`,
      { params },
    );
  }

  /** Cursor-based history, newest-first. Pass the previous nextCursor as `before`. */
  listMessagesCursor(
    conversationId: string,
    before: string | null = null,
    limit = 50,
  ): Observable<MessageCursorResponse> {
    let params = new HttpParams().set('limit', limit);
    if (before) {
      params = params.set('before', before);
    }
    return this.http.get<MessageCursorResponse>(
      `/api/v1/conversations/${encodeURIComponent(conversationId)}/messages/cursor`,
      { params },
    );
  }

  getMessagesSince(conversationId: string, after: string): Observable<MessageItem[]> {
    const params = new HttpParams().set('after', after);
    return this.http.get<MessageItem[]>(
      `/api/v1/conversations/${encodeURIComponent(conversationId)}/messages/since`,
      { params },
    );
  }

  sendMessage(conversationId: string, request: SendMessageRequest): Observable<MessageItem> {
    return this.http.post<MessageItem>(
      `/api/v1/conversations/${encodeURIComponent(conversationId)}/messages`,
      request,
    );
  }

  markRead(conversationId: string, messageId: string): Observable<void> {
    return this.http.patch<void>(
      `/api/v1/conversations/${encodeURIComponent(conversationId)}/messages/${encodeURIComponent(messageId)}/read`,
      {},
    );
  }

  // ===== WebSocket methods =====

  /** Send a message via WebSocket for real-time delivery. */
  sendMessageWs(request: SendMessageWsRequest): void {
    this.ws.send('/app/chat.sendMessage', request);
  }

  /** Join a conversation (subscribe to its topic). */
  joinConversation(conversationId: string): void {
    this.ws.send('/app/chat.join', { conversationId });
  }

  /** Leave a conversation. */
  leaveConversation(conversationId: string): void {
    this.ws.send('/app/chat.leave', { conversationId });
  }

  /** Send typing indicator. */
  sendTyping(conversationId: string, isTyping: boolean): void {
    this.ws.send('/app/chat.typing', { conversationId, isTyping });
  }

  /** Mark messages as read via WebSocket (latest visible message when omitted). */
  markReadWs(conversationId: string, messageId?: string | null): void {
    const request: MarkReadWsRequest = { conversationId, messageId: messageId ?? null };
    this.ws.send('/app/chat.read', request);
  }

  /** Subscribe to conversation messages. Returns unsubscribe function. */
  subscribeToConversation(
    conversationId: string,
    callback: (message: WebSocketMessage) => void,
  ): () => void {
    return this.ws.subscribe(`/topic/conversation.${conversationId}`, callback);
  }

  /** Subscribe to typing indicators for a conversation. */
  subscribeToTyping(conversationId: string, callback: (indicator: TypingIndicator) => void): () => void {
    return this.ws.subscribe(`/topic/conversation.${conversationId}.typing`, callback);
  }

  /** Subscribe to read receipts for a conversation. */
  subscribeToReadReceipts(conversationId: string, callback: (receipt: ReadReceipt) => void): () => void {
    return this.ws.subscribe(`/topic/conversation.${conversationId}.read`, callback);
  }

  /** Subscribe to cross-conversation message updates. */
  subscribeToMessages(callback: (message: WebSocketMessage) => void): () => void {
    return this.ws.subscribe('/user/queue/messages', callback);
  }

  /** Subscribe to message acknowledgments. */
  subscribeToAcks(callback: (ack: MessageAck) => void): () => void {
    return this.ws.subscribe('/user/queue/messages.ack', callback);
  }
}
