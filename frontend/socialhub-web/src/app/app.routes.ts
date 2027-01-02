import { Routes } from '@angular/router';
import { authGuard, guestGuard } from './core/auth.guards';

export const routes: Routes = [
  {
    path: '',
    title: 'MindConnect',
    loadComponent: () => import('./features/home/home').then((module) => module.Home),
  },
  {
    path: 'login',
    title: 'Sign in · MindConnect',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/login/login').then((module) => module.LoginPage),
  },
  {
    path: 'register',
    title: 'Create account · MindConnect',
    canActivate: [guestGuard],
    loadComponent: () => import('./features/auth/register/register').then((module) => module.RegisterPage),
  },
  {
    path: 'profile',
    pathMatch: 'full',
    title: 'My profile · MindConnect',
    canActivate: [authGuard],
    loadComponent: () => import('./features/profile/profile').then((module) => module.ProfilePage),
  },
  {
    path: 'profile/edit',
    title: 'Edit profile · MindConnect',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/profile/profile-edit').then((module) => module.ProfileEditPage),
  },
  {
    path: 'profile/privacy',
    title: 'Privacy settings · MindConnect',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/profile/privacy-settings').then((module) => module.PrivacySettingsPage),
  },
  {
    path: 'users/:userId',
    title: 'Profile · MindConnect',
    loadComponent: () => import('./features/profile/profile').then((module) => module.ProfilePage),
  },
  {
    path: 'connections',
    title: 'Connections · MindConnect',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/connections/connections').then((module) => module.ConnectionsPage),
  },
  {
    path: 'posts/new',
    title: 'Create post · MindConnect',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/posts/create-post').then((module) => module.CreatePostPage),
  },
  {
    path: 'posts/:postId',
    title: 'Post · MindConnect',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/posts/post-detail').then((module) => module.PostDetailPage),
  },
  {
    path: 'stories/new',
    title: 'Publish story · MindConnect',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/stories/story-create').then((module) => module.StoryCreatePage),
  },
  {
    path: 'messages',
    title: 'Messages · MindConnect',
    canActivate: [authGuard],
    loadComponent: () => import('./features/messages/messages').then((module) => module.MessagesPage),
  },
  {
    path: 'messages/:conversationId',
    title: 'Messages · MindConnect',
    canActivate: [authGuard],
    loadComponent: () => import('./features/messages/messages').then((module) => module.MessagesPage),
  },
  {
    path: 'notifications',
    title: 'Notifications · MindConnect',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/notifications/notifications').then((module) => module.NotificationsPage),
  },
  {
    path: 'search',
    title: 'Search · MindConnect',
    canActivate: [authGuard],
    loadComponent: () => import('./features/search/search').then((module) => module.SearchPage),
  },
  {
    path: 'about',
    title: 'About · MindConnect',
    loadComponent: () => import('./features/info/info').then((module) => module.InfoPage),
  },
  {
    path: 'help',
    title: 'Help · MindConnect',
    loadComponent: () => import('./features/info/info').then((module) => module.InfoPage),
  },
  {
    path: 'press',
    title: 'Press · MindConnect',
    loadComponent: () => import('./features/info/info').then((module) => module.InfoPage),
  },
  {
    path: 'api',
    title: 'API · MindConnect',
    loadComponent: () => import('./features/info/info').then((module) => module.InfoPage),
  },
  {
    path: 'jobs',
    title: 'Jobs · MindConnect',
    loadComponent: () => import('./features/info/info').then((module) => module.InfoPage),
  },
  {
    path: 'privacy',
    title: 'Privacy Policy · MindConnect',
    loadComponent: () => import('./features/info/info').then((module) => module.InfoPage),
  },
  {
    path: 'terms',
    title: 'Terms of Service · MindConnect',
    loadComponent: () => import('./features/info/info').then((module) => module.InfoPage),
  },
  {
    path: '**',
    redirectTo: '',
  },
];
