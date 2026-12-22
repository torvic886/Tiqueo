import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { EstadoSorteo, Revision } from './sorteo.models';

/** Sorteo (solo ADM) y verificación de boletas (todos). El servidor repite cada comprobación al registrar. */
@Injectable({ providedIn: 'root' })
export class SorteoApi {
  private readonly http = inject(HttpClient);

  estado(rifaId: number): Observable<EstadoSorteo> {
    return this.http.get<EstadoSorteo>(`/api/rifas/${rifaId}/sorteo`);
  }

  validar(rifaId: number, premioId: number, lectura: string): Observable<Revision> {
    return this.http.post<Revision>(`/api/rifas/${rifaId}/sorteo/validar`, { premioId, lectura });
  }

  registrarGanador(rifaId: number, premioId: number, lectura: string): Observable<EstadoSorteo> {
    return this.http.post<EstadoSorteo>(`/api/rifas/${rifaId}/sorteo/ganadores`, { premioId, lectura });
  }

  verificar(qr: string): Observable<Revision> {
    return this.http.post<Revision>('/api/boletas/verificar', { qr });
  }

  urlActa(rifaId: number): string {
    return `/api/rifas/${rifaId}/acta.pdf`;
  }
}
