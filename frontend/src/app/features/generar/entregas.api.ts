import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { ConteoBoletas, DetalleEntrega, ResumenEntrega } from './entregas.models';

/** Endpoints de /api/entregas (04_ARQUITECTURA §4). OPE y ADM; el OPE solo ve sus entregas. */
@Injectable({ providedIn: 'root' })
export class EntregasApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/entregas';

  entregar(rifaId: number, premioId: number, clienteId: number, cantidad: number): Observable<DetalleEntrega> {
    return this.http.post<DetalleEntrega>(this.base, { rifaId, premioId, clienteId, cantidad });
  }

  detalle(id: number): Observable<DetalleEntrega> {
    return this.http.get<DetalleEntrega>(`${this.base}/${id}`);
  }

  deHoy(rifaId: number, limite = 10): Observable<ResumenEntrega[]> {
    return this.http.get<ResumenEntrega[]>(this.base, { params: new HttpParams().set('rifa', rifaId).set('limite', limite) });
  }

  conteo(clienteId: number, rifaId: number): Observable<ConteoBoletas> {
    return this.http.get<ConteoBoletas>(`${this.base}/conteo`, {
      params: new HttpParams().set('cliente', clienteId).set('rifa', rifaId),
    });
  }
}
