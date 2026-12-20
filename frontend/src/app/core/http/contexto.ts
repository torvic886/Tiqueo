import { HttpContextToken } from '@angular/common/http';

/** Marca peticiones cuyo 401 maneja la propia pantalla (login, desbloqueo, etc.). */
export const SIN_REDIRECCION_401 = new HttpContextToken<boolean>(() => false);
