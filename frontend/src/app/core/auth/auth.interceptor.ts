import {
  HttpContextToken,
  HttpErrorResponse,
  HttpInterceptorFn,
} from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

const AUTH_RETRIED = new HttpContextToken<boolean>(() => false);

const AUTH_ENDPOINTS = [
  '/api/v1/auth/register',
  '/api/v1/auth/login',
  '/api/v1/auth/refresh',
  '/api/v1/auth/logout',
];

function isAuthEndpoint(url: string): boolean {
  return AUTH_ENDPOINTS.some((path) => url === path || url.startsWith(`${path}?`));
}

/**
 * Adds the in-memory bearer token to API requests. On a 401 from a protected API endpoint it
 * refreshes the access token once (through AuthService's single-flight refresh) and replays the
 * request with the new token. A retried request that still returns 401 is not refreshed again.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith('/api/') || isAuthEndpoint(req.url)) {
    return next(req);
  }

  const auth = inject(AuthService);
  const token = auth.getAccessToken();
  const request = token
    ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : req;

  return next(request).pipe(
    catchError((error: unknown) => {
      if (
        !(error instanceof HttpErrorResponse) ||
        error.status !== 401 ||
        req.context.get(AUTH_RETRIED)
      ) {
        return throwError(() => error);
      }

      return from(auth.refreshAccessToken()).pipe(
        switchMap((newToken) =>
          next(
            req.clone({
              setHeaders: { Authorization: `Bearer ${newToken}` },
              context: req.context.set(AUTH_RETRIED, true),
            }),
          ),
        ),
      );
    }),
  );
};
