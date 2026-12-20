import { Routes } from '@angular/router';

import { authGuard, bienvenidaGuard, invitadoGuard, rolGuard } from './core/auth/auth.guards';

const pendiente = () => import('./shared/ui/pantalla-pendiente').then((m) => m.PantallaPendiente);

/** Rutas (04_ARQUITECTURA §8.2). Todas las pantallas se cargan de forma diferida. */
export const routes: Routes = [
  {
    path: 'login',
    title: 'Iniciar sesión · Tiqueo',
    canActivate: [invitadoGuard],
    loadComponent: () => import('./features/auth/login.page').then((m) => m.LoginPage),
  },
  {
    path: 'bienvenida',
    title: 'Bienvenido · Tiqueo',
    canActivate: [bienvenidaGuard],
    loadComponent: () => import('./features/auth/bienvenida.page').then((m) => m.BienvenidaPage),
  },
  {
    path: 'cambiar-password',
    title: 'Cambiar contraseña · Tiqueo',
    canActivate: [authGuard],
    loadComponent: () => import('./features/auth/cambiar-password.page').then((m) => m.CambiarPasswordPage),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./core/layout/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Generar · Tiqueo',
        loadComponent: pendiente,
        data: { titulo: 'Generar boletas', descripcion: 'Entrega e impresión de boletas en el mostrador.', fase: 'F5' },
      },
      {
        path: 'historial',
        title: 'Historial · Tiqueo',
        loadComponent: pendiente,
        data: { titulo: 'Historial', descripcion: 'Boletas, entregas e impresión de la rifa activa.', fase: 'F7' },
      },
      {
        path: 'rifas',
        title: 'Rifas · Tiqueo',
        loadComponent: pendiente,
        data: { titulo: 'Rifas y premios', descripcion: 'Rifas promocionales gratuitas y sus premios.', fase: 'F4' },
      },
      {
        path: 'clientes',
        title: 'Clientes · Tiqueo',
        loadComponent: pendiente,
        data: { titulo: 'Clientes', descripcion: 'Participantes registrados por cédula.', fase: 'F3' },
      },
      {
        path: 'reportes',
        title: 'Reportes · Tiqueo',
        loadComponent: pendiente,
        data: { titulo: 'Reportes', descripcion: 'Indicadores y exportación a Excel y PDF.', fase: 'F10' },
      },
      {
        path: 'configuracion',
        title: 'Configuración · Tiqueo',
        canActivate: [rolGuard('ADM')],
        loadComponent: pendiente,
        data: { titulo: 'Configuración', descripcion: 'Solo administradores.', fase: 'F11' },
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
