import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

const CORRELATION_HEADER = 'X-Correlation-Id';
const RETRY_HEADER = 'X-Retry-After-Refresh';

/** Adds correlation IDs, bearer tokens and transparent refresh-on-401 for API calls. */
export const apiInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith('/api/')) {
    return next(request);
  }

  const auth = inject(AuthService);
  const router = inject(Router);
  const isAuthEndpoint = request.url.startsWith('/api/v1/auth/');
  const isUsernameChange = request.url.includes('/me/username') && request.method === 'PATCH';
  const isPasswordChange = request.url.includes('/me/password') && request.method === 'PATCH';
  const isEmailChange = request.url.includes('/me/email') && request.method === 'PATCH';
  const token = auth.token();

  const headers: Record<string, string> = { [CORRELATION_HEADER]: correlationId() };
  const isSelfAuthChange = isUsernameChange || isPasswordChange || isEmailChange;
  if (token && (!isAuthEndpoint || isSelfAuthChange)) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  return next(request.clone({ setHeaders: headers })).pipe(
    catchError((error: unknown) => {
      const isUnauthorized = error instanceof HttpErrorResponse && error.status === 401;
      const alreadyRetried = request.headers.has(RETRY_HEADER);
      if (!isUnauthorized || (isAuthEndpoint && !isSelfAuthChange) || alreadyRetried) {
        return throwError(() => error);
      }
      return auth.refreshSession().pipe(
        switchMap((session) => {
          if (!session) {
            void router.navigate(['/login'], { queryParams: { returnUrl: router.url } });
            return throwError(() => error);
          }
          const retried = request.clone({
            setHeaders: {
              [CORRELATION_HEADER]: correlationId(),
              [RETRY_HEADER]: 'true',
              Authorization: `Bearer ${session.accessToken}`,
            },
          });
          return next(retried);
        }),
      );
    }),
  );
};

function correlationId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `web-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}
