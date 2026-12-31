import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ConversationResponse,
  ConversationSummary,
  CreateConversationRequest,
  MessageItem,
  MessagePageResponse,
  SendMessageRequest,
} from './api.models';

/** Client for the messaging REST API. */
@Injectable({ providedIn: 'root' })
export class MessagingService {
  private readonly http = inject(HttpClient);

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
}