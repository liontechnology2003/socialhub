import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CommentItem,
  CreatePostRequest,
  PageResponse,
  PostItem,
  PostSearchResponse,
  ReactionResponse,
  ReactionType,
  ReportResourceType,
  ReportResponse,
  ShareResponse,
  UpdatePostRequest,
} from './api.models';

@Injectable({ providedIn: 'root' })
export class PostService {
  private readonly http = inject(HttpClient);

  createPost(request: CreatePostRequest): Observable<PostItem> {
    return this.http.post<PostItem>('/api/v1/posts', request);
  }

  listByAuthor(authorId: string, cursor?: string | null, limit = 10): Observable<PageResponse<PostItem>> {
    let params = new HttpParams().set('authorId', authorId).set('limit', String(limit));
    if (cursor) {
      params = params.set('cursor', cursor);
    }
    return this.http.get<PageResponse<PostItem>>('/api/v1/posts', { params });
  }

  getPost(postId: string): Observable<PostItem> {
    return this.http.get<PostItem>(`/api/v1/posts/${encodeURIComponent(postId)}`);
  }

  updatePost(postId: string, request: UpdatePostRequest): Observable<PostItem> {
    return this.http.patch<PostItem>(`/api/v1/posts/${encodeURIComponent(postId)}`, request);
  }

  deletePost(postId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/posts/${encodeURIComponent(postId)}`);
  }

  setReaction(postId: string, type: ReactionType): Observable<ReactionResponse> {
    return this.http.put<ReactionResponse>(
      `/api/v1/posts/${encodeURIComponent(postId)}/reactions/me`,
      { type },
    );
  }

  removeReaction(postId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/posts/${encodeURIComponent(postId)}/reactions/me`);
  }

  addComment(postId: string, body: string, parentCommentId?: string | null): Observable<CommentItem> {
    return this.http.post<CommentItem>(`/api/v1/posts/${encodeURIComponent(postId)}/comments`, {
      body,
      parentCommentId: parentCommentId ?? null,
    });
  }

  updateComment(commentId: string, body: string): Observable<CommentItem> {
    return this.http.patch<CommentItem>(`/api/v1/comments/${encodeURIComponent(commentId)}`, {
      body,
    });
  }

  deleteComment(commentId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/comments/${encodeURIComponent(commentId)}`);
  }

  sharePost(postId: string, message?: string | null): Observable<ShareResponse> {
    return this.http.post<ShareResponse>(`/api/v1/posts/${encodeURIComponent(postId)}/shares`, {
      message: message ?? null,
    });
  }

  report(
    resourceType: ReportResourceType,
    resourceId: string,
    reason: string,
  ): Observable<ReportResponse> {
    return this.http.post<ReportResponse>('/api/v1/reports', {
      resourceType,
      resourceId,
      reason,
    });
  }

  /** Search posts by content (full-text search). */
  searchPosts(
    query: string,
    cursor: string | null,
    limit = 20,
  ): Observable<PageResponse<PostSearchResponse>> {
    let params = new HttpParams().set('q', query).set('limit', String(limit));
    if (cursor) {
      params = params.set('cursor', cursor);
    }
    return this.http.get<PageResponse<PostSearchResponse>>('/api/v1/posts/search', { params });
  }
}
