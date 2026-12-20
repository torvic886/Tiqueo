import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';

import { Rol } from '../models/api';
import { AuthApi } from './auth.api';
import { AuthStore } from './auth.store';

// Nota: inject() solo funciona antes del primer await; por eso cada guard obtiene sus dependencias al inicio.

/**
 * Exige sesión. Sin sesión lleva a /bienvenida (si aún no hay administrador) o a /login, recordando a dónde
 * volver. Si el usuario debe cambiar la contraseña, lo obliga antes de seguir (05_FLUJOS F8).
 */
export const authGuard: CanActivateFn = async (_ruta, estado) => {
  const store = inject(AuthStore);
  const api = inject(AuthApi);
  const router = inject(Router);
  const usuario = await store.cargar();
  if (!usuario) {
    return router.createUrlTree([await destinoSinSesion(api)], { queryParams: volverA(estado.url) });
  }
  if (usuario.debeCambiarPassword && !estado.url.startsWith('/cambiar-password')) {
    return router.createUrlTree(['/cambiar-password']);
  }
  return true;
};

/** Login: si ya hay sesión lleva al inicio; si aún no hay administrador, a la bienvenida. */
export const invitadoGuard: CanActivateFn = async () => {
  const store = inject(AuthStore);
  const api = inject(AuthApi);
  const router = inject(Router);
  if (await store.cargar()) {
    return router.createUrlTree(['/']);
  }
  return (await destinoSinSesion(api)) === '/bienvenida' ? router.createUrlTree(['/bienvenida']) : true;
};

/** La pantalla de bienvenida solo existe mientras no hay administrador. */
export const bienvenidaGuard: CanActivateFn = async () => {
  const store = inject(AuthStore);
  const api = inject(AuthApi);
  const router = inject(Router);
  if (await store.cargar()) {
    return router.createUrlTree(['/']);
  }
  return (await destinoSinSesion(api)) === '/bienvenida' ? true : router.createUrlTree(['/login']);
};

/** Restringe una ruta a ciertos roles (D-15). La regla real está en el backend. */
export function rolGuard(...roles: Rol[]): CanActivateFn {
  return () => {
    const usuario = inject(AuthStore).usuario();
    return usuario && roles.includes(usuario.rol) ? true : inject(Router).createUrlTree(['/']);
  };
}

async function destinoSinSesion(api: AuthApi): Promise<'/bienvenida' | '/login'> {
  const estado = await firstValueFrom(api.estado()).catch(() => null);
  return estado?.requiereConfiguracionInicial ? '/bienvenida' : '/login';
}

function volverA(url: string): Record<string, string> {
  return url && url !== '/' ? { volver: url } : {};
}
