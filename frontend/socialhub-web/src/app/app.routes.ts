import { Routes } from '@angular/router';
import { authGuard, guestGuard } from './core/auth.guards';

export const routes: Routes = [
  {
    path: '',
    title: 'SocialHub',
    loadComponent: () => import('./features/home/home').then((module) => module.Home),
  },
  {
    path: 'login',
    title: 'Sign in · SocialHub',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login/login').then((module) => module.LoginPage),
  },
  {
    path: 'register',
    title: 'Create account · SocialHub',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/register/register').then((module) => module.RegisterPage),
  },
  {
    path: 'profile',
    pathMatch: 'full',
    title: 'My profile · SocialHub',
    canActivate: [authGuard],
    loadComponent: () => import('./features/profile/profile').then((module) => module.ProfilePage),
  },
  {
    path: 'profile/edit',
    title: 'Edit profile · SocialHub',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/profile/profile-edit').then((module) => module.ProfileEditPage),
  },
  {
    path: 'profile/privacy',
    title: 'Privacy settings · SocialHub',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/profile/privacy-settings').then((module) => module.PrivacySettingsPage),
  },
  {
    path: 'users/:userId',
    title: 'Profile · SocialHub',
    loadComponent: () => import('./features/profile/profile').then((module) => module.ProfilePage),
  },
  {
    path: 'connections',
    title: 'Connections · SocialHub',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/connections/connections').then((module) => module.ConnectionsPage),
  },
  {
    path: '**',
    redirectTo: '',
  },
];
