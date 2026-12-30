import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable, finalize, forkJoin } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import { Connection, FollowRequest, FriendRequest, Friendship } from '../../core/api.models';
import { SocialGraphService } from '../../core/social-graph.service';

type Tab = 'requests' | 'friends' | 'follow-requests' | 'followers' | 'following' | 'blocks';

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
  imports: [DatePipe, RouterLink],
  templateUrl: './connections.html',
  styleUrl: './connections.scss',
})
export class ConnectionsPage {
  private readonly social = inject(SocialGraphService);

  protected readonly loading = signal(true);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly success = signal<string | null>(null);
  protected readonly tab = signal<Tab>('requests');
  protected readonly data = signal<ConnectionsData>(EMPTY_DATA);

  protected readonly tabs: ReadonlyArray<{ id: Tab; label: string }> = [
    { id: 'requests', label: 'Friend requests' },
    { id: 'friends', label: 'Friends' },
    { id: 'follow-requests', label: 'Follow requests' },
    { id: 'followers', label: 'Followers' },
    { id: 'following', label: 'Following' },
    { id: 'blocks', label: 'Blocked' },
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

  constructor() {
    this.load();
  }

  protected shortId(id: string): string {
    return id.slice(0, 8);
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

  protected removeFriend(userId: string): void {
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
}
