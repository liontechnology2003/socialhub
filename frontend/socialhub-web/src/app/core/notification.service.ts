import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal, computed, effect } from '@angular/core';
import { Observable, catchError, of } from 'rxjs';
import {
  MarkReadRequest,
  Notification,
  NotificationPageResponse,
  UnreadCount,
  NotificationWsResponse,
  MarkNotificationReadWsResponse,
  MarkAllNotificationsReadWsResponse,
} from './api.models';
import { WebSocketService } from './websocket.service';

/** Client for the notifications REST API with WebSocket real-time updates. */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);
  private readonly ws = inject(WebSocketService);

  // State
  private readonly _unreadCount = signal(0);
  private readonly _notifications = signal<Notification[]>([]);
  private readonly _loading = signal(false);

  readonly unreadCount = computed(() => this._unreadCount());
  readonly notifications = computed(() => this._notifications());
  readonly loading = computed(() => this._loading());
  readonly wsConnected = this.ws.notificationsConnected;

  constructor() {
    // Subscribe to WebSocket events when connected
    effect(() => {
      if (this.ws.notificationsConnected()) {
        this.setupWebSocketSubscriptions();
      } else {
        this.teardownWebSocketSubscriptions();
      }
    });

    // Initial load of unread count
    this.refreshUnreadCount();
  }

  private wsSubscriptions: (() => void)[] = [];

  private setupWebSocketSubscriptions(): void {
    this.teardownWebSocketSubscriptions();

    // Subscribe to new notifications
    this.wsSubscriptions.push(
      this.ws.subscribe<NotificationWsResponse>('/user/queue/notifications', (msg) => {
        this.handleNewNotification(msg);
      }, 'notifications')
    );

    // Subscribe to mark read acknowledgments
    this.wsSubscriptions.push(
      this.ws.subscribe<MarkNotificationReadWsResponse>('/user/queue/notifications.ack', (ack) => {
        this.handleMarkReadAck(ack);
      }, 'notifications')
    );
  }

  private teardownWebSocketSubscriptions(): void {
    for (const unsub of this.wsSubscriptions) {
      unsub();
    }
    this.wsSubscriptions = [];
  }

  private handleNewNotification(msg: NotificationWsResponse): void {
    const notification: Notification = {
      id: msg.id,
      type: msg.type as Notification['type'],
      title: msg.title,
      content: msg.content,
      relatedEntityType: msg.relatedEntityType,
      relatedEntityId: msg.relatedEntityId,
      read: msg.read,
      createdAt: msg.createdAt,
      readAt: null,
    };

    // Add to notifications list
    this._notifications.update((list) => [notification, ...list]);

    // Increment unread count if not read
    if (!msg.read) {
      this._unreadCount.update((count) => count + 1);
    }

    // Show toast notification (could be handled by a separate service)
    this.showToast(notification);
  }

  private handleMarkReadAck(ack: MarkNotificationReadWsResponse | MarkAllNotificationsReadWsResponse): void {
    if ('count' in ack) {
      // Mark all read response
      this._unreadCount.set(0);
      this._notifications.update((list) =>
        list.map((n) => ({ ...n, read: true, readAt: new Date().toISOString() }))
      );
    } else if (ack.success) {
      // Single mark read response
      this._notifications.update((list) =>
        list.map((n) =>
          n.id === ack.notificationId ? { ...n, read: true, readAt: new Date().toISOString() } : n
        )
      );
      this._unreadCount.update((count) => Math.max(0, count - 1));
    }
  }

  private showToast(notification: Notification): void {
    // Dispatch custom event for toast component to handle
    window.dispatchEvent(
      new CustomEvent('notification:new', { detail: notification })
    );
  }

  /** Refresh unread count immediately (e.g., on navigation). */
  refreshUnreadCount(): void {
    this.http.get<UnreadCount>('/api/v1/notifications/unread-count').pipe(
      catchError(() => of({ count: this._unreadCount() })),
    ).subscribe((res) => this._unreadCount.set(res.count));
  }

  list(page = 0, size = 20): Observable<NotificationPageResponse> {
    const params = new HttpParams()
      .set('page', page)
      .set('size', size)
      .set('sort', 'createdAt,desc');
    return this.http.get<NotificationPageResponse>('/api/v1/notifications', { params });
  }

  getUnreadCount(): Observable<UnreadCount> {
    return this.http.get<UnreadCount>('/api/v1/notifications/unread-count');
  }

  get(id: string): Observable<Notification> {
    return this.http.get<Notification>(`/api/v1/notifications/${encodeURIComponent(id)}`);
  }

  markRead(id: string, read = true): Observable<Notification> {
    const body: MarkReadRequest = { read };
    return this.http.patch<Notification>(
      `/api/v1/notifications/${encodeURIComponent(id)}/read`,
      body,
    );
  }

  markAllRead(): Observable<number> {
    return this.http.patch<number>('/api/v1/notifications/read-all', {});
  }

  /** Mark notification as read via WebSocket (for real-time UI). */
  markReadWs(id: string): void {
    this.ws.send('/app/notifications.markRead', { notificationId: id }, 'notifications');
  }

  /** Mark all notifications as read via WebSocket. */
  markAllReadWs(): void {
    this.ws.send('/app/notifications.markAllRead', {}, 'notifications');
  }
}
