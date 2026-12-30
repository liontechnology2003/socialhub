import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CreateStoryRequest,
  StoryFeedResponse,
  StoryItem,
  StoryViewResponse,
} from './api.models';

@Injectable({ providedIn: 'root' })
export class StoryService {
  private readonly http = inject(HttpClient);

  getFeed(): Observable<StoryFeedResponse> {
    return this.http.get<StoryFeedResponse>('/api/v1/stories/feed');
  }

  publish(request: CreateStoryRequest): Observable<StoryItem> {
    return this.http.post<StoryItem>('/api/v1/stories', request);
  }

  recordView(storyId: string): Observable<StoryViewResponse> {
    return this.http.post<StoryViewResponse>(
      `/api/v1/stories/${encodeURIComponent(storyId)}/views`,
      {},
    );
  }

  deleteStory(storyId: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/stories/${encodeURIComponent(storyId)}`);
  }
}
