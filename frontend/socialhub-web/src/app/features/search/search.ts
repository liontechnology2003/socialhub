import { Component, inject, signal, computed, effect } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { debounceTime, distinctUntilChanged, switchMap, catchError, of, tap, finalize } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ProfileService } from '../../core/profile.service';
import { PostService } from '../../core/post.service';
import { AuthService } from '../../core/auth.service';
import { UserSearchResponse, PostSearchResponse } from '../../core/api.models';
import { Icon } from '../../shared/icon';
import { getInitials, getAvatarTone } from '../../shared/avatar-utils';

export type SearchTab = 'people' | 'posts';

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
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;

  protected readonly searchControl = new FormControl('');
  protected readonly activeTab = signal<SearchTab>('people');

  protected readonly users = signal<UserSearchResponse[]>([]);
  protected readonly posts = signal<PostSearchResponse[]>([]);
  protected readonly loadingUsers = signal(false);
  protected readonly loadingPosts = signal(false);
  protected readonly errorUsers = signal<string | null>(null);
  protected readonly errorPosts = signal<string | null>(null);
  protected readonly usersHasMore = signal(false);
  protected readonly postsHasMore = signal(false);
  protected readonly usersCursor = signal<string | null>(null);
  protected readonly postsCursor = signal<string | null>(null);

  protected readonly usersPage = signal(0);
  protected readonly postsPage = signal(0);

  constructor() {
    this.searchControl.valueChanges
      .pipe(
        debounceTime(300),
        distinctUntilChanged(),
        tap(() => {
          this.users.set([]);
          this.posts.set([]);
          this.usersPage.set(0);
          this.postsPage.set(0);
          this.usersCursor.set(null);
          this.postsCursor.set(null);
        }),
        switchMap((query) => this.performSearch(query ?? '')),
        takeUntilDestroyed(),
      )
      .subscribe();
  }

  private performSearch(query: string) {
    if (!query.trim()) {
      this.users.set([]);
      this.posts.set([]);
      return of(null);
    }

    const trimmed = query.trim();

    if (this.activeTab() === 'people') {
      this.loadingUsers.set(true);
      this.errorUsers.set(null);
      return this.profileService.searchUsers(trimmed, 0, 20).pipe(
        tap((res) => {
          this.users.set(res.content);
          this.usersHasMore.set(!res.last);
          this.usersCursor.set(res.last ? null : 'next');
        }),
        catchError((err) => {
          this.errorUsers.set('Failed to search users');
          return of(null);
        }),
        finalize(() => this.loadingUsers.set(false)),
      );
    } else {
      this.loadingPosts.set(true);
      this.errorPosts.set(null);
      return this.postService.searchPosts(trimmed, null, 20).pipe(
        tap((res) => {
          this.posts.set(res.content);
          this.postsHasMore.set(!res.last);
          this.postsCursor.set(res.last ? null : 'next');
        }),
        catchError((err) => {
          this.errorPosts.set('Failed to search posts');
          return of(null);
        }),
        finalize(() => this.loadingPosts.set(false)),
      );
    }
  }

  protected setTab(tab: SearchTab): void {
    if (this.activeTab() === tab) return;
    this.activeTab.set(tab);
    this.searchControl.setValue(this.searchControl.value); // Trigger search for new tab
  }

  protected loadMoreUsers(): void {
    const query = this.searchControl.value?.trim();
    if (!query || this.loadingUsers() || !this.usersHasMore()) return;

    this.loadingUsers.set(true);
    const nextPage = this.usersPage() + 1;
    this.profileService.searchUsers(query, nextPage, 20).pipe(
      tap((res) => {
        this.users.update((current) => [...current, ...res.content]);
        this.usersHasMore.set(!res.last);
        this.usersPage.set(nextPage);
      }),
      catchError(() => {
        this.errorUsers.set('Failed to load more users');
        return of(null);
      }),
      finalize(() => this.loadingUsers.set(false)),
    ).subscribe();
  }

  protected loadMorePosts(): void {
    const query = this.searchControl.value?.trim();
    if (!query || this.loadingPosts() || !this.postsHasMore()) return;

    this.loadingPosts.set(true);
    this.postService.searchPosts(query, this.postsCursor(), 20).pipe(
      tap((res) => {
        this.posts.update((current) => [...current, ...res.content]);
        this.postsHasMore.set(!res.last);
        this.postsCursor.set(res.last ? null : 'next');
      }),
      catchError(() => {
        this.errorPosts.set('Failed to load more posts');
        return of(null);
      }),
      finalize(() => this.loadingPosts.set(false)),
    ).subscribe();
  }

  protected formatPreview(body: string | null): string {
    if (!body) return '';
    return body.length > 150 ? body.substring(0, 150) + '...' : body;
  }

  protected getAudienceClass(audience: string): string {
    return `ig-badge ig-badge--${audience.toLowerCase()}`;
  }
}