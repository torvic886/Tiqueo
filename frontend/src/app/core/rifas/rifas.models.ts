/** Modelos de /api/rifas (03_MODELO_DATOS §3.3 y §3.4). */
export type EstadoRifa = 'BORRADOR' | 'ACTIVA' | 'CERRADA' | 'SORTEADA' | 'CANCELADA';

export interface ResumenRifa {
  id: number;
  nombre: string;
  /** Fecha ISO "2027-01-30". */
  fechaSorteo: string;
  autorizacion: string | null;
  estado: EstadoRifa;
  premios: number;
  ultimoNumero: number;
}

export interface Premio {
  id: number;
  orden: number;
  nombre: string;
  descripcion: string | null;
  retirado: boolean;
  conImagen: boolean;
  version: number;
}

export interface DetalleRifa {
  id: number;
  nombre: string;
  descripcion: string | null;
  fechaSorteo: string;
  autorizacion: string | null;
  estado: EstadoRifa;
  ultimoNumero: number;
  tieneBoletas: boolean;
  creadoEn: string;
  actualizadoEn: string;
  version: number;
  premios: Premio[];
  /** Estados a los que el administrador puede llevar la rifa. */
  transiciones: EstadoRifa[];
}

/** Boletas de la rifa (RF-RIF-06). `entregadas` incluye las anuladas. */
export interface ResumenBoletas {
  entregadas: number;
  anuladas: number;
  participantes: number;
  premios: { premioId: number; entregadas: number; anuladas: number }[];
}

export interface DatosRifa {
  nombre: string;
  descripcion: string | null;
  fechaSorteo: string | null;
  autorizacion: string | null;
}

export interface DatosPremio {
  nombre: string;
  descripcion: string | null;
}

export const ETIQUETA_ESTADO: Record<EstadoRifa, string> = {
  BORRADOR: 'Borrador',
  ACTIVA: 'Activa',
  CERRADA: 'Cerrada',
  SORTEADA: 'Sorteada',
  CANCELADA: 'Cancelada',
};

/** Clase de badge para cada estado (styles.css). */
export const BADGE_ESTADO: Record<EstadoRifa, string> = {
  BORRADOR: 'tq-badge-neutro',
  ACTIVA: 'tq-badge-ok',
  CERRADA: 'tq-badge-pend',
  SORTEADA: 'tq-badge-ok',
  CANCELADA: 'tq-badge-err',
};
