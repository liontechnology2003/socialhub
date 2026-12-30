import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthResponse } from './api.models';
import { AuthService } from './auth.service';

const SESSION: AuthResponse = {
  accessToken: 'token-123',
  tokenType: 'Bearer',
  expiresIn: 900,
  user: {
    id: '11111111-1111-1111-1111-111111111111',
    email: 'alice@example.com',
    username: 'alice',
    status: 'ACTIVE',
    createdAt: '2026-01-01T00:00:00Z',
  },
};

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('stores the access token and user after login', () => {
    let received: AuthResponse | undefined;
    service.login({ identifier: 'alice', password: 'Str0ng!Passw0rd' }).subscribe((response) => {
      received = response;
    });

    const request = http.expectOne('/api/v1/auth/login');
    expect(request.request.method).toBe('POST');
    expect(request.request.withCredentials).toBe(true);
    request.flush(SESSION);

    expect(received).toEqual(SESSION);
    expect(service.token()).toBe('token-123');
    expect(service.currentUser()?.username).toBe('alice');
    expect(service.isAuthenticated()).toBe(true);
  });

  it('clears the session when restoring from an invalid refresh cookie fails', () => {
    let result: AuthResponse | null | undefined;
    service.restoreSession().subscribe((response) => {
      result = response;
    });

    const request = http.expectOne('/api/v1/auth/refresh');
    expect(request.request.method).toBe('POST');
    expect(request.request.withCredentials).toBe(true);
    request.flush(
      { code: 'INVALID_REFRESH_TOKEN', message: 'Refresh token is missing or invalid.' },
      { status: 401, statusText: 'Unauthorized' },
    );

    expect(result).toBeNull();
    expect(service.token()).toBeNull();
    expect(service.isAuthenticated()).toBe(false);
  });

  it('shares a single refresh request between concurrent callers', () => {
    const results: Array<AuthResponse | null> = [];
    service.refreshSession().subscribe((response) => results.push(response));
    service.refreshSession().subscribe((response) => results.push(response));

    const requests = http.match('/api/v1/auth/refresh');
    expect(requests.length).toBe(1);
    requests[0].flush(SESSION);

    expect(results.length).toBe(2);
    expect(results[0]?.accessToken).toBe('token-123');
    expect(service.token()).toBe('token-123');
  });
});
