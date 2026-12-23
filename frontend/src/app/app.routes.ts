import { Routes } from '@angular/router';
import {
  authGuard,
  guestGuard,
  workspaceEntryGuard,
  workspaceGuard,
} from './core/auth/auth.guards';

export const routes: Routes = [
  {
    path: '',
    title: 'Overview · FieldSync',
    loadComponent: () => import('./features/home/home-page').then((m) => m.HomePage),
  },
  {
    path: 'login',
    title: 'Sign in · FieldSync',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login-page').then((m) => m.LoginPage),
  },
  {
    path: 'register',
    title: 'Create account · FieldSync',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/register-page').then((m) => m.RegisterPage),
  },
  {
    path: 'app',
    canActivate: [authGuard, workspaceEntryGuard],
    children: [],
  },
  {
    path: 'w/:workspaceId',
    canActivate: [authGuard, workspaceGuard],
    loadComponent: () => import('./features/workspaces/workspace-shell').then((m) => m.WorkspaceShell),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'overview' },
      {
        path: 'overview',
        title: 'Workspace · FieldSync',
        loadComponent: () =>
          import('./features/workspaces/workspace-overview-page').then((m) => m.WorkspaceOverviewPage),
      },
    ],
  },
  {
    path: '**',
    title: 'Page not found · FieldSync',
    loadComponent: () => import('./features/not-found/not-found-page').then((m) => m.NotFoundPage),
  },
];
