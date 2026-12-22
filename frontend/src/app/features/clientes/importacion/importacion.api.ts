import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import {
  ArchivoImportacion,
  Decision,
  EstadoFila,
  Mapeo,
  PaginaFilas,
  PaginaImportaciones,
  ResultadoImportacion,
  VistaPrevia,
} from './importacion.models';

/** Importar clientes desde Excel (solo ADM). */
@Injectable({ providedIn: 'root' })
export class ImportacionApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/importaciones';

  analizar(archivo: File, hoja?: string): Observable<ArchivoImportacion> {
    const cuerpo = new FormData();
    cuerpo.append('archivo', archivo);
    if (hoja !== undefined) {
      cuerpo.append('hoja', hoja);
    }
    return this.http.post<ArchivoImportacion>(`${this.base}/analizar`, cuerpo);
  }

  clasificar(token: string, mapeo: Mapeo): Observable<VistaPrevia> {
    return this.http.post<VistaPrevia>(`${this.base}/${token}/columnas`, { mapeo });
  }

  filas(token: string, estado: EstadoFila, pagina: number, tamano: number): Observable<PaginaFilas> {
    return this.http.get<PaginaFilas>(`${this.base}/${token}/filas`, { params: { estado, pagina, tamano } });
  }

  confirmar(token: string, decision: Decision): Observable<ResultadoImportacion> {
    return this.http.post<ResultadoImportacion>(`${this.base}/${token}/confirmar`, {
      actualizarTodas: decision.actualizarTodas,
      excepciones: [...decision.excepciones],
    });
  }

  historial(pagina: number, tamano: number): Observable<PaginaImportaciones> {
    return this.http.get<PaginaImportaciones>(this.base, { params: { pagina, tamano } });
  }

  urlErrores(token: string): string {
    return `${this.base}/${token}/errores.xlsx`;
  }
}
