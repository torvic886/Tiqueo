import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { BoletasRifa, DetalleBoleta, FiltroEstadoBoleta, FiltrosHistorial, PaginaBoletas, PaginaEntregas } from './historial.models';

/** Historial de boletas y entregas (RF-HIS). El servidor limita al OPE a lo que él entregó. */
@Injectable({ providedIn: 'root' })
export class HistorialApi {
  private readonly http = inject(HttpClient);

  boletas(filtros: FiltrosHistorial, estado: FiltroEstadoBoleta, pagina: number, tamano: number): Observable<PaginaBoletas> {
    return this.http.get<PaginaBoletas>('/api/boletas', { params: parametros(filtros, pagina, tamano).set('estado', estado) });
  }

  /** Boletas del cliente en cada rifa. */
  porRifa(cliente: number): Observable<BoletasRifa[]> {
    return this.http.get<BoletasRifa[]>('/api/boletas/por-rifa', { params: { cliente } });
  }

  entregas(filtros: FiltrosHistorial, pagina: number, tamano: number): Observable<PaginaEntregas> {
    return this.http.get<PaginaEntregas>('/api/entregas/historial', { params: parametros(filtros, pagina, tamano) });
  }

  boleta(id: number): Observable<DetalleBoleta> {
    return this.http.get<DetalleBoleta>(`/api/boletas/${id}`);
  }

  /** Solo ADM; no se puede deshacer (RN-ANU-01). */
  anular(id: number, motivo: string): Observable<DetalleBoleta> {
    return this.http.post<DetalleBoleta>(`/api/boletas/${id}/anular`, { motivo });
  }
}

/** Solo se envían los filtros con valor. */
export function parametros(filtros: FiltrosHistorial, pagina: number, tamano: number): HttpParams {
  let params = new HttpParams().set('pagina', pagina).set('tamano', tamano);
  for (const [clave, valor] of Object.entries(filtros)) {
    if (valor !== null && valor !== '') {
      params = params.set(clave, valor);
    }
  }
  return params;
}
