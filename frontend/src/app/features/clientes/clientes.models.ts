/** Contratos de /api/clientes (ConsultaClientes y ClientesDtos del backend). */

export type FiltroClientes = 'TODOS' | 'ACTIVOS' | 'INACTIVOS' | 'SIN_AUTORIZACION';
export type OrdenClientes = 'NOMBRE' | 'CEDULA' | 'RECIENTES';

export interface ClienteResumen {
  id: number;
  cedula: string;
  nombres: string;
  apellidos: string;
  telefono: string;
  activo: boolean;
  autorizaDatosEn: string | null;
}

export interface ContadoresClientes {
  total: number;
  activos: number;
  inactivos: number;
  sinAutorizacion: number;
}

export interface PaginaClientes {
  elementos: ClienteResumen[];
  totalElementos: number;
  pagina: number;
  tamano: number;
  contadores: ContadoresClientes;
}

export interface FichaCliente {
  id: number;
  cedula: string;
  nombres: string;
  apellidos: string;
  telefono: string;
  activo: boolean;
  autorizaDatosEn: string | null;
  creadoEn: string;
  creadoPorNombre: string;
  importado: boolean;
  actualizadoEn: string;
  version: number;
}

export interface DatosClienteForm {
  cedula: string;
  nombres: string;
  apellidos: string;
  telefono: string;
}

export interface NuevoCliente extends DatosClienteForm {
  autorizaDatos: boolean;
}

export interface EdicionCliente extends DatosClienteForm {
  version: number;
}
