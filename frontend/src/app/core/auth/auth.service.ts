import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ApiError } from '../http/api-error';
import {
  AuthResponse,
  LoginInput,
  RefreshResponse,
  RegisterInput,
  User,
  Workspace,
} from './auth.models';
import { DeviceIdentityService } from './device-identity.service';

/**
 * Owns session state for the browser tab.
 *
 * - The access token is kept only in memory; it is never written to Web Storage.
 * - The refresh token lives in an HttpOnly cookie managed by the server; the browser sends it
 *   automatically to /api/v1/auth/refresh and /api/v1/auth/logout.
 * - `refreshAccessToken` is single-flight: concurrent callers share one refresh request.
 * - `restoreSession` runs at application start to recover a session from the refresh cookie.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly deviceIdentity = inject(DeviceIdentityService);

  private readonly userSignal = signal<User | null>(null);
  private readonly workspacesSignal = signal<Workspace[]>([]);

  private accessToken: string | null = null;
  private refreshInFlight: Promise<string> | null = null;
  private restoreInFlight: Promise<void> | null = null;

  readonly user = this.userSignal.asReadonly();
  readonly workspaces = this.workspacesSignal.asReadonly();
  readonly isAuthenticated = computed(() => this.userSignal() !== null && this.accessToken !== null);

  getAccessToken(): string | null {
    return this.accessToken;
  }

  async register(input: RegisterInput): Promise<void> {
    const info = this.deviceIdentity.getDeviceInfo();
    const response = await firstValueFrom(
      this.http.post<AuthResponse>('/api/v1/auth/register', {
        email: input.email,
        password: input.password,
        displayName: input.displayName,
        installId: this.deviceIdentity.getInstallId(),
        deviceName: info.deviceName,
        platform: info.platform,
        appVersion: info.appVersion,
      }),
    );
    this.applySession(response);
    await this.loadWorkspaces();
  }

  async login(input: LoginInput): Promise<void> {
    const info = this.deviceIdentity.getDeviceInfo();
    const response = await firstValueFrom(
      this.http.post<AuthResponse>('/api/v1/auth/login', {
        email: input.email,
        password: input.password,
        installId: this.deviceIdentity.getInstallId(),
        deviceName: info.deviceName,
        platform: info.platform,
        appVersion: info.appVersion,
      }),
    );
    this.applySession(response);
    await this.loadWorkspaces();
  }

  /**
   * Refreshes the access token using the refresh cookie. All concurrent callers share one
   * in-flight request. A 401/403 from the refresh endpoint clears the local session; network
   * failures are propagated without discarding the user's session state.
   */
  refreshAccessToken(): Promise<string> {
    if (this.refreshInFlight) {
      return this.refreshInFlight;
    }
    const request = firstValueFrom(
      this.http.post<RefreshResponse>('/api/v1/auth/refresh', {}, { withCredentials: true }),
    )
      .then((response) => {
        this.accessToken = response.accessToken;
        return response.accessToken;
      })
      .catch((error: unknown) => {
        if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
          this.clearSession();
        }
        throw error;
      })
      .finally(() => {
        this.refreshInFlight = null;
      });
    this.refreshInFlight = request;
    return request;
  }

  /**
   * Called once during application initialization. Tries to turn the refresh cookie into a
   * session; if there is no valid session the app simply continues in the signed-out state.
   */
  restoreSession(): Promise<void> {
    if (this.restoreInFlight) {
      return this.restoreInFlight;
    }
    this.restoreInFlight = (async () => {
      try {
        if (!this.hasSessionHint()) {
          this.clearSession();
          return;
        }
        // XSRF-TOKEN is a session cookie. Prime it before the CSRF-protected refresh request,
        // because it can be missing after a browser restart even though the refresh cookie is
        // still valid.
        await firstValueFrom(this.http.get<void>('/api/v1/auth/csrf'));
        await this.refreshAccessToken();
        const [user, workspaces] = await Promise.all([
          firstValueFrom(this.http.get<User>('/api/v1/users/me')),
          firstValueFrom(this.http.get<Workspace[]>('/api/v1/workspaces')),
        ]);
        this.userSignal.set(user);
        this.workspacesSignal.set(workspaces);
      } catch {
        this.clearSession();
      } finally {
        this.restoreInFlight = null;
      }
    })();
    return this.restoreInFlight;
  }

  async loadWorkspaces(): Promise<Workspace[]> {
    const workspaces = await firstValueFrom(this.http.get<Workspace[]>('/api/v1/workspaces'));
    this.workspacesSignal.set(workspaces);
    return workspaces;
  }

  async logout(): Promise<void> {
    try {
      await firstValueFrom(this.http.post<void>('/api/v1/auth/logout', {}));
    } catch {
      // Signing out locally must succeed even if the server is temporarily unreachable.
    } finally {
      this.clearSession();
    }
  }

  clearSession(): void {
    this.accessToken = null;
    this.userSignal.set(null);
    this.workspacesSignal.set([]);
  }

  private applySession(response: AuthResponse): void {
    this.accessToken = response.accessToken;
    this.userSignal.set(response.user);
  }

  /** Reads the non-secret hint cookie set by the backend alongside the refresh cookie. */
  private hasSessionHint(): boolean {
    return (
      typeof document !== 'undefined' &&
      document.cookie.split(';').some((part) => part.trim() === 'fieldsync_session=1')
    );
  }
}
