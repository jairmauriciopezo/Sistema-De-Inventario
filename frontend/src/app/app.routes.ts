import { Routes } from '@angular/router';
import { sesionGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  {
    path: 'entrar',
    loadComponent: () => import('./login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: '',
    canActivate: [sesionGuard],
    loadComponent: () => import('./panel/panel.component').then((m) => m.PanelComponent),
    children: [
      {
        path: 'catalogo',
        loadComponent: () =>
          import('./catalogo/producto-lista.component').then((m) => m.ProductoListaComponent),
      },
      {
        path: 'catalogo/nuevo',
        loadComponent: () =>
          import('./catalogo/producto-form.component').then((m) => m.ProductoFormComponent),
      },
      {
        path: 'catalogo/:id',
        loadComponent: () =>
          import('./catalogo/producto-form.component').then((m) => m.ProductoFormComponent),
      },
      { path: '', pathMatch: 'full', redirectTo: 'catalogo' },
    ],
  },
  { path: '**', redirectTo: '' },
];
