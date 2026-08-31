import { Routes } from '@angular/router';
import { sesionGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  {
    path: 'entrar',
    loadComponent: () => import('./login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'panel',
    canActivate: [sesionGuard],
    loadComponent: () => import('./panel/panel.component').then((m) => m.PanelComponent),
  },
  { path: '', pathMatch: 'full', redirectTo: 'panel' },
  { path: '**', redirectTo: 'panel' },
];
