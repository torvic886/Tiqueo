import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { firstValueFrom, Observable } from 'rxjs';

import { FiltrosReporte, FormatoReporte, ResumenReportes } from './reportes.models';

/** Reportes (RF-REP). El servidor limita al OPE a lo que él entregó. */
@Injectable({ providedIn: 'root' })
export class ReportesApi {
  private readonly http = inject(HttpClient);

  resumen(filtros: FiltrosReporte): Observable<ResumenReportes> {
    return this.http.get<ResumenReportes>('/api/reportes/resumen', { params: parametros(filtros) });
  }

  /** Se pide como Blob, y no con un enlace, para poder mostrar los errores del servidor. */
  async descargar(ruta: string, formato: FormatoReporte, filtros: FiltrosReporte): Promise<Blob> {
    try {
      return await firstValueFrom(
        this.http.get(`/api/reportes/${ruta}`, { params: parametros(filtros).set('formato', formato), responseType: 'blob' }),
      );
    } catch (e) {
      throw await conProblema(e);
    }
  }
}

function parametros(filtros: FiltrosReporte): HttpParams {
  let params = new HttpParams();
  for (const [clave, valor] of Object.entries(filtros)) {
    if (valor !== null && valor !== '') {
      params = params.set(clave, valor);
    }
  }
  return params;
}

/** Con responseType "blob", el problema JSON también llega como Blob: se convierte para problemaDe(). */
async function conProblema(e: unknown): Promise<unknown> {
  const { status, error } = e as { status?: number; error?: unknown };
  if (error instanceof Blob) {
    try {
      return { status, error: JSON.parse(await error.text()) };
    } catch {
      return { status };
    }
  }
  return e;
}
