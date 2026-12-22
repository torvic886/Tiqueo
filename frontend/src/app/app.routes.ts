import { Routes } from '@angular/router';

import { authGuard, bienvenidaGuard, invitadoGuard, rolGuard } from './core/auth/auth.guards';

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
        loadComponent: () => import('./features/generar/generar.page').then((m) => m.GenerarPage),
      },
      {
        path: 'historial',
        title: 'Historial · Tiqueo',
        loadComponent: () => import('./features/historial/historial.page').then((m) => m.HistorialPage),
      },
      {
        path: 'rifas',
        title: 'Rifas · Tiqueo',
        loadComponent: () => import('./features/rifas/rifas.page').then((m) => m.RifasPage),
      },
      {
        path: 'rifas/:id',
        title: 'Rifa · Tiqueo',
        loadComponent: () => import('./features/rifas/rifa-ficha.page').then((m) => m.RifaFichaPage),
      },
      {
        path: 'rifas/:id/sorteo',
        title: 'Sorteo · Tiqueo',
        canActivate: [rolGuard('ADM')],
        loadComponent: () => import('./features/sorteo/sorteo.page').then((m) => m.SorteoPage),
      },
      {
        path: 'verificar',
        title: 'Verificar boleta · Tiqueo',
        loadComponent: () => import('./features/verificar/verificar.page').then((m) => m.VerificarPage),
      },
      {
        path: 'clientes',
        title: 'Clientes · Tiqueo',
        loadComponent: () => import('./features/clientes/clientes.page').then((m) => m.ClientesPage),
      },
      {
        path: 'clientes/importar',
        title: 'Importar clientes · Tiqueo',
        canActivate: [rolGuard('ADM')],
        loadComponent: () => import('./features/clientes/importacion/importacion.page').then((m) => m.ImportacionPage),
      },
      {
        path: 'clientes/:id',
        title: 'Cliente · Tiqueo',
        loadComponent: () => import('./features/clientes/cliente-ficha.page').then((m) => m.ClienteFichaPage),
      },
      {
        path: 'reportes',
        title: 'Reportes · Tiqueo',
        loadComponent: () => import('./features/reportes/reportes.page').then((m) => m.ReportesPage),
      },
      {
        path: 'configuracion',
        canActivate: [rolGuard('ADM')],
        loadComponent: () => import('./features/configuracion/configuracion.layout').then((m) => m.ConfiguracionLayout),
        children: [
          { path: '', pathMatch: 'full', redirectTo: 'boleta' },
          {
            path: 'boleta',
            title: 'Boleta · Tiqueo',
            loadComponent: () => import('./features/configuracion/boleta.page').then((m) => m.BoletaPage),
          },
          {
            path: 'general',
            title: 'General · Tiqueo',
            loadComponent: () => import('./features/configuracion/general.page').then((m) => m.GeneralPage),
          },
          {
            path: 'impresora',
            title: 'Impresora · Tiqueo',
            loadComponent: () => import('./features/configuracion/impresora.page').then((m) => m.ImpresoraPage),
          },
          {
            path: 'respaldos',
            title: 'Respaldos · Tiqueo',
            loadComponent: () => import('./features/configuracion/respaldos.page').then((m) => m.RespaldosPage),
          },
          {
            path: 'usuarios',
            title: 'Usuarios · Tiqueo',
            loadComponent: () => import('./features/configuracion/usuarios.page').then((m) => m.UsuariosPage),
          },
          {
            path: 'acceso',
            title: 'Acceso desde otros dispositivos · Tiqueo',
            loadComponent: () => import('./features/configuracion/acceso.page').then((m) => m.AccesoPage),
          },
          {
            path: 'auditoria',
            title: 'Auditoría · Tiqueo',
            loadComponent: () => import('./features/configuracion/auditoria.page').then((m) => m.AuditoriaPage),
          },
        ],
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
