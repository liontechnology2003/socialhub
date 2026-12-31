import { DatePipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Observable, finalize, forkJoin } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import { Connection, FollowRequest, FriendRequest, Friendship } from '../../core/api.models';
import { SocialGraphService } from '../../core/social-graph.service';
import { MessagingService } from '../../core/messaging.service';
import { getAvatarTone } from '../../shared/avatar-utils';
import { Icon, IconName } from '../../shared/icon';

type Tab = 'requests' | 'friends' | 'follow-requests' | 'followers' | 'following' | 'blocks';

const VALID_TABS: ReadonlySet<string> = new Set<Tab>([
  'requests',
  'friends',
  'follow-requests',
  'followers',
  'following',
  'blocks',
]);

interface ConnectionsData {
  incomingRequests: FriendRequest[];
  outgoingRequests: FriendRequest[];
  friends: Friendship[];
  followRequests: FollowRequest[];
  followers: Connection[];
  following: Connection[];
  blocks: Connection[];
}

const EMPTY_DATA: ConnectionsData = {
  incomingRequests: [],
  outgoingRequests: [],
  friends: [],
  followRequests: [],
  followers: [],
  following: [],
  blocks: [],
};

@Component({
  selector: 'app-connections',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './connections.html',
  styleUrl: './connections.scss',
})
export class ConnectionsPage {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly social = inject(SocialGraphService);
  private readonly messaging = inject(MessagingService);

  protected readonly avatarTone = getAvatarTone;

  protected readonly loading = signal(true);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly success = signal<string | null>(null);
  protected readonly tab = signal<Tab>('requests');
  protected readonly data = signal<ConnectionsData>(EMPTY_DATA);
  protected readonly filterQuery = signal('');
  protected readonly copiedId = signal<string | null>(null);
  protected readonly confirmRemoveUserId = signal<string | null>(null);

  protected readonly lookupForm = this.fb.nonNullable.group({
    userId: ['', [Validators.required]],
  });

  protected readonly tabs: ReadonlyArray<{ id: Tab; label: string; icon: IconName }> = [
    { id: 'requests', label: 'Friend requests', icon: 'user-plus' },
    { id: 'friends', label: 'Friends', icon: 'user-check' },
    { id: 'follow-requests', label: 'Follow requests', icon: 'clock' },
    { id: 'followers', label: 'Followers', icon: 'users' },
    { id: 'following', label: 'Following', icon: 'eye' },
    { id: 'blocks', label: 'Blocked', icon: 'ban' },
  ];

  protected readonly counts = computed<Record<Tab, number>>(() => {
    const current = this.data();
    return {
      requests: current.incomingRequests.length + current.outgoingRequests.length,
      friends: current.friends.length,
      'follow-requests': current.followRequests.length,
      followers: current.followers.length,
      following: current.following.length,
      blocks: current.blocks.length,
    };
  });

