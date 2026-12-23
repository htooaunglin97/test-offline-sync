import { HttpErrorResponse } from '@angular/common/http';

export interface ApiFieldError {
  field: string;
  message: string;
}

export interface ApiProblem {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  code?: string;
  timestamp?: string;
  errors?: ApiFieldError[];
}

/**
 * Normalised error surfaced to callers after an HTTP request fails. `code` is the stable
 * machine-readable code from the backend problem response (or NETWORK_ERROR when the server
 * could not be reached).
 */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly fieldErrors: readonly ApiFieldError[] = [],
  ) {
    super(message);
    this.name = 'ApiError';
  }

  static from(error: HttpErrorResponse): ApiError {
    if (error.status === 0) {
      return new ApiError(
        0,
        'NETWORK_ERROR',
        'Unable to reach the server. Check your connection and try again.',
      );
    }

    const body = (typeof error.error === 'object' && error.error !== null ? error.error : null) as ApiProblem | null;
    const code = typeof body?.code === 'string' ? body.code : `HTTP_${error.status}`;
    const message =
      typeof body?.detail === 'string' && body.detail.trim()
        ? body.detail
        : typeof body?.title === 'string'
          ? body.title
          : 'The request could not be completed.';
    const fieldErrors = Array.isArray(body?.errors)
      ? body.errors.filter(
          (item): item is ApiFieldError =>
            typeof item?.field === 'string' && typeof item?.message === 'string',
        )
      : [];

    return new ApiError(error.status, code, message, fieldErrors);
  }
}
