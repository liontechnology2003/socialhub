import { DatePipe } from '@angular/common';
import { Component, effect, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { MyProfile, PostItem, StoryItem } from '../../core/api.models';
import { AuthService } from '../../core/auth.service';
import { FeedService } from '../../core/feed.service';
import { PostService } from '../../core/post.service';
import { ProfileService } from '../../core/profile.service';
import { SocialGraphService } from '../../core/social-graph.service';
import { StoryService } from '../../core/story.service';
import { getAvatarTone, getInitials } from '../../shared/avatar-utils';
import { Icon } from '../../shared/icon';

interface HomeSummary {
  profile: MyProfile | null;
  friendsCount: number;
  followersCount: number;
  pendingCount: number;
}

@Component({
  selector: 'app-home',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class Home {
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);
  private readonly profileService = inject(ProfileService);
  private readonly social = inject(SocialGraphService);
  private readonly feedService = inject(FeedService);
  private readonly storyService = inject(StoryService);
  private readonly postService = inject(PostService);

  protected readonly liking = signal<Record<string, boolean>>({});

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;

  protected readonly summary = signal<HomeSummary | null>(null);
  protected readonly loadingSummary = signal(false);
  protected readonly stories = signal<StoryItem[]>([]);
  protected readonly activeStory = signal<StoryItem | null>(null);
  protected readonly feedPosts = signal<PostItem[]>([]);
  protected readonly loadingFeed = signal(false);
  protected readonly feedCursor = signal<string | null>(null);
  protected readonly feedHasMore = signal(false);

  protected readonly lookupForm = this.fb.nonNullable.group({
    userId: ['', [Validators.required]],
  });

  constructor() {
    effect(() => {
      if (this.auth.isAuthenticated()) {
        this.loadSummary();
        this.loadStories();
        this.loadFeed();
      } else {
        this.summary.set(null);
        this.stories.set([]);
        this.activeStory.set(null);
        this.feedPosts.set([]);
        this.feedCursor.set(null);
        this.feedHasMore.set(false);
      }
    });
  }

  protected openUserProfile(): void {
    const userId = this.lookupForm.controls.userId.value.trim();
    if (!userId) {
      this.lookupForm.markAllAsTouched();
      return;
    }
    void this.router.navigate(['/users', userId]);
  }

  protected openStory(story: StoryItem): void {
    this.activeStory.set(story);
    if (!story.viewedByViewer) {
      this.storyService.recordView(story.id).subscribe({
        next: (view) => {
          this.stories.update((list) =>
            list.map((item) =>
              item.id === story.id
                ? { ...item, viewedByViewer: true, viewCount: view.viewCount }
                : item,
            ),
          );
          this.activeStory.update((current) =>
            current && current.id === story.id
              ? { ...current, viewedByViewer: true, viewCount: view.viewCount }
              : current,
          );
        },
        error: () => undefined,
      });
    }
  }

  protected closeStory(): void {
    this.activeStory.set(null);
  }

  protected deleteStory(storyId: string): void {
    this.storyService.deleteStory(storyId).subscribe({
      next: () => {
        this.stories.update((list) => list.filter((item) => item.id !== storyId));
        if (this.activeStory()?.id === storyId) {
          this.activeStory.set(null);
        }
      },
      error: () => undefined,
    });
  }

  protected toggleLike(post: PostItem, event: Event): void {
    event.preventDefault();
    event.stopPropagation();
    if (this.liking()[post.id]) {
      return;
    }
    this.liking.update((state) => ({ ...state, [post.id]: true }));
    const stopLiking = () => this.liking.update((state) => ({ ...state, [post.id]: false }));

    if (post.viewerReaction !== null) {
      this.postService.removeReaction(post.id).subscribe({
        next: () => {
          this.feedPosts.update((list) =>
            list.map((item) =>
              item.id === post.id
                ? {
                    ...item,
                    viewerReaction: null,
                    reactionCount: Math.max(0, item.reactionCount - 1),
                  }
                : item,
            ),
          );
          stopLiking();
        },
        error: stopLiking,
      });
      return;
    }

    this.postService.setReaction(post.id, 'LIKE').subscribe({
      next: (result) => {
        this.feedPosts.update((list) =>
          list.map((item) =>
            item.id === post.id
              ? {
                  ...item,
                  viewerReaction: 'LIKE',
                  reactionCount: result.reactionCount,
                  reactionCounts: result.reactionCounts,
                }
              : item,
          ),
        );
        stopLiking();
      },
      error: stopLiking,
    });
  }

  protected loadMoreFeed(): void {
    const cursor = this.feedCursor();
    if (!cursor || this.loadingFeed()) {
      return;
    }
    this.loadFeed(cursor);
  }

  private loadStories(): void {
    this.storyService
      .getFeed()
      .pipe(catchError(() => of({ items: [] })))
      .subscribe((res) => this.stories.set(res.items));
  }

  private loadFeed(cursor?: string | null): void {
    this.loadingFeed.set(true);
    this.feedService
      .getFeed(cursor, 20)
      .pipe(catchError(() => of({ items: [], nextCursor: null, hasMore: false })))
      .subscribe((page) => {
        this.feedPosts.update((existing) => (cursor ? [...existing, ...page.items] : page.items));
        this.feedCursor.set(page.nextCursor);
        this.feedHasMore.set(page.hasMore);
        this.loadingFeed.set(false);
      });
  }

  private loadSummary(): void {
    this.loadingSummary.set(true);
    forkJoin({
      profile: this.profileService.getMyProfile().pipe(catchError(() => of(null))),
      friends: this.social.listFriends().pipe(catchError(() => of({ items: [] }))),
      followers: this.social.listFollowers().pipe(catchError(() => of({ items: [] }))),
      incoming: this.social
        .listFriendRequests('incoming', 'PENDING')
        .pipe(catchError(() => of({ items: [] }))),
      followRequests: this.social.listFollowRequests().pipe(catchError(() => of({ items: [] }))),
    }).subscribe({
      next: ({ profile, friends, followers, incoming, followRequests }) => {
        this.summary.set({
          profile,
          friendsCount: friends.items.length,
          followersCount: followers.items.length,
          pendingCount: incoming.items.length + followRequests.items.length,
        });
        this.loadingSummary.set(false);
      },
      error: () => {
        this.loadingSummary.set(false);
      },
    });
  }
}
