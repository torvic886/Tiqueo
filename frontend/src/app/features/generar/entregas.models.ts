/** Contratos de /api/entregas (EntregasService del backend). */

export type EstadoImpresion = 'PENDIENTE' | 'EN_PROCESO' | 'IMPRESO' | 'FALLIDO' | 'CANCELADO';

export interface BoletaEntregada {
  id: number;
  numero: number;
  estado: 'EMITIDA' | 'ANULADA';
  copia: number;
  impresion: EstadoImpresion | null;
  /** Trabajo de impresión más reciente. */
  trabajoId: number | null;
  errorImpresion: string | null;
  qr: string;
}

export interface DetalleEntrega {
  id: number;
  rifaId: number;
  rifa: string;
  premioId: number;
  premio: string;
  clienteId: number;
  cedula: string;
  cliente: string;
  usuario: string;
  cantidad: number;
  numeroDesde: number;
  numeroHasta: number;
  creadoEn: string;
  boletas: BoletaEntregada[];
}

export interface ResumenEntrega {
  id: number;
  premio: string;
  cedula: string;
  cliente: string;
  usuario: string;
  cantidad: number;
  numeroDesde: number;
  numeroHasta: number;
  creadoEn: string;
  impresas: number;
  fallidas: number;
}

export interface ConteoBoletas {
  enRifa: number;
  total: number;
}

export const ETIQUETA_IMPRESION: Record<EstadoImpresion, string> = {
  PENDIENTE: 'En cola',
  EN_PROCESO: 'Imprimiendo',
  IMPRESO: 'Impresa',
  FALLIDO: 'Falló',
  CANCELADO: 'Cancelada',
};

export const BADGE_IMPRESION: Record<EstadoImpresion, string> = {
  PENDIENTE: 'tq-badge-neutro',
  EN_PROCESO: 'tq-badge-pend',
  IMPRESO: 'tq-badge-ok',
  FALLIDO: 'tq-badge-err',
  CANCELADO: 'tq-badge-neutro',
};

/** Números con 6 cifras; si pasan de 999 999, con las que tengan (RN-NUM-04). */
export function numeroBoleta(numero: number): string {
  return String(numero).padStart(6, '0');
}

/** "000101" o "000101 – 000105". */
export function rangoBoletas(desde: number, hasta: number): string {
  return desde === hasta ? numeroBoleta(desde) : `${numeroBoleta(desde)} – ${numeroBoleta(hasta)}`;
}
