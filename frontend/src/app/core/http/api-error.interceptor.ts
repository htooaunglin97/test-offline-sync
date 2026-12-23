import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { catchError, throwError } from 'rxjs';
import { ApiError } from './api-error';

/**
 * Converts failed HTTP responses into {@link ApiError}. Registered as the outermost interceptor
 * so every caller (components, services, and the auth interceptor's refresh flow) sees one error
 * shape, while the auth interceptor still works with raw HttpErrorResponse status codes.
 */
export const apiErrorInterceptor: HttpInterceptorFn = (req, next) =>
  next(req).pipe(
    catchError((error: unknown) =>
      throwError(() => (error instanceof HttpErrorResponse ? ApiError.from(error) : error)),
    ),
  );
