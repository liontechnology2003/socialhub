import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Connection,
  FollowRelationship,
  FollowRequest,
  FriendRequest,
  FriendRequestStatus,
  Friendship,
  ListResponse,
} from './api.models';

@Injectable({ providedIn: 'root' })
export class SocialGraphService {
  private readonly http = inject(HttpClient);

  // --- Friend requests & friendships -----------------------------------------

  sendFriendRequest(userId: string): Observable<FriendRequest> {
    return this.http.post<FriendRequest>(`/api/v1/users/${encodeURIComponent(userId)}/friend-requests`, {});
  }

  listFriendRequests(
    direction: 'incoming' | 'outgoing' | 'all' = 'all',
    status: FriendRequestStatus = 'PENDING',
  ): Observable<ListResponse<FriendRequest>> {
    const params = new HttpParams().set('direction', direction).set('status', status);
    return this.http.get<ListResponse<FriendRequest>>('/api/v1/me/friend-requests', { params });
  }

  acceptFriendRequest(requestId: string): Observable<Friendship> {
    return this.http.post<Friendship>(`/api/v1/friend-requests/${encodeURIComponent(requestId)}/accept`, {});
  }

  rejectFriendRequest(requestId: string): Observable<void> {
    return this.http.post<void>(`/api/v1/friend-requests/${encodeURIComponent(requestId)}/reject`, {});
  }

  cancelFriendRequest(requestId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/friend-requests/${encodeURIComponent(requestId)}`);
  }

  listFriends(): Observable<ListResponse<Friendship>> {
    return this.http.get<ListResponse<Friendship>>('/api/v1/me/friends');
  }

  removeFriend(userId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/me/friends/${encodeURIComponent(userId)}`);
  }

  // --- Following -------------------------------------------------------------

  follow(userId: string): Observable<FollowRelationship> {
    return this.http.put<FollowRelationship>(`/api/v1/users/${encodeURIComponent(userId)}/follow`, {});
  }

  unfollow(userId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/users/${encodeURIComponent(userId)}/follow`);
  }

  listFollowRequests(): Observable<ListResponse<FollowRequest>> {
    return this.http.get<ListResponse<FollowRequest>>('/api/v1/me/follow-requests');
  }

  acceptFollowRequest(relationshipId: string): Observable<FollowRelationship> {
    return this.http.post<FollowRelationship>(
      `/api/v1/me/follow-requests/${encodeURIComponent(relationshipId)}/accept`,
      {},
    );
  }

  rejectFollowRequest(relationshipId: string): Observable<void> {
    return this.http.post<void>(
      `/api/v1/me/follow-requests/${encodeURIComponent(relationshipId)}/reject`,
      {},
    );
  }

  listFollowers(): Observable<ListResponse<Connection>> {
    return this.http.get<ListResponse<Connection>>('/api/v1/me/followers');
  }

  listFollowing(): Observable<ListResponse<Connection>> {
    return this.http.get<ListResponse<Connection>>('/api/v1/me/following');
  }

  // --- Blocking --------------------------------------------------------------

  block(userId: string): Observable<void> {
    return this.http.put<void>(`/api/v1/users/${encodeURIComponent(userId)}/block`, {});
  }

  unblock(userId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/users/${encodeURIComponent(userId)}/block`);
  }

  listBlocks(): Observable<ListResponse<Connection>> {
    return this.http.get<ListResponse<Connection>>('/api/v1/me/blocks');
  }
}
