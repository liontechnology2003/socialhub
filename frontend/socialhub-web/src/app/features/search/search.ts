import { Component, DestroyRef, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, debounceTime, distinctUntilChanged, finalize, of } from 'rxjs';
import { ProfileService } from '../../core/profile.service';
import { PostService } from '../../core/post.service';
import { MediaService } from '../../core/media.service';
import { PostSearchResponse, UserSearchResponse } from '../../core/api.models';
import { Icon } from '../../shared/icon';
import { getInitials, getAvatarTone } from '../../shared/avatar-utils';

export type SearchTab = 'people' | 'posts';

const PAGE_SIZE = 20;

@Component({
  selector: 'app-search',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterModule, Icon],
  templateUrl: './search.html',
  styleUrl: './search.scss',
})
export class SearchPage {
  private readonly profileService = inject(ProfileService);
  private readonly postService = inject(PostService);
  private readonly mediaService = inject(MediaService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;

  protected readonly searchControl = new FormControl('', { nonNullable: true });
  protected readonly activeTab = signal<SearchTab>('people');
  protected readonly query = signal('');

  protected readonly users = signal<UserSearchResponse[]>([]);
  protected readonly posts = signal<PostSearchResponse[]>([]);
  protected readonly loadingUsers = signal(false);
  protected readonly loadingPosts = signal(false);
  protected readonly errorUsers = signal<string | null>(null);
  protected readonly errorPosts = signal<string | null>(null);
  protected readonly usersHasMore = signal(false);
  protected readonly postsHasMore = signal(false);
  protected readonly mediaUrls = signal<Record<string, string>>({});

  private usersPage = 0;
  private postsCursor: string | null = null;
  private usersQuery: string | null = null;
  private postsQuery: string | null = null;
  private usersRequestToken = 0;
  private postsRequestToken = 0;
  private readonly requestedMedia = new Set<string>();

  constructor() {
    this.searchControl.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => this.applyQuery(value));
  }

  private applyQuery(raw: string): void {
    const trimmed = (raw ?? '').trim();
    this.query.set(trimmed);
    this.resetResults();
    if (!trimmed) {
      return;
    }
    this.loadActiveTab();
  }

  private resetResults(): void {
    this.usersRequestToken++;
    this.postsRequestToken++;
    this.users.set([]);
    this.posts.set([]);
    this.loadingUsers.set(false);
    this.loadingPosts.set(false);
    this.errorUsers.set(null);
    this.errorPosts.set(null);
    this.usersHasMore.set(false);
    this.postsHasMore.set(false);
    this.usersPage = 0;
    this.postsCursor = null;
    this.usersQuery = null;
    this.postsQuery = null;
  }

  private loadActiveTab(): void {
    const query = this.query();
    if (!query) {
      return;
    }
    if (this.activeTab() === 'people') {
      if (this.usersQuery !== query) {
        this.loadUsers(0, false);
      }
    } else if (this.postsQuery !== query) {
      this.loadPosts(null, false);
    }
  }

  protected setTab(tab: SearchTab): void {
    if (this.activeTab() === tab) {
      return;
    }
    this.activeTab.set(tab);
    this.loadActiveTab();
  }

  protected clearSearch(): void {
    this.searchControl.setValue('', { emitEvent: false });
    this.applyQuery('');
  }

  protected retryActiveTab(): void {
    const query = this.query();
    if (!query) {
      return;
    }
    if (this.activeTab() === 'people') {
      this.usersQuery = null;
      this.loadUsers(0, false);
    } else {
      this.postsQuery = null;
      this.loadPosts(null, false);
    }
  }

  private loadUsers(page: number, append: boolean): void {
    const query = this.query();
    if (!query) {
      return;
    }
    const token = ++this.usersRequestToken;
    this.loadingUsers.set(true);
    this.errorUsers.set(null);
    this.profileService
      .searchUsers(query, page, PAGE_SIZE)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError(() => {
          if (token === this.usersRequestToken) {
            this.errorUsers.set(append ? 'Failed to load more users' : 'Failed to search users');
          }
          return of(null);
        }),
        finalize(() => {
          if (token === this.usersRequestToken) {
            this.loadingUsers.set(false);
          }
        }),
      )
      .subscribe((res) => {
        if (!res || token !== this.usersRequestToken || query !== this.query()) {
          return;
        }
        this.users.update((current) => (append ? [...current, ...res.content] : res.content));
        this.usersHasMore.set(!res.last);
        this.usersPage = page;
        this.usersQuery = query;
        this.resolveAvatars(res.content.map((user) => user.avatarMediaId));
      });
  }

  private loadPosts(cursor: string | null, append: boolean): void {
    const query = this.query();
    if (!query) {
      return;
    }
    const token = ++this.postsRequestToken;
    this.loadingPosts.set(true);
    this.errorPosts.set(null);
    this.postService
      .searchPosts(query, cursor, PAGE_SIZE)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError(() => {
          if (token === this.postsRequestToken) {
            this.errorPosts.set(append ? 'Failed to load more posts' : 'Failed to search posts');
          }
          return of(null);
        }),
        finalize(() => {
          if (token === this.postsRequestToken) {
            this.loadingPosts.set(false);
          }
        }),
      )
      .subscribe((res) => {
        if (!res || token !== this.postsRequestToken || query !== this.query()) {
          return;
        }
        this.posts.update((current) => (append ? [...current, ...res.items] : res.items));
        this.postsHasMore.set(res.hasMore);
        this.postsCursor = res.nextCursor;
        this.postsQuery = query;
        this.resolveAvatars(res.items.map((post) => post.authorAvatarMediaId));
      });
  }

  protected loadMoreUsers(): void {
    if (!this.query() || this.loadingUsers() || !this.usersHasMore()) {
      return;
    }
    this.loadUsers(this.usersPage + 1, true);
  }

  protected loadMorePosts(): void {
    if (!this.query() || this.loadingPosts() || !this.postsHasMore() || !this.postsCursor) {
      return;
    }
    this.loadPosts(this.postsCursor, true);
  }

  private resolveAvatars(mediaIds: Array<string | null | undefined>): void {
    const missing = Array.from(
      new Set(
        mediaIds.filter(
          (id): id is string => !!id && !this.requestedMedia.has(id) && !this.mediaUrls()[id],
        ),
      ),
    );
    for (const mediaId of missing) {
      this.requestedMedia.add(mediaId);
      this.mediaService
        .getMedia(mediaId)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: (asset) => {
            if (asset.url) {
              this.mediaUrls.update((urls) => ({ ...urls, [mediaId]: asset.url! }));
            }
          },
          error: () => {
            this.requestedMedia.delete(mediaId);
          },
        });
    }
  }

  protected avatarUrl(mediaId: string | null | undefined): string | null {
    return mediaId ? (this.mediaUrls()[mediaId] ?? null) : null;
  }

  protected formatPreview(body: string | null): string {
    if (!body) {
      return '';
    }
    return body.length > 150 ? body.substring(0, 150) + '...' : body;
  }
}
