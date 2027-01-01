import { CommonModule } from '@angular/common';
import { Component, effect, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, finalize, of } from 'rxjs';
import { NotificationService } from '../../core/notification.service';
import { Notification, NotificationPageResponse, NotificationType } from '../../core/api.models';
import { Icon } from '../../shared/icon';
import { formatRelativeTime, getNotificationIcon, getInitials, getAvatarTone } from '../../shared/avatar-utils';

@Component({
  selector: 'app-notifications',
  standalone: true,
  imports: [CommonModule, Icon],
  templateUrl: './notifications.html',
  styleUrl: './notifications.scss',
})
export class NotificationsPage {
  private readonly router = inject(Router);
  private readonly notifications = inject(NotificationService);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;
  protected readonly formatRelativeTime = formatRelativeTime;
  protected readonly getNotificationIcon = getNotificationIcon;

  // Use the service's unread count, refreshed over HTTP and WebSocket events.
  protected readonly unreadCount = this.notifications.unreadCount;

  protected readonly list = signal<Notification[]>([]);
  protected readonly loading = signal(false);
  protected readonly loadingMore = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly page = signal(0);
  protected readonly hasMore = signal(true);

  constructor() {
    this.loadPage(0);

    effect(() => {
      const incoming = this.notifications.notifications();
      if (incoming.length === 0) return;
      this.list.update((current) => {
        const knownIds = new Set(current.map((notification) => notification.id));
        return [
          ...incoming.filter((notification) => !knownIds.has(notification.id)),
          ...current,
        ];
      });
    });

    // Refresh unread count on navigation
    this.router.events.pipe(takeUntilDestroyed()).subscribe(() => {
      this.notifications.refreshUnreadCount();
    });
  }

  private loadPage(page: number, append = false): void {
    if (this.loading() || (append && this.loadingMore())) return;
    if (append) this.loadingMore.set(true);
    else this.loading.set(true);
    this.error.set(null);

    this.notifications.list(page, 20).pipe(
      finalize(() => {
        if (append) this.loadingMore.set(false);
        else this.loading.set(false);
      }),
      catchError(() => {
        this.error.set('Could not load notifications.');
        return of(null);
      }),
    ).subscribe((res) => {
      if (!res) return;
      const items = res.content;
      this.list.update((current) => (append ? [...current, ...items] : items));
      this.page.set(page);
      this.hasMore.set(page < res.totalPages - 1);
    });
  }

  protected loadMore(): void {
    if (this.loadingMore() || !this.hasMore()) return;
    this.loadPage(this.page() + 1, true);
  }

  protected onNotificationClick(notification: Notification): void {
    if (!notification.read) {
      this.markRead(notification);
    }
    this.navigateToRelated(notification);
  }

  private markRead(notification: Notification): void {
    this.notifications.markRead(notification.id).subscribe({
      next: (updated) => {
        this.list.update((current) => current.map((n) => (n.id === notification.id ? updated : n)));
        this.notifications.refreshUnreadCount();
      },
      error: () => {},
    });
  }

  protected markAllRead(): void {
    this.notifications.markAllRead().subscribe({
      next: () => {
        this.list.update((current) => current.map((n) => ({ ...n, read: true })));
        this.notifications.refreshUnreadCount();
      },
      error: () => {},
    });
  }

  private navigateToRelated(notification: Notification): void {
    const { relatedEntityType, relatedEntityId } = notification;
    if (!relatedEntityType || !relatedEntityId) return;

    switch (relatedEntityType) {
      case 'CONVERSATION':
        this.router.navigate(['/messages', relatedEntityId]);
        break;
      case 'POST':
        this.router.navigate(['/posts', relatedEntityId]);
        break;
      case 'USER':
        this.router.navigate(['/users', relatedEntityId]);
        break;
      case 'STORY':
        // Stories are viewed from the home story strip; there is no standalone story route.
        this.router.navigate(['/']);
        break;
    }
  }

  protected getNotificationIconName(type: NotificationType): string {
    return getNotificationIcon(type);
  }

  protected getNotificationClass(type: NotificationType): string {
    const base = 'ig-notification';
    switch (type) {
      case 'FRIEND_REQUEST':
        return `${base} ig-notification--friend-request`;
      case 'FOLLOW':
        return `${base} ig-notification--follow`;
      case 'LIKE':
        return `${base} ig-notification--like`;
      case 'COMMENT':
        return `${base} ig-notification--comment`;
      case 'MESSAGE':
        return `${base} ig-notification--message`;
      case 'STORY':
        return `${base} ig-notification--story`;
      case 'WELCOME':
        return `${base} ig-notification--welcome`;
      default:
        return base;
    }
  }
}
