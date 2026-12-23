/** Contratos de /api/importaciones (05_FLUJOS F6). */

export type EstadoFila = 'NUEVA' | 'IGUAL' | 'CON_CAMBIOS' | 'DUPLICADA' | 'INCOMPLETA' | 'INVALIDA';
export type Campo = 'cedula' | 'nombreCompleto' | 'nombres' | 'apellidos' | 'telefono' | 'autorizacion';
/** Campo de Tiqueo → índice de la columna del Excel. */
export type Mapeo = Partial<Record<Campo, number | null>>;

export interface Columna {
  indice: number;
  letra: string;
  titulo: string;
  ejemplos: string[];
}

export interface ArchivoImportacion {
  token: string;
  nombre: string;
  hojas: string[];
  hoja: string;
  filaEncabezado: number;
  totalFilas: number;
  columnas: Columna[];
  mapeo: Mapeo;
}

export interface VistaPrevia {
  totalFilas: number;
  contadores: Record<EstadoFila, number>;
}

export interface FilaImportacion {
  numero: number;
  cedula: string;
  nombres: string;
  apellidos: string;
  telefono: string;
  autoriza: boolean;
  estado: EstadoFila;
  motivo: string | null;
  cambios: { campo: Campo; etiqueta: string; actual: string; nuevo: string }[];
}

export interface PaginaFilas {
  elementos: FilaImportacion[];
  totalElementos: number;
  pagina: number;
  tamano: number;
}

export interface ResultadoImportacion {
  id: number;
  totalFilas: number;
  creados: number;
  actualizados: number;
  omitidos: number;
  conError: number;
  omitidosPorCambio: number;
}

export interface Importacion {
  id: number;
  archivo: string;
  hoja: string;
  totalFilas: number;
  creados: number;
  actualizados: number;
  omitidos: number;
  conError: number;
  usuario: string;
  creadoEn: string;
}

export interface PaginaImportaciones {
  elementos: Importacion[];
  totalElementos: number;
  pagina: number;
  tamano: number;
}

export const CAMPOS: { campo: Campo; etiqueta: string; obligatorio: boolean }[] = [
  { campo: 'cedula', etiqueta: 'Cédula', obligatorio: true },
  { campo: 'nombreCompleto', etiqueta: 'Nombre completo', obligatorio: true },
  { campo: 'nombres', etiqueta: 'Nombres', obligatorio: true },
  { campo: 'apellidos', etiqueta: 'Apellidos', obligatorio: true },
  { campo: 'telefono', etiqueta: 'Teléfono', obligatorio: true },
  { campo: 'autorizacion', etiqueta: 'Autorización de datos', obligatorio: false },
];

/** Campos que se piden según el nombre venga en una columna o en dos. */
export function camposDe(nombreEnUna: boolean): typeof CAMPOS {
  return CAMPOS.filter(({ campo }) =>
    campo === 'nombreCompleto' ? nombreEnUna : campo === 'nombres' || campo === 'apellidos' ? !nombreEnUna : true);
}

/** Cambia de una columna a dos, o al revés, y conserva la columna del nombre ya elegida. */
export function cambiarNombre(m: Mapeo, nombreEnUna: boolean): Mapeo {
  return nombreEnUna
    ? { ...m, nombreCompleto: m.nombreCompleto ?? m.nombres ?? null, nombres: null, apellidos: null }
    : { ...m, nombres: m.nombres ?? m.nombreCompleto ?? null, nombreCompleto: null };
}

export const ESTADOS: { estado: EstadoFila; etiqueta: string }[] = [
  { estado: 'NUEVA', etiqueta: 'Nuevas' },
  { estado: 'IGUAL', etiqueta: 'Iguales' },
  { estado: 'CON_CAMBIOS', etiqueta: 'Con cambios' },
  { estado: 'DUPLICADA', etiqueta: 'Duplicadas' },
  { estado: 'INCOMPLETA', etiqueta: 'Incompletas' },
  { estado: 'INVALIDA', etiqueta: 'Inválidas' },
];

const TAMANO_MAXIMO = 10 * 1024 * 1024;

/** Comprobación previa para avisar sin subir el archivo; el servidor la repite. */
export function errorDeArchivo(archivo: { name: string; size: number }): string | null {
  if (!/\.xlsx?$/i.test(archivo.name)) {
    return 'Elija un archivo de Excel (.xlsx o .xls).';
  }
  return archivo.size > TAMANO_MAXIMO ? 'El archivo supera el máximo de 10 MB.' : null;
}

/** Decisión sobre las filas con cambios: una general y las filas que van al contrario (RF-IMP-04). */
export interface Decision {
  actualizarTodas: boolean;
  excepciones: ReadonlySet<number>;
}

/** Nada se sobrescribe sin una decisión explícita (RN-IMP-01). */
export const OMITIR_TODAS: Decision = { actualizarTodas: false, excepciones: new Set() };

export function seActualiza(d: Decision, fila: number): boolean {
  return d.actualizarTodas !== d.excepciones.has(fila);
}

export function decidir(d: Decision, fila: number, actualizar: boolean): Decision {
  const excepciones = new Set(d.excepciones);
  if (actualizar === d.actualizarTodas) {
    excepciones.delete(fila);
  } else {
    excepciones.add(fila);
  }
  return { ...d, excepciones };
}

export function contarActualizaciones(d: Decision, conCambios: number): number {
  return d.actualizarTodas ? conCambios - d.excepciones.size : d.excepciones.size;
}

/** "Importar 231 nuevas y 1 actualización". */
export function textoImportar(nuevas: number, actualizaciones: number): string {
  const partes = [
    nuevas ? `${nuevas.toLocaleString('es-CO')} ${nuevas === 1 ? 'nueva' : 'nuevas'}` : '',
    actualizaciones ? `${actualizaciones.toLocaleString('es-CO')} ${actualizaciones === 1 ? 'actualización' : 'actualizaciones'}` : '',
  ].filter(Boolean);
  return partes.length ? `Importar ${partes.join(' y ')}` : 'Nada para importar';
}
