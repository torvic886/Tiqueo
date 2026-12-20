import { computed, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { UsuarioActual } from '../models/api';
import { AuthApi } from './auth.api';

/** Usuario en sesión (signals). Única fuente de verdad del frontend sobre la sesión. */
@Injectable({ providedIn: 'root' })
export class AuthStore {
  private readonly api = inject(AuthApi);

  private readonly _usuario = signal<UsuarioActual | null>(null);
  private consultado = false;

  readonly usuario = this._usuario.asReadonly();
  readonly autenticado = computed(() => this._usuario() !== null);
  readonly esAdmin = computed(() => this._usuario()?.rol === 'ADM');
  readonly iniciales = computed(() => iniciales(this._usuario()?.nombreCompleto ?? ''));

  /** Consulta la sesión al servidor una vez; luego responde con lo guardado. */
  async cargar(): Promise<UsuarioActual | null> {
    if (!this.consultado) {
      try {
        this._usuario.set(await firstValueFrom(this.api.yo()));
      } catch {
        this._usuario.set(null);
      }
      this.consultado = true;
    }
    return this._usuario();
  }

  async login(usuario: string, password: string): Promise<UsuarioActual> {
    return this.establecer(await firstValueFrom(this.api.login(usuario, password)));
  }

  async configurarInicial(datos: { usuario: string; nombreCompleto: string; password: string }): Promise<UsuarioActual> {
    return this.establecer(await firstValueFrom(this.api.configuracionInicial(datos)));
  }

  async cambiarPassword(actual: string, nueva: string): Promise<void> {
    await firstValueFrom(this.api.cambiarPassword(actual, nueva));
    const actualUsuario = this._usuario();
    if (actualUsuario) {
      this._usuario.set({ ...actualUsuario, debeCambiarPassword: false });
    }
  }

  async logout(): Promise<void> {
    try {
      await firstValueFrom(this.api.logout());
    } finally {
      this.olvidar();
    }
  }

  /** La sesión venció o se cerró en el servidor. */
  olvidar(): void {
    this._usuario.set(null);
    this.consultado = true;
  }

  private establecer(usuario: UsuarioActual): UsuarioActual {
    this._usuario.set(usuario);
    this.consultado = true;
    return usuario;
  }
}

function iniciales(nombre: string): string {
  const partes = nombre.trim().split(/\s+/).filter(Boolean);
  return ((partes[0]?.[0] ?? '') + (partes[1]?.[0] ?? '')).toUpperCase() || '?';
}
