import { DatePipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Observable, forkJoin } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import { AccountVisibility, MyProfile, PublicProfile } from '../../core/api.models';
import { AuthService } from '../../core/auth.service';
import { ProfileService } from '../../core/profile.service';
import { SocialGraphService } from '../../core/social-graph.service';

interface ProfileViewModel {
  userId: string;
  displayName: string;
  bio: string | null;
  avatarMediaId: string | null;
  coverMediaId: string | null;
  accountVisibility: AccountVisibility;
  restricted: boolean;
  memberSince: string | null;
}

@Component({
  selector: 'app-profile',
  imports: [DatePipe, RouterLink],
  templateUrl: './profile.html',
  styleUrl: './profile.scss',
})
export class ProfilePage {
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly auth = inject(AuthService);
  private readonly profileService = inject(ProfileService);
  private readonly social = inject(SocialGraphService);

  protected readonly userId = signal<string | null>(null);
  protected readonly profile = signal<ProfileViewModel | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly actionError = signal<string | null>(null);
  protected readonly actionSuccess = signal<string | null>(null);

  protected readonly isFriend = signal(false);
  protected readonly isFollowing = signal(false);
  protected readonly followPending = signal(false);
  protected readonly blocked = signal(false);
  protected readonly outgoingRequestId = signal<string | null>(null);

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

  protected initials(name: string): string {
    const parts = name.trim().split(/\s+/).filter(Boolean);
    const letters = parts.slice(0, 2).map((part) => part.charAt(0).toUpperCase()).join('');
    return letters || '?';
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
          this.finishAction('Unfollowed.');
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

  protected toggleFriend(): void {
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
    if (this.isFriend()) {
      this.social.removeFriend(target).subscribe({
        next: () => {
          this.isFriend.set(false);
          this.finishAction('Friend removed.');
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

  protected toggleBlock(): void {
    const target = this.userId();
    if (!target || this.busy()) {
      return;
    }
    this.beginAction();
    if (this.blocked()) {
      this.social.unblock(target).subscribe({
        next: () => {
          this.blocked.set(false);
          this.finishAction('Unblocked.');
        },
        error: (err) => this.failAction(err),
      });
      return;
    }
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

  private load(target: string | null): void {
    this.loading.set(true);
    this.error.set(null);
    this.profile.set(null);
    this.resetActions();
    this.resetRelationships();

    const request$: Observable<PublicProfile | MyProfile> = target
      ? this.profileService.getPublicProfile(target)
      : this.profileService.getMyProfile();

    request$.subscribe({
      next: (profile) => {
        this.profile.set(this.toViewModel(profile));
        this.loading.set(false);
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
    };
  }

  private resetRelationships(): void {
    this.isFriend.set(false);
    this.isFollowing.set(false);
    this.followPending.set(false);
    this.blocked.set(false);
    this.outgoingRequestId.set(null);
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
