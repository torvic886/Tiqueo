import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { MessageService } from 'primeng/api';
import { catchError, throwError } from 'rxjs';

import { AuthStore } from '../auth/auth.store';
import { problemaDe } from '../models/api';
import { SIN_AVISO, SIN_REDIRECCION_401 } from './contexto';


/**
 * Manejo global de errores (04_ARQUITECTURA §8.1):
 * - 401: la sesión venció → vuelve al login recordando la pantalla.
 * - 403, 5xx y sin conexión: aviso (toast).
 * - Otros 4xx: los muestra cada pantalla junto al campo o al formulario.
 */
export const erroresInterceptor: HttpInterceptorFn = (peticion, siguiente) => {
  const router = inject(Router);
  const store = inject(AuthStore);
  const avisos = inject(MessageService);

  return siguiente(peticion).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse) {
        if (error.status === 401 && !peticion.context.get(SIN_REDIRECCION_401)) {
          store.olvidar();
          avisos.add({ severity: 'warn', summary: 'Sesión vencida', detail: 'Inicie sesión de nuevo.', key: 'global' });
          void router.navigate(['/login'], { queryParams: { volver: router.url } });
        } else if (error.status === 403 && problemaDe(error).codigo === 'CAMBIO_PASSWORD_OBLIGATORIO') {
          void router.navigate(['/cambiar-password']);
        } else if (!peticion.context.get(SIN_AVISO) && (error.status === 0 || error.status === 403 || error.status >= 500)) {
          const problema = problemaDe(error);
          avisos.add({ severity: 'error', summary: 'No se pudo completar', detail: problema.detail, key: 'global', life: 6000 });
        }
      }
      return throwError(() => error);
    }),
  );
};
