import { EstadoRifa } from '../../core/rifas/rifas.models';

export type MotivoRevision =
  | 'VALIDA' | 'NO_ES_TIQUEO' | 'FIRMA_INVALIDA' | 'NO_EXISTE' | 'OTRA_RIFA' | 'ANULADA' | 'COPIA_SUPERADA' | 'OTRO_PREMIO';

export interface BoletaRevisada {
  id: number;
  numero: number;
  rifa: string;
  premio: string;
  clienteId: number;
  cedula: string;
  cliente: string;
  telefono: string;
  anulada: boolean;
  copiaVigente: number;
  entregadaEn: string;
  ganadora: boolean;
}

export interface Revision {
  motivo: MotivoRevision;
  mensaje: string;
  /** false: se digitó el número y no se comprobó la firma. */
  conQr: boolean;
  numero: number | null;
  copia: number | null;
  boleta: BoletaRevisada | null;
}

export interface Ganador {
  numero: number;
  cedula: string;
  cliente: string;
  telefono: string;
  copia: number;
  verificadoQr: boolean;
  usuario: string;
  creadoEn: string;
}

export interface PremioSorteo {
  id: number;
  orden: number;
  nombre: string;
  /** Boletas vigentes; con 0, el premio no se puede sortear. */
  boletas: number;
  ganador: Ganador | null;
}

export interface EventoSorteo {
  ocurridoEn: string;
  accion: 'SORTEO_BOLETA_DEVUELTA' | 'SORTEO_BOLETA_RECHAZADA' | 'GANADOR_REGISTRADO';
  numero: number | null;
  premio: string;
  motivo: string;
  conQr: boolean;
  usuario: string | null;
}

export interface EstadoSorteo {
  rifaId: number;
  rifa: string;
  estado: EstadoRifa;
  fechaSorteo: string;
  autorizacion: string | null;
  boletasEnUrna: number;
  boletasAnuladas: number;
  premios: PremioSorteo[];
  eventos: EventoSorteo[];
}

export type Tono = 'ok' | 'pend' | 'err';

/** Color del resultado: válida, devolver a la urna o atención, y rechazada. */
export function tonoDe(motivo: MotivoRevision): Tono {
  if (motivo === 'VALIDA') {
    return 'ok';
  }
  return motivo === 'OTRO_PREMIO' ? 'pend' : 'err';
}

/** Primer premio que todavía se puede sortear. */
export function siguientePremio(premios: PremioSorteo[]): PremioSorteo | null {
  return premios.find((p) => !p.ganador && p.boletas > 0) ?? null;
}
