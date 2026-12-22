import { HttpClient, HttpContext, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { SIN_AVISO } from '../http/contexto';
import { AjustesImpresora, EstadoImpresora, FilaTrabajo, FiltrosCola, PaginaTrabajos } from './impresion.models';

/** Impresora y cola de impresión (RF-PRN). El servidor limita al OPE a lo que él entregó. */
@Injectable({ providedIn: 'root' })
export class ImpresionApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/impresion';

  /** Se consulta cada pocos segundos: no avisa si falla. */
  estado(): Observable<EstadoImpresora> {
    return this.http.get<EstadoImpresora>(`${this.base}/estado`, { context: new HttpContext().set(SIN_AVISO, true) });
  }

  trabajos(filtros: FiltrosCola, pagina: number, tamano: number): Observable<PaginaTrabajos> {
    let params = new HttpParams().set('pagina', pagina).set('tamano', tamano);
    for (const [clave, valor] of Object.entries(filtros)) {
      if (valor !== null && valor !== '') {
        params = params.set(clave, valor);
      }
    }
    return this.http.get<PaginaTrabajos>(`${this.base}/trabajos`, { params });
  }

  trabajo(id: number): Observable<FilaTrabajo> {
    return this.http.get<FilaTrabajo>(`${this.base}/trabajos/${id}`, { context: new HttpContext().set(SIN_AVISO, true) });
  }

  /** Vuelve a la cola con el mismo número y la misma copia. */
  reintentar(id: number): Observable<FilaTrabajo> {
    return this.http.post<FilaTrabajo>(`${this.base}/trabajos/${id}/reintentar`, {});
  }

  /** Figuraba como fallida, pero el papel sí salió. */
  confirmar(id: number): Observable<FilaTrabajo> {
    return this.http.post<FilaTrabajo>(`${this.base}/trabajos/${id}/confirmar`, {});
  }

  /** Copia nueva que reemplaza a la dañada (RF-PRN-05). */
  reimprimir(boletaId: number, motivo: string, retirada: boolean): Observable<unknown> {
    return this.http.post(`/api/boletas/${boletaId}/reimprimir`, { motivo, retirada });
  }

  // Solo ADM

  vaciar(): Observable<{ canceladas: number }> {
    return this.http.post<{ canceladas: number }>(`${this.base}/trabajos/vaciar`, {});
  }

  prueba(): Observable<FilaTrabajo> {
    return this.http.post<FilaTrabajo>(`${this.base}/prueba`, {});
  }

  ajustes(): Observable<AjustesImpresora> {
    return this.http.get<AjustesImpresora>(`${this.base}/ajustes`);
  }

  elegir(impresora: string): Observable<AjustesImpresora> {
    return this.http.put<AjustesImpresora>(`${this.base}/ajustes`, { impresora });
  }

  renovarToken(): Observable<void> {
    return this.http.post<void>(`${this.base}/token`, {});
  }
}
