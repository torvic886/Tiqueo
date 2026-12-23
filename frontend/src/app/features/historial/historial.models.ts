import { EstadoImpresion } from '../generar/entregas.models';

/** Contratos de /api/boletas y /api/entregas/historial (ConsultaBoletas del backend). */
export type EstadoBoleta = 'EMITIDA' | 'ANULADA';
export type FiltroEstadoBoleta = 'TODAS' | 'EMITIDAS' | 'ANULADAS';

/** Filtros combinables (RF-HIS-01); `null` significa "todos". Fechas ISO incluidas. */
export interface FiltrosHistorial {
  rifa: number | null;
  premio: number | null;
  cliente: number | null;
  usuario: number | null;
  q: string;
  desde: string | null;
  hasta: string | null;
}

export const SIN_FILTROS: FiltrosHistorial = {
  rifa: null, premio: null, cliente: null, usuario: null, q: '', desde: null, hasta: null,
};

export interface FilaBoleta {
  id: number;
  numero: number;
  rifaId: number;
  rifa: string;
  premio: string;
  clienteId: number;
  cedula: string;
  cliente: string;
  usuario: string;
  creadoEn: string;
  copia: number;
  estado: EstadoBoleta;
  impresion: EstadoImpresion | null;
}

/** Boletas de un cliente en una rifa (RF-CLI-05). */
export interface BoletasRifa {
  rifaId: number;
  rifa: string;
  fechaSorteo: string;
  emitidas: number;
  anuladas: number;
}

export interface PaginaBoletas {
  elementos: FilaBoleta[];
  totalElementos: number;
  pagina: number;
  tamano: number;
  contadores: { total: number; emitidas: number; anuladas: number };
}

export interface FilaEntrega {
  id: number;
  rifa: string;
  premio: string;
  clienteId: number;
  cedula: string;
  cliente: string;
  usuario: string;
  cantidad: number;
  numeroDesde: number;
  numeroHasta: number;
  creadoEn: string;
  anuladas: number;
}

export interface PaginaEntregas {
  elementos: FilaEntrega[];
  totalElementos: number;
  pagina: number;
  tamano: number;
}

export interface TrabajoImpresion {
  id: number;
  tipo: string;
  copia: number;
  motivo: string | null;
  estado: EstadoImpresion;
  intentos: number;
  error: string | null;
  solicitadoPor: string;
  creadoEn: string;
  finalizadoEn: string | null;
}

export interface DetalleBoleta {
  id: number;
  numero: number;
  estado: EstadoBoleta;
  copia: number;
  rifaId: number;
  rifa: string;
  premio: string;
  clienteId: number;
  cedula: string;
  cliente: string;
  entregaId: number;
  entregaCantidad: number;
  entregaDesde: number;
  entregaHasta: number;
  usuario: string;
  creadoEn: string;
  ganadora: boolean;
  anulacion: { motivo: string; usuario: string; creadoEn: string } | null;
  trabajos: TrabajoImpresion[];
}
