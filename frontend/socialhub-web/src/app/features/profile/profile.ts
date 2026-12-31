import { DatePipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Observable, catchError, forkJoin, map, of, switchMap } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import {
  AccountVisibility,
  MessagePermission,
  MyProfile,
  PostItem,
  PublicProfile,
} from '../../core/api.models';
import { AuthService } from '../../core/auth.service';
import { MessagingService } from '../../core/messaging.service';
import { PostService } from '../../core/post.service';
import { ProfileService } from '../../core/profile.service';
import { SocialGraphService } from '../../core/social-graph.service';
import { getAvatarTone, getInitials } from '../../shared/avatar-utils';
import { Icon } from '../../shared/icon';

interface ProfileViewModel {
  userId: string;
  displayName: string;
  bio: string | null;
  avatarMediaId: string | null;
  coverMediaId: string | null;
  accountVisibility: AccountVisibility;
  restricted: boolean;
  memberSince: string | null;
  messagePermission: MessagePermission | null;
  showActivity: boolean | null;
}

@Component({
  selector: 'app-profile',
  imports: [DatePipe, RouterLink, Icon],
  templateUrl: './profile.html',
  styleUrl: './profile.scss',
})
export class ProfilePage {
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly profileService = inject(ProfileService);
  private readonly postService = inject(PostService);
  private readonly social = inject(SocialGraphService);
  private readonly messaging = inject(MessagingService);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;

  protected readonly userId = signal<string | null>(null);
  protected readonly profile = signal<ProfileViewModel | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly actionError = signal<string | null>(null);
  protected readonly actionSuccess = signal<string | null>(null);
  protected readonly copiedLink = signal(false);
  protected readonly pendingConfirm = signal<'block' | 'remove-friend' | null>(null);

  protected readonly isFriend = signal(false);
  protected readonly isFollowing = signal(false);
  protected readonly followPending = signal(false);
  protected readonly blocked = signal(false);
  protected readonly outgoingRequestId = signal<string | null>(null);

  protected readonly posts = signal<PostItem[]>([]);
  protected readonly friendsCount = signal<number | null>(null);
  protected readonly followersCount = signal<number | null>(null);
  protected readonly loadingPosts = signal(false);
  protected readonly postsNextCursor = signal<string | null>(null);
  protected readonly postsHasMore = signal(false);

  protected readonly isSelf = computed(() => {
    const target = this.userId();
    const current = this.auth.currentUser();
    return target !== null && current !== null && target === current.id;
  });

