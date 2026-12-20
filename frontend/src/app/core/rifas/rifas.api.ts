import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { DatosPremio, DatosRifa, DetalleRifa, EstadoRifa, ResumenRifa } from './rifas.models';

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
}
