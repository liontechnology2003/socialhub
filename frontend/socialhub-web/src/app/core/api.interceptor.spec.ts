import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { apiInterceptor } from './api.interceptor';
import { AuthResponse } from './api.models';
import { AuthService } from './auth.service';

const SESSION: AuthResponse = {
  accessToken: 'initial-token',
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

describe('apiInterceptor', () => {
  let client: HttpClient;
  let http: HttpTestingController;
  let auth: AuthService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([apiInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    client = TestBed.inject(HttpClient);
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
  });

  afterEach(() => http.verify());

  function signIn(): void {
    auth.login({ identifier: 'alice', password: 'Str0ng!Passw0rd' }).subscribe();
    http.expectOne('/api/v1/auth/login').flush(SESSION);
  }

  it('adds a bearer token and correlation ID to API requests', () => {
    signIn();
    let body: unknown;
    client.get('/api/v1/me/profile').subscribe((response) => (body = response));

    const request = http.expectOne('/api/v1/me/profile');
    expect(request.request.headers.get('Authorization')).toBe('Bearer initial-token');
    expect(request.request.headers.get('X-Correlation-Id')).toBeTruthy();
    request.flush({ userId: SESSION.user.id });

    expect(body).toEqual({ userId: SESSION.user.id });
  });

  it('refreshes the session and retries once on 401', () => {
    signIn();
    let body: unknown;
    client.get('/api/v1/me/friends').subscribe((response) => (body = response));

    const first = http.expectOne('/api/v1/me/friends');
    first.flush({ code: 'UNAUTHORIZED' }, { status: 401, statusText: 'Unauthorized' });

    const refresh = http.expectOne('/api/v1/auth/refresh');
    expect(refresh.request.method).toBe('POST');
    refresh.flush({ ...SESSION, accessToken: 'fresh-token' });

    const retried = http.expectOne('/api/v1/me/friends');
    expect(retried.request.headers.get('Authorization')).toBe('Bearer fresh-token');
    expect(retried.request.headers.get('X-Retry-After-Refresh')).toBe('true');
    retried.flush({ items: [] });

    expect(body).toEqual({ items: [] });
  });

  it('leaves non-API requests untouched', () => {
    client.get('https://example.test/ping').subscribe();
    const request = http.expectOne('https://example.test/ping');
    expect(request.request.headers.has('X-Correlation-Id')).toBe(false);
    request.flush({});
  });
});
