import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, finalize, of, shareReplay, tap, switchMap } from 'rxjs';
import { AuthResponse, LoginRequest, RegisterRequest, UserSummary } from './api.models';

/**
 * Holds the authenticated session. The access token lives in memory only; the
 * refresh token is an HttpOnly cookie managed by the browser.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly accessToken = signal<string | null>(null);
  private readonly user = signal<UserSummary | null>(null);
  private refreshInFlight: Observable<AuthResponse | null> | null = null;

  readonly currentUser = this.user.asReadonly();
  readonly isAuthenticated = computed(() => this.user() !== null);

  token(): string | null {
    return this.accessToken();
  }

  register(request: RegisterRequest): Observable<UserSummary> {
    return this.http.post<UserSummary>('/api/v1/auth/register', request);
  }

  login(request: LoginRequest): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>('/api/v1/auth/login', request, { withCredentials: true })
      .pipe(tap((response) => this.setSession(response)));
  }

  /** Attempts to restore a session from the HttpOnly refresh cookie. */
  restoreSession(): Observable<AuthResponse | null> {
    return this.refreshSession();
  }

  /**
   * Rotates the refresh token and stores the new access token. Concurrent
   * callers share a single in-flight request.
   */
  refreshSession(): Observable<AuthResponse | null> {
    if (this.refreshInFlight) {
      return this.refreshInFlight;
    }
    this.refreshInFlight = this.http
      .post<AuthResponse>('/api/v1/auth/refresh', {}, { withCredentials: true })
      .pipe(
        tap((response) => this.setSession(response)),
        catchError(() => {
          this.clearSession();
          return of(null);
        }),
        finalize(() => {
          this.refreshInFlight = null;
        }),
        shareReplay(1),
      );
    return this.refreshInFlight;
  }

  logout(): void {
    this.http
      .post<void>('/api/v1/auth/logout', {}, { withCredentials: true })
      .pipe(
        catchError(() => of(undefined)),
        finalize(() => {
          this.clearSession();
          void this.router.navigate(['/login']);
        }),
      )
      .subscribe();
  }

  private setSession(response: AuthResponse): void {
    this.accessToken.set(response.accessToken);
    this.user.set(response.user);
  }

  /** Updates the user profile (e.g., after email change). */
  setUser(user: UserSummary): void {
    this.user.set(user);
  }

  /** Sets a new session (e.g., after password change). */
  setSessionPublic(response: AuthResponse): void {
    this.setSession(response);
  }

  private clearSession(): void {
    this.accessToken.set(null);
    this.user.set(null);
  }

  /** Resolves a username to a user UUID. Returns the UUID if found. */
  resolveUsernameToUuid(username: string): Observable<string> {
    return this.http.get<string>(
      `/api/v1/auth/users/by-username/${encodeURIComponent(username)}`,
    );
  }
}
