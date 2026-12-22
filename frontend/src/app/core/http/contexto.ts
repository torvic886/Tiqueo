import { HttpContextToken } from '@angular/common/http';

/** Marca peticiones cuyo 401 maneja la propia pantalla (login, desbloqueo, etc.). */
export const SIN_REDIRECCION_401 = new HttpContextToken<boolean>(() => false);

/** Consultas repetidas en segundo plano: si fallan, no muestran un aviso cada vez. */
export const SIN_AVISO = new HttpContextToken<boolean>(() => false);
