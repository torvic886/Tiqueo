/** Contratos compartidos con el backend (04_ARQUITECTURA §3.4 y §4). */

export type Rol = 'ADM' | 'OPE';

export interface UsuarioActual {
  id: number;
  usuario: string;
  nombreCompleto: string;
  rol: Rol;
  debeCambiarPassword: boolean;
}

export interface EstadoAuth {
  requiereConfiguracionInicial: boolean;
}

/** Respuesta de error RFC 9457 con el código estable de Tiqueo. */
export interface Problema {
  status: number;
  detail: string;
  codigo: string;
  errores?: { campo: string; mensaje: string }[];
  [dato: string]: unknown;
}

/** Extrae el problema de un error HTTP, o uno genérico si el servidor no respondió. */
export function problemaDe(error: unknown): Problema {
  const http = error as { status?: number; error?: unknown };
  const cuerpo = http?.error as Partial<Problema> | undefined;
  if (cuerpo && typeof cuerpo === 'object' && typeof cuerpo.codigo === 'string') {
    return { status: http.status ?? 0, detail: cuerpo.detail ?? 'Error', ...cuerpo } as Problema;
  }
  if (!http?.status) {
    return { status: 0, codigo: 'SIN_CONEXION', detail: 'No se pudo conectar con Tiqueo. Verifique que el servicio esté encendido.' };
  }
  return { status: http.status, codigo: 'ERROR_INESPERADO', detail: 'Error inesperado. Intente de nuevo.' };
}
