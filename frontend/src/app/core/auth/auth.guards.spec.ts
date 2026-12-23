import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  convertToParamMap,
  provideRouter,
  Router,
  RouterStateSnapshot,
  UrlTree,
} from '@angular/router';
import { authGuard, guestGuard, workspaceEntryGuard, workspaceGuard } from './auth.guards';
import { AuthService } from './auth.service';
import { Workspace } from './auth.models';

const workspace: Workspace = {
  id: 'w1',
  name: 'Field Ops',
  ownerUserId: 'u1',
  role: 'OWNER',
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
};

function configure(auth: Partial<AuthService>): void {
  TestBed.configureTestingModule({
    providers: [provideRouter([]), { provide: AuthService, useValue: auth }],
  });
}

function urlOf(result: unknown): string {
  const router = TestBed.inject(Router);
  return router.serializeUrl(result as UrlTree);
}

const signedOutState = { url: '/w/w1/overview' } as RouterStateSnapshot;

describe('auth guards', () => {
  it('redirects unauthenticated users to /login with a return URL', () => {
    configure({ isAuthenticated: signal(false) });
    const result = TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, signedOutState),
    );
    const router = TestBed.inject(Router);
    const expected = router.serializeUrl(
      router.createUrlTree(['/login'], { queryParams: { returnUrl: '/w/w1/overview' } }),
    );
    expect(result).toBeInstanceOf(UrlTree);
    expect(urlOf(result)).toBe(expected);
  });

  it('allows authenticated users through authGuard', () => {
    configure({ isAuthenticated: signal(true) });
    const result = TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, signedOutState),
    );
    expect(result).toBe(true);
  });

  it('keeps signed-in users away from guest pages', () => {
    configure({ isAuthenticated: signal(true) });
    const result = TestBed.runInInjectionContext(() =>
      guestGuard({} as ActivatedRouteSnapshot, signedOutState),
    );
    expect(urlOf(result)).toBe('/app');
  });

  it('allows signed-out visitors onto guest pages', () => {
    configure({ isAuthenticated: signal(false) });
    const result = TestBed.runInInjectionContext(() =>
      guestGuard({} as ActivatedRouteSnapshot, signedOutState),
    );
    expect(result).toBe(true);
  });

  it('allows only accessible workspaces through workspaceGuard', () => {
    configure({ workspaces: signal<Workspace[]>([workspace]) });
    const allowed = TestBed.runInInjectionContext(() =>
      workspaceGuard(
        { paramMap: convertToParamMap({ workspaceId: 'w1' }) } as ActivatedRouteSnapshot,
        signedOutState,
      ),
    );
    expect(allowed).toBe(true);

    const denied = TestBed.runInInjectionContext(() =>
      workspaceGuard(
        { paramMap: convertToParamMap({ workspaceId: 'w-unknown' }) } as ActivatedRouteSnapshot,
        signedOutState,
      ),
    );
    expect(urlOf(denied)).toBe('/app');
  });

  it('resolves /app to the first workspace or the overview page when there are none', () => {
    configure({ workspaces: signal<Workspace[]>([workspace]) });
    const entry = TestBed.runInInjectionContext(() =>
      workspaceEntryGuard({} as ActivatedRouteSnapshot, signedOutState),
    );
    expect(urlOf(entry)).toBe('/w/w1/overview');

    TestBed.resetTestingModule();
    configure({ workspaces: signal<Workspace[]>([]) });
    const noWorkspaces = TestBed.runInInjectionContext(() =>
      workspaceEntryGuard({} as ActivatedRouteSnapshot, signedOutState),
    );
    expect(urlOf(noWorkspaces)).toBe('/');
  });
});
