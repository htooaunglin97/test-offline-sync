import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { ApiError } from '../http/api-error';
import { apiErrorInterceptor } from '../http/api-error.interceptor';
import { AuthResponse, Device, User, Workspace } from './auth.models';
import { AuthService } from './auth.service';
import { DeviceIdentityService } from './device-identity.service';

const user: User = { id: 'user-1', email: 'alice@example.com', displayName: 'Alice' };

const device: Device = {
  id: 'device-1',
  name: 'Test browser',
  platform: 'test',
  appVersion: '0.1.0',
  status: 'ACTIVE',
  createdAt: '2026-01-01T00:00:00Z',
  lastSeenAt: '2026-01-01T00:00:00Z',
  revokedAt: null,
};

const authResponse: AuthResponse = {
  accessToken: 'access-1',
  tokenType: 'Bearer',
  expiresInSeconds: 900,
  user,
  device,
};

const workspaces: Workspace[] = [
  {
    id: 'workspace-1',
    name: "Alice's workspace",
    ownerUserId: 'user-1',
    role: 'OWNER',
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  },
];

const tick = () => new Promise((resolve) => setTimeout(resolve, 0));

describe('AuthService', () => {
  let service: AuthService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([apiErrorInterceptor])),
        provideHttpClientTesting(),
        {
          provide: DeviceIdentityService,
          useValue: {
            getInstallId: () => 'install-1',
            getDeviceInfo: () => ({
              deviceName: 'Test browser',
              platform: 'test',
              appVersion: '0.1.0',
            }),
          },
        },
      ],
    });
    service = TestBed.inject(AuthService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    clearSessionHint();
  });

  function setSessionHint(): void {
    document.cookie = 'fieldsync_session=1; path=/';
  }

  function clearSessionHint(): void {
    document.cookie = 'fieldsync_session=; Max-Age=0; path=/';
  }

  async function signIn(): Promise<void> {
    const promise = service.login({ email: 'alice@example.com', password: 'secret-password' });
    const login = httpMock.expectOne('/api/v1/auth/login');
    login.flush(authResponse);
    await tick();
    httpMock.expectOne('/api/v1/workspaces').flush(workspaces);
    await promise;
  }

  it('signs in with device metadata and loads the workspace list', async () => {
    const promise = service.login({ email: 'alice@example.com', password: 'secret-password' });

    const login = httpMock.expectOne('/api/v1/auth/login');
    expect(login.request.method).toBe('POST');
    expect(login.request.body).toEqual({
      email: 'alice@example.com',
      password: 'secret-password',
      installId: 'install-1',
      deviceName: 'Test browser',
      platform: 'test',
      appVersion: '0.1.0',
    });
    login.flush(authResponse);

    await tick();
    httpMock.expectOne('/api/v1/workspaces').flush(workspaces);
    await promise;

    expect(service.user()).toEqual(user);
    expect(service.workspaces()).toEqual(workspaces);
    expect(service.getAccessToken()).toBe('access-1');
    expect(service.isAuthenticated()).toBe(true);
  });

  it('registers an account and loads its initial workspace', async () => {
    const promise = service.register({
      email: 'alice@example.com',
      password: 'secret-password',
      displayName: 'Alice',
    });

    const register = httpMock.expectOne('/api/v1/auth/register');
    expect(register.request.body).toEqual({
      email: 'alice@example.com',
      password: 'secret-password',
      displayName: 'Alice',
      installId: 'install-1',
      deviceName: 'Test browser',
      platform: 'test',
      appVersion: '0.1.0',
    });
    register.flush(authResponse);

    await tick();
    httpMock.expectOne('/api/v1/workspaces').flush(workspaces);
    await promise;

    expect(service.user()).toEqual(user);
    expect(service.isAuthenticated()).toBe(true);
    expect(service.workspaces()).toHaveLength(1);
  });

  it('shares one refresh request between concurrent callers', async () => {
    const first = service.refreshAccessToken();
    const second = service.refreshAccessToken();
    expect(second).toBe(first);

    const refresh = httpMock.expectOne('/api/v1/auth/refresh');
    expect(refresh.request.method).toBe('POST');
    expect(refresh.request.withCredentials).toBe(true);
    refresh.flush({ accessToken: 'access-2', tokenType: 'Bearer', expiresInSeconds: 900 });

    await expect(first).resolves.toBe('access-2');
    await expect(second).resolves.toBe('access-2');
    expect(service.getAccessToken()).toBe('access-2');
  });

  it('clears the session when a refresh is rejected', async () => {
    await signIn();

    const refreshPromise = service.refreshAccessToken();
    const refresh = httpMock.expectOne('/api/v1/auth/refresh');
    refresh.flush(
      { code: 'AUTH_REFRESH_REUSED', title: 'Refresh token reuse detected', status: 401, detail: 'Sign in again.' },
      { status: 401, statusText: 'Unauthorized' },
    );

    await refreshPromise.catch((error: unknown) => {
      expect(error).toBeInstanceOf(ApiError);
      expect((error as ApiError).status).toBe(401);
    });
    expect(service.isAuthenticated()).toBe(false);
    expect(service.user()).toBeNull();
    expect(service.workspaces()).toEqual([]);
    expect(service.getAccessToken()).toBeNull();
  });

  it('restores a session after priming CSRF for the refresh cookie', async () => {
    setSessionHint();
    const restore = service.restoreSession();

    httpMock.expectOne('/api/v1/auth/csrf').flush(null, { status: 204, statusText: 'No Content' });
    await tick();

    httpMock
      .expectOne('/api/v1/auth/refresh')
      .flush({ accessToken: 'access-2', tokenType: 'Bearer', expiresInSeconds: 900 });
    await tick();

    httpMock.expectOne('/api/v1/users/me').flush(user);
    httpMock.expectOne('/api/v1/workspaces').flush(workspaces);
    await restore;

    expect(service.user()).toEqual(user);
    expect(service.workspaces()).toEqual(workspaces);
    expect(service.isAuthenticated()).toBe(true);
  });

  it('does not probe the server when there is no session hint cookie', async () => {
    clearSessionHint();

    await service.restoreSession();

    expect(service.isAuthenticated()).toBe(false);
    expect(service.user()).toBeNull();
    httpMock.expectNone(() => true);
  });

  it('stays signed out when the session hint exists but the refresh session is rejected', async () => {
    setSessionHint();
    const restore = service.restoreSession();

    httpMock.expectOne('/api/v1/auth/csrf').flush(null, { status: 204, statusText: 'No Content' });
    await tick();

    httpMock.expectOne('/api/v1/auth/refresh').flush(
      { code: 'AUTH_REFRESH_INVALID', title: 'Invalid refresh session', status: 401, detail: 'Sign in again.' },
      { status: 401, statusText: 'Unauthorized' },
    );
    await restore;

    expect(service.isAuthenticated()).toBe(false);
    expect(service.user()).toBeNull();
  });

  it('logs out on the server and clears local state even if the request fails', async () => {
    await signIn();

    const logout = service.logout();
    const request = httpMock.expectOne('/api/v1/auth/logout');
    expect(request.request.method).toBe('POST');
    request.flush(null, { status: 204, statusText: 'No Content' });
    await logout;

    expect(service.isAuthenticated()).toBe(false);
    expect(service.user()).toBeNull();
    expect(service.workspaces()).toEqual([]);
    expect(service.getAccessToken()).toBeNull();

    httpMock.expectNone('/api/v1/auth/logout');
  });
});
