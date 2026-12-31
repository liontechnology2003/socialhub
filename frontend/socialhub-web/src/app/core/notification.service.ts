import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal, computed, effect } from '@angular/core';
import { Observable, interval, startWith, switchMap, catchError, of } from 'rxjs';
import {
  MarkReadRequest,
  Notification,
  NotificationPageResponse,
  UnreadCount,
} from './api.models';

/** Client for the notifications REST API with polling for unread count. */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly http = inject(HttpClient);

  // Polling state
  private readonly _unreadCount = signal(0);
  private readonly _pollingEnabled = signal(true);
  readonly unreadCount = computed(() => this._unreadCount());

  constructor() {
    // Start polling immediately
    this.startPolling();
  }

  private startPolling(): void {
    interval(30000) // 30 seconds
      .pipe(
        startWith(0),
        switchMap(() => {
          if (!this._pollingEnabled()) return of({ count: 0 });
          return this.http.get<UnreadCount>('/api/v1/notifications/unread-count').pipe(
            catchError(() => of({ count: this._unreadCount() })),
          );
        }),
      )
      .subscribe((res) => this._unreadCount.set(res.count));
  }

  /** Refresh unread count immediately (e.g., on navigation). */
  refreshUnreadCount(): void {
    this.http.get<UnreadCount>('/api/v1/notifications/unread-count').pipe(
      catchError(() => of({ count: this._unreadCount() })),
    ).subscribe((res) => this._unreadCount.set(res.count));
  }

  /** Enable/disable polling (e.g., when tab is hidden). */
  setPollingEnabled(enabled: boolean): void {
    this._pollingEnabled.set(enabled);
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
}