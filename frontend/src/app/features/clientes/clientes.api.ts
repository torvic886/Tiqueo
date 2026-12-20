import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import {
  EdicionCliente,
  FichaCliente,
  FiltroClientes,
  NuevoCliente,
  OrdenClientes,
  PaginaClientes,
} from './clientes.models';

/** Endpoints de /api/clientes (04_ARQUITECTURA §4). */
@Injectable({ providedIn: 'root' })
export class ClientesApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/clientes';

  buscar(q: string, filtro: FiltroClientes, orden: OrdenClientes, pagina: number, tamano: number): Observable<PaginaClientes> {
    const params = new HttpParams()
      .set('q', q)
      .set('filtro', filtro)
      .set('orden', orden)
      .set('pagina', pagina)
      .set('tamano', tamano);
    return this.http.get<PaginaClientes>(this.base, { params });
  }

  porCedula(cedula: string): Observable<FichaCliente> {
    return this.http.get<FichaCliente>(`${this.base}/cedula/${encodeURIComponent(cedula)}`);
  }

  ficha(id: number): Observable<FichaCliente> {
    return this.http.get<FichaCliente>(`${this.base}/${id}`);
  }

  registrar(cliente: NuevoCliente): Observable<FichaCliente> {
    return this.http.post<FichaCliente>(this.base, cliente);
  }

  actualizar(id: number, cliente: EdicionCliente): Observable<FichaCliente> {
    return this.http.put<FichaCliente>(`${this.base}/${id}`, cliente);
  }

  activar(id: number): Observable<FichaCliente> {
    return this.http.post<FichaCliente>(`${this.base}/${id}/activar`, {});
  }

  desactivar(id: number): Observable<FichaCliente> {
    return this.http.post<FichaCliente>(`${this.base}/${id}/desactivar`, {});
  }

  autorizarDatos(id: number): Observable<FichaCliente> {
    return this.http.post<FichaCliente>(`${this.base}/${id}/autorizacion-datos`, {});
  }
}
