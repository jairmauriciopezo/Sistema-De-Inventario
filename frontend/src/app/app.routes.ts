import { Routes } from '@angular/router';
import { sesionGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  {
    path: 'entrar',
    loadComponent: () =>
      import('./login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: '',
    canActivate: [sesionGuard],
    loadComponent: () =>
      import('./panel/panel.component').then((m) => m.PanelComponent),
    children: [
      {
        path: 'catalogo',
        loadComponent: () =>
          import('./catalogo/producto-lista.component').then(
            (m) => m.ProductoListaComponent,
          ),
      },
      {
        path: 'catalogo/nuevo',
        loadComponent: () =>
          import('./catalogo/producto-form.component').then(
            (m) => m.ProductoFormComponent,
          ),
      },
      {
        // Antes de catalogo/:id a proposito: una ruta con parametro se traga
        // cualquier segmento, y /catalogo/cargar acabaria pidiendo la ficha de
        // un producto llamado "cargar".
        path: 'catalogo/cargar',
        loadComponent: () =>
          import('./carga/carga.component').then((m) => m.CargaComponent),
      },
      {
        // US-04: la ficha es lo que se ve al abrir un producto; editarlo es un
        // paso aparte, como separan las historias.
        path: 'catalogo/:id',
        loadComponent: () =>
          import('./catalogo/producto-ficha.component').then(
            (m) => m.ProductoFichaComponent,
          ),
      },
      {
        path: 'catalogo/:id/editar',
        loadComponent: () =>
          import('./catalogo/producto-form.component').then(
            (m) => m.ProductoFormComponent,
          ),
      },
      {
        // US-16: la venta en mostrador es lo que más se usa; primera en la lista.
        path: 'venta',
        loadComponent: () =>
          import('./salidas/venta.component').then((m) => m.VentaComponent),
      },
      {
        // US-22: la cola hacia las plataformas, con lo pendiente y lo fallido.
        path: 'envios',
        loadComponent: () =>
          import('./envios/envios.component').then((m) => m.EnviosComponent),
      },
      {
        // US-25: los productos ordenados por margen en cada canal.
        path: 'margenes',
        loadComponent: () =>
          import('./canales/margenes.component').then(
            (m) => m.MargenesComponent,
          ),
      },
      {
        // US-24: precio y cantidad de los tres canales de un SKU.
        path: 'precios/:id',
        loadComponent: () =>
          import('./canales/precios.component').then((m) => m.PreciosComponent),
      },
      {
        path: 'precios',
        loadComponent: () =>
          import('./canales/precios.component').then((m) => m.PreciosComponent),
      },
      {
        // US-20 y US-23: topes, reserva y códigos externos por canal.
        path: 'canales',
        loadComponent: () =>
          import('./canales/canales.component').then((m) => m.CanalesComponent),
      },
      {
        // US-17 y US-18: los préstamos pendientes y su cierre.
        path: 'prestamos',
        loadComponent: () =>
          import('./prestamos/prestamos.component').then(
            (m) => m.PrestamosComponent,
          ),
      },
      {
        // US-19: el estado de cuenta de un tercero.
        path: 'terceros/:id',
        loadComponent: () =>
          import('./prestamos/estado-cuenta.component').then(
            (m) => m.EstadoCuentaComponent,
          ),
      },
      {
        // US-15: el reporte de movimientos, filtrable por motivo.
        path: 'movimientos',
        loadComponent: () =>
          import('./salidas/reporte.component').then((m) => m.ReporteComponent),
      },
      {
        // US-13: la ruta más específica primero, como el resto de este archivo.
        path: 'compras/proveedores/:id/codigos',
        loadComponent: () =>
          import('./compras/codigos.component').then((m) => m.CodigosComponent),
      },
      {
        path: 'compras/proveedores',
        loadComponent: () =>
          import('./compras/proveedores.component').then(
            (m) => m.ProveedoresComponent,
          ),
      },
      {
        // Antes de :id, como catalogo/cargar: una ruta con parametro se traga
        // cualquier segmento.
        path: 'compras/documentos/nuevo',
        loadComponent: () =>
          import('./compras/documento-form.component').then(
            (m) => m.DocumentoFormComponent,
          ),
      },
      {
        path: 'compras/documentos/:id',
        loadComponent: () =>
          import('./compras/documento-form.component').then(
            (m) => m.DocumentoFormComponent,
          ),
      },
      {
        path: 'compras/documentos',
        loadComponent: () =>
          import('./compras/documentos.component').then(
            (m) => m.DocumentosComponent,
          ),
      },
      { path: '', pathMatch: 'full', redirectTo: 'catalogo' },
    ],
  },
  { path: '**', redirectTo: '' },
];
