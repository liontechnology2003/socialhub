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
    path: 'posts/new',
    title: 'Create post · SocialHub',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/posts/create-post').then((module) => module.CreatePostPage),
  },
  {
    path: 'posts/:postId',
    title: 'Post · SocialHub',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/posts/post-detail').then((module) => module.PostDetailPage),
  },
  {
    path: 'stories/new',
    title: 'Publish story · SocialHub',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/stories/story-create').then((module) => module.StoryCreatePage),
  },
  {
    path: 'messages',
    title: 'Messages · SocialHub',
    canActivate: [authGuard],
    loadComponent: () => import('./features/messages/messages').then((module) => module.MessagesPage),
  },
  {
    path: 'messages/:conversationId',
    title: 'Messages · SocialHub',
    canActivate: [authGuard],
    loadComponent: () => import('./features/messages/messages').then((module) => module.MessagesPage),
  },
  {
    path: 'notifications',
    title: 'Notifications · SocialHub',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/notifications/notifications').then((module) => module.NotificationsPage),
  },
  {
    path: 'search',
    title: 'Search · SocialHub',
    canActivate: [authGuard],
    loadComponent: () => import('./features/search/search').then((module) => module.SearchPage),
  },
  {
    path: '**',
    redirectTo: '',
  },
];