  /** True on the /profile route and when viewing one's own /users/{id} page. */
  protected readonly showOwnerActions = computed(() => this.userId() === null || this.isSelf());

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const target = params.get('userId');
      this.userId.set(target);
      this.load(target);
    });
  }

  protected messagePermissionLabel(permission: MessagePermission): string {
    switch (permission) {
      case 'EVERYONE':
        return 'Everyone';
      case 'FOLLOWERS':
        return 'Followers only';
      case 'NOBODY':
        return 'Nobody';
    }
  }

  protected copyProfileLink(userId: string): void {
    const origin = typeof window !== 'undefined' ? window.location.origin : '';
    const url = `${origin}/users/${encodeURIComponent(userId)}`;
    if (typeof navigator !== 'undefined' && navigator.clipboard) {
      void navigator.clipboard.writeText(url).then(() => {
        this.copiedLink.set(true);
        setTimeout(() => this.copiedLink.set(false), 2000);
      });
    }
  }

  protected requestConfirm(kind: 'block' | 'remove-friend'): void {
    this.pendingConfirm.set(kind);
  }

  protected cancelConfirm(): void {
    this.pendingConfirm.set(null);
  }

  protected toggleFollow(): void {
    const target = this.userId();
    if (!target || this.busy()) {
      return;
    }
    this.beginAction();
    if (this.isFollowing()) {
      this.social.unfollow(target).subscribe({
        next: () => {
          this.isFollowing.set(false);
          this.finishAction('Unfollowed this account.');
        },
        error: (err) => this.failAction(err),
      });
      return;
    }
    this.social.follow(target).subscribe({
      next: (relationship) => {
        if (relationship.status === 'ACTIVE') {
          this.isFollowing.set(true);
          this.followPending.set(false);
          this.finishAction('Now following.');
        } else {
          this.followPending.set(true);
          this.finishAction('Follow request sent. Waiting for approval.');
        }
      },
      error: (err) => this.failAction(err),
    });
  }

  protected sendOrCancelFriendRequest(): void {
    const target = this.userId();
    if (!target || this.busy()) {
      return;
    }
    this.beginAction();
    const requestId = this.outgoingRequestId();
    if (requestId) {
      this.social.cancelFriendRequest(requestId).subscribe({
        next: () => {
          this.outgoingRequestId.set(null);
          this.finishAction('Friend request cancelled.');
        },
        error: (err) => this.failAction(err),
      });
      return;
    }
    this.social.sendFriendRequest(target).subscribe({
      next: (request) => {
        this.outgoingRequestId.set(request.id);
        this.finishAction('Friend request sent.');
      },
      error: (err) => this.failAction(err),
    });
  }

  protected confirmRemoveFriend(): void {
    const target = this.userId();
    if (!target || this.busy()) {
      return;
    }
    this.pendingConfirm.set(null);
    this.beginAction();
    this.social.removeFriend(target).subscribe({
      next: () => {
        this.isFriend.set(false);
        this.finishAction('Friend removed.');
      },
      error: (err) => this.failAction(err),
    });
  }

  protected unblock(): void {
    const target = this.userId();
    if (!target || this.busy()) {
      return;
    }
    this.beginAction();
    this.social.unblock(target).subscribe({
      next: () => {
        this.blocked.set(false);
        this.finishAction('User unblocked.');
      },
      error: (err) => this.failAction(err),
    });
  }

  protected confirmBlock(): void {
    const target = this.userId();
    if (!target || this.busy()) {
      return;
    }
    this.pendingConfirm.set(null);
    this.beginAction();
    this.social.block(target).subscribe({
      next: () => {
        this.blocked.set(true);
        this.isFriend.set(false);
        this.isFollowing.set(false);
        this.followPending.set(false);
        this.outgoingRequestId.set(null);
        this.finishAction('User blocked. Existing friendship and follow relationships were removed.');
      },
      error: (err) => this.failAction(err),
    });
  }

  protected startConversation(): void {
    const target = this.userId();
    if (!target || this.busy()) {
      return;
    }
    this.beginAction();
    // Resolve username to UUID if needed
    const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    const resolved$ = uuidRegex.test(target)
      ? this.auth.resolveUsernameToUuid(target).pipe(map(uuid => uuid))
      : this.auth.resolveUsernameToUuid(target);
    resolved$.subscribe({
      next: (uuid) => {
        this.messaging.createConversation({ otherUserId: uuid }).subscribe({
          next: (conv) => {
            this.finishAction('Conversation started.');
            void this.router.navigate(['/messages', conv.id]);
          },
          error: (err) => this.failAction(err),
        });
      },
      error: (err) => this.failAction(err),
    });
  }

  private load(target: string | null): void {
    this.loading.set(true);
    this.error.set(null);
    this.profile.set(null);
    this.pendingConfirm.set(null);
    this.copiedLink.set(false);
    this.resetActions();
    this.resetRelationships();

    const request$: Observable<PublicProfile | MyProfile> = target
      ? this.resolveAndLoadProfile(target)
      : this.profileService.getMyProfile();

    request$.subscribe({
      next: (profile) => {
        this.profile.set(this.toViewModel(profile));
        this.loading.set(false);
        if (this.auth.isAuthenticated()) {
          this.loadPosts(profile.userId);
          if (!target || this.showOwnerActions()) {
            this.loadOwnStats();
          }
        }
        if (target && this.auth.isAuthenticated() && !this.isSelf()) {
          this.loadRelationships(target);
        }
      },
      error: (err) => {
        this.error.set(apiErrorMessage(err, 'Unable to load this profile.'));
        this.loading.set(false);
      },
    });
  }

  /** Resolves a username to UUID if needed, then loads the public profile. */
  private resolveAndLoadProfile(target: string): Observable<PublicProfile> {
    // Check if target is already a UUID
    const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (uuidRegex.test(target)) {
      return this.profileService.getPublicProfile(target);
    }
    // Resolve username to UUID first
    return this.auth.resolveUsernameToUuid(target).pipe(
      switchMap((uuid) => this.profileService.getPublicProfile(uuid)),
    );
  }

  protected loadMorePosts(): void {
    const p = this.profile();
    const cursor = this.postsNextCursor();
    if (!p || !cursor || this.loadingPosts()) {
      return;
    }
    this.loadPosts(p.userId, cursor);
  }

  private loadOwnStats(): void {
    this.friendsCount.set(null);
    this.followersCount.set(null);
    forkJoin({
      friends: this.social.listFriends().pipe(catchError(() => of({ items: [] }))),
      followers: this.social.listFollowers().pipe(catchError(() => of({ items: [] }))),
    }).subscribe(({ friends, followers }) => {
      this.friendsCount.set(friends.items.length);
      this.followersCount.set(followers.items.length);
    });
  }

  private loadPosts(authorId: string, cursor?: string | null): void {
    this.loadingPosts.set(true);
    this.postService.listByAuthor(authorId, cursor, 10).subscribe({
      next: (page) => {
        this.posts.update((existing) => (cursor ? [...existing, ...page.items] : page.items));
        this.postsNextCursor.set(page.nextCursor);
        this.postsHasMore.set(page.hasMore);
        this.loadingPosts.set(false);
      },
      error: () => {
        this.loadingPosts.set(false);
      },
    });
  }

  private loadRelationships(targetId: string): void {
    forkJoin({
      friends: this.social.listFriends(),
      following: this.social.listFollowing(),
      blocks: this.social.listBlocks(),
      requests: this.social.listFriendRequests('outgoing', 'PENDING'),
    }).subscribe({
      next: ({ friends, following, blocks, requests }) => {
        this.isFriend.set(friends.items.some((item) => item.userId === targetId));
        this.isFollowing.set(following.items.some((item) => item.userId === targetId));
        this.blocked.set(blocks.items.some((item) => item.userId === targetId));
        const pending = requests.items.find((item) => item.recipientId === targetId);
        this.outgoingRequestId.set(pending ? pending.id : null);
      },
      // Relationship state is best-effort; action errors are surfaced separately.
      error: () => undefined,
    });
  }

  private toViewModel(profile: PublicProfile | MyProfile): ProfileViewModel {
    return {
      userId: profile.userId,
      displayName: profile.displayName,
      bio: profile.bio,
      avatarMediaId: profile.avatarMediaId,
      coverMediaId: profile.coverMediaId,
      accountVisibility: profile.accountVisibility,
      restricted: 'restricted' in profile ? profile.restricted : false,
      memberSince: 'createdAt' in profile ? profile.createdAt : null,
      messagePermission: 'messagePermission' in profile ? profile.messagePermission : null,
      showActivity: 'showActivity' in profile ? profile.showActivity : null,
    };
  }

  private resetRelationships(): void {
    this.isFriend.set(false);
    this.isFollowing.set(false);
    this.followPending.set(false);
    this.blocked.set(false);
    this.outgoingRequestId.set(null);
    this.posts.set([]);
    this.postsNextCursor.set(null);
    this.postsHasMore.set(false);
  }

  private resetActions(): void {
    this.actionError.set(null);
    this.actionSuccess.set(null);
  }

  private beginAction(): void {
    this.busy.set(true);
    this.resetActions();
  }

  private finishAction(message: string): void {
    this.busy.set(false);
    this.actionSuccess.set(message);
  }

  private failAction(err: unknown): void {
    this.busy.set(false);
    this.actionError.set(apiErrorMessage(err, 'The action could not be completed.'));
  }
}
