/** Contratos de /api/reportes (RF-REP). */

export interface FiltrosReporte {
  rifa: number | null;
  premio: number | null;
  usuario: number | null;
  cedula: string;
  desde: string | null;
  hasta: string | null;
}

export interface Punto {
  /** Día, o primer día del mes si la agrupación es MES. */
  fecha: string;
  boletas: number;
}

export type Agrupacion = 'DIA' | 'MES';

export interface ResumenReportes {
  indicadores: {
    entregadas: number;
    entregadasHoy: number;
    participantes: number;
    maximo: number;
    anuladas: number;
    reimpresas: number;
  };
  agrupacion: Agrupacion;
  serie: Punto[];
}

export type FormatoReporte = 'xlsx' | 'pdf';

export interface Reporte {
  ruta: string;
  titulo: string;
  descripcion: string;
  soloAdmin?: boolean;
}

export const REPORTES: Reporte[] = [
  { ruta: 'boletas', titulo: 'Boletas por rifa y premio', descripcion: 'Número, participante, fecha, operador y estado' },
  { ruta: 'clientes', titulo: 'Boletas por cliente', descripcion: 'Todas las boletas de cada persona; filtre por cédula para ver una sola' },
  { ruta: 'cantidades', titulo: 'Entregas por día y operador', descripcion: 'Cierre del día: entregas, boletas y anuladas' },
  { ruta: 'participantes', titulo: 'Participantes y boletas por persona', descripcion: 'De quien más boletas vigentes tiene a quien menos' },
  { ruta: 'anuladas', titulo: 'Boletas anuladas', descripcion: 'Con motivo, fecha y quién anuló' },
  { ruta: 'impresion', titulo: 'Impresión y reimpresiones', descripcion: 'Estado de cada trabajo, copias y errores' },
  { ruta: 'ganadores', titulo: 'Ganadores', descripcion: 'Premio, boleta y participante' },
  { ruta: 'importaciones', titulo: 'Importaciones de Excel', descripcion: 'Archivos y totales; solo usa el filtro de fechas', soloAdmin: true },
];

/** Marcas del eje desde 0: pasos "redondos" (1, 2 o 5 por potencia de 10), con cuatro divisiones como mucho. */
export function escala(maximo: number): number[] {
  for (let potencia = 1; ; potencia *= 10) {
    for (const base of [1, 2, 5]) {
      const paso = base * potencia;
      if (paso * 4 >= maximo) {
        return Array.from({ length: Math.ceil(maximo / paso) + 1 }, (_, i) => i * paso);
      }
    }
  }
}

const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];

/** "12 dic" o "dic 2026". */
export function etiquetaPunto(fecha: string, agrupacion: Agrupacion): string {
  const [anio, mes, dia] = fecha.split('-').map(Number);
  return agrupacion === 'MES' ? `${MESES[mes - 1]} ${anio}` : `${dia} ${MESES[mes - 1]}`;
}
