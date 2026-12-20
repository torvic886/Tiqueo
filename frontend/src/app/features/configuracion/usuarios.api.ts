import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { Rol } from '../../core/models/api';

export interface VistaUsuario {
  id: number;
  usuario: string;
  nombreCompleto: string;
  rol: Rol;
  activo: boolean;
  debeCambiarPassword: boolean;
  bloqueado: boolean;
  creadoEn: string;
  version: number;
}

/** Endpoints de /api/usuarios (solo ADM, RF-SEG-03 y 04). */
@Injectable({ providedIn: 'root' })
export class UsuariosApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/usuarios';

  listar(): Observable<VistaUsuario[]> {
    return this.http.get<VistaUsuario[]>(this.base);
  }

  crear(datos: { usuario: string; nombreCompleto: string; rol: Rol; passwordTemporal: string }): Observable<VistaUsuario> {
    return this.http.post<VistaUsuario>(this.base, datos);
  }

  actualizar(id: number, datos: { nombreCompleto: string; rol: Rol; activo: boolean; version: number }): Observable<VistaUsuario> {
    return this.http.put<VistaUsuario>(`${this.base}/${id}`, datos);
  }

  restablecerPassword(id: number, passwordTemporal: string): Observable<VistaUsuario> {
    return this.http.post<VistaUsuario>(`${this.base}/${id}/restablecer-password`, { passwordTemporal });
  }
}