  protected readonly filteredData = computed<ConnectionsData>(() => {
    const query = this.filterQuery().trim().toLowerCase();
    const current = this.data();
    if (!query) {
      return current;
    }
    const matches = (id: string): boolean => id.toLowerCase().includes(query);
    return {
      incomingRequests: current.incomingRequests.filter((r) => matches(r.senderId)),
      outgoingRequests: current.outgoingRequests.filter((r) => matches(r.recipientId)),
      friends: current.friends.filter((f) => matches(f.userId)),
      followRequests: current.followRequests.filter((r) => matches(r.followerId)),
      followers: current.followers.filter((c) => matches(c.userId)),
      following: current.following.filter((c) => matches(c.userId)),
      blocks: current.blocks.filter((c) => matches(c.userId)),
    };
  });

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const requestedTab = params.get('tab');
      if (requestedTab && VALID_TABS.has(requestedTab)) {
        this.tab.set(requestedTab as Tab);
      }
    });
    this.load();
  }

  protected selectTab(nextTab: Tab): void {
    this.tab.set(nextTab);
    this.confirmRemoveUserId.set(null);
    this.filterQuery.set('');
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { tab: nextTab },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  protected refresh(): void {
    if (this.loading() || this.busy()) {
      return;
    }
    this.load();
  }

  protected openUserProfile(): void {
    const userId = this.lookupForm.controls.userId.value.trim();
    if (!userId) {
      this.lookupForm.markAllAsTouched();
      return;
    }
    void this.router.navigate(['/users', userId]);
  }

  protected shortId(id: string): string {
    return id.slice(0, 8);
  }

  protected avatarTag(id: string): string {
    return id.slice(0, 2).toUpperCase();
  }

  protected copyId(id: string): void {
    if (typeof navigator !== 'undefined' && navigator.clipboard) {
      void navigator.clipboard.writeText(id).then(() => {
        this.copiedId.set(id);
        setTimeout(() => {
          if (this.copiedId() === id) {
            this.copiedId.set(null);
          }
        }, 1800);
      });
    }
  }

  protected acceptFriendRequest(requestId: string): void {
    this.runAction(this.social.acceptFriendRequest(requestId), 'Friend request accepted.');
  }

  protected rejectFriendRequest(requestId: string): void {
    this.runAction(this.social.rejectFriendRequest(requestId), 'Friend request rejected.');
  }

  protected cancelFriendRequest(requestId: string): void {
    this.runAction(this.social.cancelFriendRequest(requestId), 'Friend request cancelled.');
  }

  protected askRemoveFriend(userId: string): void {
    this.confirmRemoveUserId.set(userId);
  }

  protected cancelRemoveFriend(): void {
    this.confirmRemoveUserId.set(null);
  }

  protected removeFriend(userId: string): void {
    this.confirmRemoveUserId.set(null);
    this.runAction(this.social.removeFriend(userId), 'Friend removed.');
  }

  protected acceptFollowRequest(requestId: string): void {
    this.runAction(this.social.acceptFollowRequest(requestId), 'Follow request approved.');
  }

  protected rejectFollowRequest(requestId: string): void {
    this.runAction(this.social.rejectFollowRequest(requestId), 'Follow request rejected.');
  }

  protected unblock(userId: string): void {
    this.runAction(this.social.unblock(userId), 'User unblocked.');
  }

  private load(): void {
    this.loading.set(true);
    this.confirmRemoveUserId.set(null);
    forkJoin({
      incoming: this.social.listFriendRequests('incoming', 'PENDING'),
      outgoing: this.social.listFriendRequests('outgoing', 'PENDING'),
      friends: this.social.listFriends(),
      followRequests: this.social.listFollowRequests(),
      followers: this.social.listFollowers(),
      following: this.social.listFollowing(),
      blocks: this.social.listBlocks(),
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: ({ incoming, outgoing, friends, followRequests, followers, following, blocks }) => {
          this.data.set({
            incomingRequests: incoming.items,
            outgoingRequests: outgoing.items,
            friends: friends.items,
            followRequests: followRequests.items,
            followers: followers.items,
            following: following.items,
            blocks: blocks.items,
          });
          this.error.set(null);
        },
        error: (err) => this.error.set(apiErrorMessage(err, 'Unable to load your connections.')),
      });
  }

  private runAction(action$: Observable<unknown>, successMessage: string): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.success.set(null);
    action$.pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => {
        this.success.set(successMessage);
        this.load();
      },
      error: (err) => this.error.set(apiErrorMessage(err, 'The action could not be completed.')),
    });
  }

  protected startConversation(userId: string): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.success.set(null);
    this.messaging.createConversation({ otherUserId: userId }).subscribe({
      next: (conv) => {
        this.success.set('Conversation started.');
        this.busy.set(false);
        void this.router.navigate(['/messages', conv.id]);
      },
      error: (err) => {
        this.error.set(apiErrorMessage(err, 'Could not start conversation.'));
        this.busy.set(false);
      },
    });
  }
}
