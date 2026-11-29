import { Routes } from '@angular/router';
import { staffGuard } from './core/guards';

export const routes: Routes = [
  { path: '', loadComponent: () => import('./pages/catalog').then((m) => m.CatalogPage), title: 'ReelDesk' },
  { path: 'title/:slug', loadComponent: () => import('./pages/title-page').then((m) => m.TitlePage) },
  { path: 'login', loadComponent: () => import('./pages/login').then((m) => m.LoginPage), title: 'Sign in · ReelDesk' },
  {
    path: 'admin',
    canActivate: [staffGuard],
    children: [
      { path: '', loadComponent: () => import('./pages/admin/dashboard').then((m) => m.DashboardPage), title: 'Dashboard · ReelDesk' },
      { path: 'titles', loadComponent: () => import('./pages/admin/title-list').then((m) => m.TitleListPage), title: 'Titles · ReelDesk' },
      { path: 'titles/new', loadComponent: () => import('./pages/admin/title-editor').then((m) => m.TitleEditorPage) },
      { path: 'titles/:id', loadComponent: () => import('./pages/admin/title-editor').then((m) => m.TitleEditorPage) },
    ],
  },
  { path: '**', redirectTo: '' },
];
