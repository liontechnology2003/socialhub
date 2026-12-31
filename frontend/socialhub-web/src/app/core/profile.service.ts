import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AuthResponse,
  MyProfile,
  PrivacySettings,
  PublicProfile,
  UpdatePrivacyRequest,
  UpdateProfileRequest,
} from './api.models';

@Injectable({ providedIn: 'root' })
export class ProfileService {
  private readonly http = inject(HttpClient);

  getMyProfile(): Observable<MyProfile> {
    return this.http.get<MyProfile>('/api/v1/me/profile');
  }

  updateMyProfile(request: UpdateProfileRequest): Observable<MyProfile> {
    return this.http.patch<MyProfile>('/api/v1/me/profile', request);
  }

  getPrivacy(): Observable<PrivacySettings> {
    return this.http.get<PrivacySettings>('/api/v1/me/privacy');
  }

  updatePrivacy(request: UpdatePrivacyRequest): Observable<PrivacySettings> {
    return this.http.patch<PrivacySettings>('/api/v1/me/privacy', request);
  }

  getPublicProfile(userId: string): Observable<PublicProfile> {
    return this.http.get<PublicProfile>(`/api/v1/users/${encodeURIComponent(userId)}`);
  }

  changeUsername(username: string): Observable<MyProfile> {
    return this.http.patch<MyProfile>('/api/v1/auth/me/username', { username });
  }

  changePassword(currentPassword: string, newPassword: string): Observable<AuthResponse> {
    return this.http.patch<AuthResponse>('/api/v1/auth/me/password', { currentPassword, newPassword });
  }

  changeEmail(currentPassword: string, newEmail: string): Observable<MyProfile> {
    return this.http.patch<MyProfile>('/api/v1/auth/me/email', { currentPassword, newEmail });
  }

  /** Checks if a username is available (returns 200 if taken, 404 if available). */
  getPublicProfileByUsername(username: string): Observable<PublicProfile> {
    return this.http.get<PublicProfile>(`/api/v1/users/by-username/${encodeURIComponent(username)}`);
  }
}
