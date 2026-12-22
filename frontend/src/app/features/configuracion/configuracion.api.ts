import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { FallaRespaldo } from '../../core/respaldos/aviso-respaldo.store';

export interface Ajustes {
  nombreVisible: string;
  mensajeAgradecimiento: string;
  confirmarCantidadMayorA: number;
  logoActualizadoEn: string | null;
}

export interface Respaldo {
  archivo: string;
  creadoEn: string;
  bytes: number;
  /** Se hizo automáticamente antes de restaurar otro. */
  previo: boolean;
}

export interface EstadoRespaldos {
  carpeta: string;
  hora: string;
  automatico: boolean;
  falla: FallaRespaldo | null;
  respaldos: Respaldo[];
}

export interface UnidadUsb {
  ruta: string;
  nombre: string;
  libre: number;
}

export interface AccesoRed {
  activo: boolean;
  /** Por qué no está abierto, si está activo. */
  error: string | null;
  url: string | null;
  /** La misma dirección con el nombre del equipo. */
  urlNombre: string | null;
  puerto: number;
  huella: string | null;
}

/** `null` si Windows no respondió. */
export interface Firewall {
  publica: boolean | null;
  regla: boolean | null;
}

/** Ajustes, logo, respaldos y acceso desde la red (solo ADM, salvo `operacion`). */
@Injectable({ providedIn: 'root' })
export class ConfiguracionApi {
  private readonly http = inject(HttpClient);

  ajustes(): Observable<Ajustes> {
    return this.http.get<Ajustes>('/api/configuracion');
  }

  guardar(cambios: Partial<Omit<Ajustes, 'logoActualizadoEn'>>): Observable<Ajustes> {
    return this.http.put<Ajustes>('/api/configuracion', cambios);
  }

  /** Lo que Generar necesita, también para el operador. */
  operacion(): Observable<{ confirmarCantidadMayorA: number }> {
    return this.http.get<{ confirmarCantidadMayorA: number }>('/api/configuracion/operacion');
  }

  cambiarLogo(archivo: File): Observable<Ajustes> {
    const cuerpo = new FormData();
    cuerpo.append('logo', archivo);
    return this.http.put<Ajustes>('/api/configuracion/logo', cuerpo);
  }

  quitarLogo(): Observable<Ajustes> {
    return this.http.delete<Ajustes>('/api/configuracion/logo');
  }

  acceso(): Observable<AccesoRed> {
    return this.http.get<AccesoRed>('/api/acceso');
  }

  cambiarAcceso(activo: boolean): Observable<AccesoRed> {
    return this.http.put<AccesoRed>('/api/acceso', { activo });
  }

  firewall(): Observable<Firewall> {
    return this.http.get<Firewall>('/api/acceso/firewall');
  }

  respaldos(): Observable<EstadoRespaldos> {
    return this.http.get<EstadoRespaldos>('/api/respaldos');
  }

  programar(carpeta: string, hora: string): Observable<EstadoRespaldos> {
    return this.http.put<EstadoRespaldos>('/api/respaldos/programacion', { carpeta, hora });
  }

  respaldar(): Observable<Respaldo> {
    return this.http.post<Respaldo>('/api/respaldos', {});
  }

  unidades(): Observable<UnidadUsb[]> {
    return this.http.get<UnidadUsb[]>('/api/respaldos/unidades');
  }

  copiar(archivo: string, unidad: string): Observable<unknown> {
    return this.http.post(`/api/respaldos/${archivo}/copiar-usb`, { unidad });
  }

  restaurar(archivo: string, confirmacion: string): Observable<{ archivo: string; previo: string }> {
    return this.http.post<{ archivo: string; previo: string }>(`/api/respaldos/${archivo}/restaurar`, { confirmacion });
  }
}
