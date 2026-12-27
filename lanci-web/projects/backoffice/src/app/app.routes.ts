import { Routes } from '@angular/router';
import { guestGuard, permissionGuard, signedInGuard } from './core/guards';

/**
 * The back office pages, under /admin. The standalone back office adds its own sign-in; the public web app mounts
 * these same routes and signs team members in on its own sign-in page.
 */
export const adminRoutes: Routes = [
  { path: 'admin', canActivate: [signedInGuard],
    loadComponent: () => import('./features/shell').then((m) => m.Shell),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      { path: 'dashboard', title: 'Dashboard · LANCI Back office',
        loadComponent: () => import('./features/dashboard').then((m) => m.Dashboard) },
      { path: 'users', title: 'Users · LANCI Back office', canActivate: [permissionGuard('user:read')],
        loadComponent: () => import('./features/users').then((m) => m.Users) },
      { path: 'users/:id', title: 'User · LANCI Back office', canActivate: [permissionGuard('user:read')],
        loadComponent: () => import('./features/user-page').then((m) => m.UserPage) },
      { path: 'reports', title: 'Reports · LANCI Back office', canActivate: [permissionGuard('opportunity:moderate')],
        loadComponent: () => import('./features/reports').then((m) => m.Reports) },
      { path: 'reports/:id', title: 'Report · LANCI Back office', canActivate: [permissionGuard('opportunity:moderate')],
        loadComponent: () => import('./features/report-page').then((m) => m.ReportPage) },
      { path: 'ai-monitor', title: 'AI monitor · LANCI Back office', canActivate: [permissionGuard('audit:read')],
        loadComponent: () => import('./features/ai-monitor').then((m) => m.AiMonitor) },
      { path: 'activity-log', title: 'Activity log · LANCI Back office', canActivate: [permissionGuard('audit:read')],
        loadComponent: () => import('./features/activity-log').then((m) => m.ActivityLog) },
      { path: 'settings', title: 'Settings · LANCI Back office', canActivate: [permissionGuard('catalog:manage')],
        loadComponent: () => import('./features/settings').then((m) => m.Settings) },
      { path: 'queue', title: 'Verification queue · LANCI Back office',
        canActivate: [permissionGuard('verification:case:read')],
        loadComponent: () => import('./features/queue').then((m) => m.Queue) },
      { path: 'companies', title: 'Company verification · LANCI Back office',
        canActivate: [permissionGuard('verification:case:read')],
        loadComponent: () => import('./features/companies').then((m) => m.Companies) },
      { path: 'cases/:id', title: 'Case · LANCI Back office',
        canActivate: [permissionGuard('verification:case:read')],
        loadComponent: () => import('./features/case-page').then((m) => m.CasePage) },
    ] },
];

export const routes: Routes = [
  { path: 'sign-in', title: 'Sign in · LANCI Back office', canActivate: [guestGuard],
    loadComponent: () => import('./features/sign-in').then((m) => m.SignIn) },
  ...adminRoutes,
  { path: '**', redirectTo: 'admin' },
];
