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
        // Antes de catalogo/:id a proposito: una ruta con parametro se traga
        // cualquier segmento, y /catalogo/cargar acabaria pidiendo la ficha de
        // un producto llamado "cargar".
        path: 'catalogo/cargar',
        loadComponent: () => import('./carga/carga.component').then((m) => m.CargaComponent),
      },
      {
        // US-04: la ficha es lo que se ve al abrir un producto; editarlo es un
        // paso aparte, como separan las historias.
        path: 'catalogo/:id',
        loadComponent: () =>
          import('./catalogo/producto-ficha.component').then((m) => m.ProductoFichaComponent),
      },
      {
        path: 'catalogo/:id/editar',
        loadComponent: () =>
          import('./catalogo/producto-form.component').then((m) => m.ProductoFormComponent),
      },
      { path: '', pathMatch: 'full', redirectTo: 'catalogo' },
    ],
  },
  { path: '**', redirectTo: '' },
];
