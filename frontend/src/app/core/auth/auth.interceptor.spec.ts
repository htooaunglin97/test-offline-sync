import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../http/api-error';
import { apiErrorInterceptor } from '../http/api-error.interceptor';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';

const tick = () => new Promise((resolve) => setTimeout(resolve, 0));

describe('authInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let token: string | null;
  let refreshAccessToken: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    token = 'access-1';
    refreshAccessToken = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([apiErrorInterceptor, authInterceptor])),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: {
            getAccessToken: () => token,
            refreshAccessToken,
          },
        },
      ],
    });
    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('adds the bearer token to API requests and leaves auth endpoints untouched', () => {
    http.get('/api/v1/workspaces').subscribe();
    const workspaces = httpMock.expectOne('/api/v1/workspaces');
    expect(workspaces.request.headers.get('Authorization')).toBe('Bearer access-1');
    workspaces.flush([]);

    http.post('/api/v1/auth/login', {}).subscribe();
    const login = httpMock.expectOne('/api/v1/auth/login');
    expect(login.request.headers.has('Authorization')).toBe(false);
    login.flush({});
  });

  it('refreshes once and replays the request after a 401', async () => {
    refreshAccessToken.mockResolvedValue('access-2');
    let body: unknown;
    http.get('/api/v1/workspaces').subscribe((response) => (body = response));

    const first = httpMock.expectOne('/api/v1/workspaces');
    expect(first.request.headers.get('Authorization')).toBe('Bearer access-1');
    first.flush({ code: 'AUTH_INVALID_TOKEN' }, { status: 401, statusText: 'Unauthorized' });
    await tick();

    const retry = httpMock.expectOne('/api/v1/workspaces');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer access-2');
    retry.flush([{ id: 'workspace-1' }]);

    expect(refreshAccessToken).toHaveBeenCalledTimes(1);
    expect(body).toEqual([{ id: 'workspace-1' }]);
  });

  it('does not refresh again when the replayed request also returns 401', async () => {
    refreshAccessToken.mockResolvedValue('access-2');
    let received: unknown;
    http.get('/api/v1/workspaces').subscribe({ error: (error) => (received = error) });

    httpMock
      .expectOne('/api/v1/workspaces')
      .flush({}, { status: 401, statusText: 'Unauthorized' });
    await tick();

    httpMock.expectOne('/api/v1/workspaces').flush(
      { code: 'AUTH_INVALID_TOKEN', title: 'Invalid authentication token', status: 401, detail: 'Not valid.' },
      { status: 401, statusText: 'Unauthorized' },
    );

    expect(refreshAccessToken).toHaveBeenCalledTimes(1);
    expect(received).toBeInstanceOf(ApiError);
    expect((received as ApiError).code).toBe('AUTH_INVALID_TOKEN');
  });

  it('normalises unreachable-server errors into NETWORK_ERROR', () => {
    let received: unknown;
    http.get('/api/v1/workspaces').subscribe({ error: (error) => (received = error) });

    const request = httpMock.expectOne('/api/v1/workspaces');
    request.error(new ProgressEvent('error'));

    expect(received).toBeInstanceOf(ApiError);
    expect((received as ApiError).status).toBe(0);
    expect((received as ApiError).code).toBe('NETWORK_ERROR');
  });

  it('maps server errors without a problem body to a generic HTTP code', () => {
    let received: unknown;
    http.get('/api/v1/workspaces').subscribe({ error: (error) => (received = error) });

    httpMock
      .expectOne('/api/v1/workspaces')
      .flush({}, { status: 500, statusText: 'Server Error' });

    expect(received).toBeInstanceOf(ApiError);
    expect((received as ApiError).status).toBe(500);
    expect((received as ApiError).code).toBe('HTTP_500');
  });
});
