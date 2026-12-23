import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { DatosPremio, DatosRifa, DetalleRifa, EstadoRifa, Premio, ResumenBoletas, ResumenRifa } from './rifas.models';

/** Endpoints de /api/rifas (04_ARQUITECTURA §4). Escritura: solo ADM, validado en el servidor. */
@Injectable({ providedIn: 'root' })
export class RifasApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/rifas';

  listar(soloActivas = false): Observable<ResumenRifa[]> {
    return this.http.get<ResumenRifa[]>(this.base, { params: new HttpParams().set('activas', soloActivas) });
  }

  detalle(id: number): Observable<DetalleRifa> {
    return this.http.get<DetalleRifa>(`${this.base}/${id}`);
  }

  crear(datos: DatosRifa): Observable<DetalleRifa> {
    return this.http.post<DetalleRifa>(this.base, datos);
  }

  actualizar(id: number, datos: DatosRifa, version: number): Observable<DetalleRifa> {
    return this.http.put<DetalleRifa>(`${this.base}/${id}`, { ...datos, version });
  }

  cambiarEstado(id: number, estado: EstadoRifa, version: number, motivo: string | null = null): Observable<DetalleRifa> {
    return this.http.post<DetalleRifa>(`${this.base}/${id}/estado`, { estado, motivo, version });
  }

  agregarPremio(id: number, datos: DatosPremio): Observable<DetalleRifa> {
    return this.http.post<DetalleRifa>(`${this.base}/${id}/premios`, datos);
  }

  actualizarPremio(id: number, premioId: number, datos: DatosPremio, version: number): Observable<DetalleRifa> {
    return this.http.put<DetalleRifa>(`${this.base}/${id}/premios/${premioId}`, { ...datos, version });
  }

  retirarPremio(id: number, premioId: number, version: number): Observable<DetalleRifa> {
    return this.http.post<DetalleRifa>(`${this.base}/${id}/premios/${premioId}/retirar`, { version });
  }

  resumen(id: number): Observable<ResumenBoletas> {
    return this.http.get<ResumenBoletas>(`${this.base}/${id}/resumen`);
  }

  /** `premios` son los identificadores de todos los premios vigentes, en el orden nuevo. */
  ordenarPremios(id: number, premios: number[]): Observable<DetalleRifa> {
    return this.http.put<DetalleRifa>(`${this.base}/${id}/premios/orden`, { premios });
  }

  cambiarImagen(id: number, premio: Premio, imagen: Blob): Observable<DetalleRifa> {
    const cuerpo = new FormData();
    cuerpo.append('imagen', imagen, 'premio.jpg');
    return this.http.put<DetalleRifa>(`${this.base}/${id}/premios/${premio.id}/imagen`, cuerpo, { params: { version: premio.version } });
  }

  quitarImagen(id: number, premio: Premio): Observable<DetalleRifa> {
    return this.http.delete<DetalleRifa>(`${this.base}/${id}/premios/${premio.id}/imagen`, { params: { version: premio.version } });
  }
}

/** Dirección de la imagen; la versión hace que el navegador pida la nueva cuando cambia. */
export function urlImagenPremio(rifaId: number, premio: Premio | null): string | null {
  return premio?.conImagen ? `/api/rifas/${rifaId}/premios/${premio.id}/imagen?v=${premio.version}` : null;
}
