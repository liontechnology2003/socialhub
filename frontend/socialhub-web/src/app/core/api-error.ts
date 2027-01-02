import { HttpErrorResponse } from '@angular/common/http';
import { ApiErrorBody } from './api.models';

/** Extracts a human-readable message from an API error response. */
export function apiErrorMessage(error: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return 'Unable to reach MindConnect. Check that the backend is running and try again.';
    }
    const body = error.error as ApiErrorBody | string | null;
    if (typeof body === 'string' && body.trim().length > 0) {
      return body;
    }
    if (body && typeof body === 'object' && body.message) {
      const details = body.details ? Object.values(body.details).filter(Boolean) : [];
      return details.length > 0 ? `${body.message} ${details.join(' ')}` : body.message;
    }
  }
  return fallback;
}
