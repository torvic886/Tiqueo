/** Contratos de /api/impresion (ColaImpresion del backend). */

export type SituacionImpresora = 'SIN_AGENTE' | 'SIN_ELEGIR' | 'CON_PROBLEMA' | 'LISTA';
export type EstadoTrabajo = 'PENDIENTE' | 'EN_PROCESO' | 'IMPRESO' | 'FALLIDO' | 'CANCELADO';

export interface EstadoImpresora {
  situacion: SituacionImpresora;
  impresora: string;
  detalle: string | null;
  simulacion: boolean;
  enCola: number;
  fallidas: number;
}

export interface AjustesImpresora {
  estado: EstadoImpresora;
  /** Impresoras instaladas en el equipo del agente. */
  disponibles: string[];
  versionAgente: string | null;
}

export interface FilaTrabajo {
  id: number;
  tipo: 'ORIGINAL' | 'REIMPRESION' | 'PRUEBA';
  estado: EstadoTrabajo;
  copia: number | null;
  motivo: string | null;
  intentos: number;
  error: string | null;
  /** Nulos en una prueba de impresora. */
  boletaId: number | null;
  numero: number | null;
  rifa: string | null;
  cliente: string | null;
  solicitadoPor: string;
  creadoEn: string;
  finalizadoEn: string | null;
  reintentable: boolean;
}

export interface PaginaTrabajos {
  elementos: FilaTrabajo[];
  total: number;
  pagina: number;
  tamano: number;
}

export interface FiltrosCola {
  rifa: number | null;
  estado: EstadoTrabajo | null;
  tipo: string | null;
  q: string;
  desde: string | null;
  hasta: string | null;
}

/** El trabajo ya no va a cambiar solo. */
export const terminado = (estado: EstadoTrabajo | null): boolean =>
  estado === 'IMPRESO' || estado === 'FALLIDO' || estado === 'CANCELADO';
