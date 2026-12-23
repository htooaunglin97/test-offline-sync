import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Requires a signed-in session; otherwise sends the user to /login with a return URL. */
export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.isAuthenticated()
    ? true
    : router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
};

/** Keeps signed-in users away from login/register pages. */
export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.isAuthenticated() ? router.createUrlTree(['/app']) : true;
};

/** Allows /w/:workspaceId only when the workspace is in the user's accessible workspace list. */
export const workspaceGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const workspaceId = route.paramMap.get('workspaceId');
  return workspaceId && auth.workspaces().some((workspace) => workspace.id === workspaceId)
    ? true
    : router.createUrlTree(['/app']);
};

/** Resolves /app to the user's first accessible workspace (or the public overview if none). */
export const workspaceEntryGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const first = auth.workspaces()[0];
  return first
    ? router.createUrlTree(['/w', first.id, 'overview'])
    : router.createUrlTree(['/']);
};
