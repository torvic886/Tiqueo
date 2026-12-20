import { HttpClient, HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { SIN_REDIRECCION_401 } from '../http/contexto';
import { EstadoAuth, UsuarioActual } from '../models/api';

/** Endpoints de {@code /api/auth} (04_ARQUITECTURA §4). */
@Injectable({ providedIn: 'root' })
export class AuthApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/auth';
  /** Los 401 de autenticación los maneja la pantalla, no el interceptor. */
  private readonly propio = { context: new HttpContext().set(SIN_REDIRECCION_401, true) };

  estado(): Observable<EstadoAuth> {
    return this.http.get<EstadoAuth>(`${this.base}/estado`, this.propio);
  }

  yo(): Observable<UsuarioActual> {
    return this.http.get<UsuarioActual>(`${this.base}/yo`, this.propio);
  }

  login(usuario: string, password: string): Observable<UsuarioActual> {
    return this.http.post<UsuarioActual>(`${this.base}/login`, { usuario, password }, this.propio);
  }

  configuracionInicial(datos: { usuario: string; nombreCompleto: string; password: string }): Observable<UsuarioActual> {
    return this.http.post<UsuarioActual>(`${this.base}/configuracion-inicial`, datos, this.propio);
  }

  cambiarPassword(actual: string, nueva: string): Observable<void> {
    return this.http.post<void>(`${this.base}/cambiar-password`, { actual, nueva }, this.propio);
  }

  desbloquear(password: string): Observable<void> {
    return this.http.post<void>(`${this.base}/desbloquear`, { password }, this.propio);
  }

  logout(): Observable<void> {
    return this.http.post<void>(`${this.base}/logout`, {}, this.propio);
  }
}
