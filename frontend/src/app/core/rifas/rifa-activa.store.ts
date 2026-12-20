import { computed, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { RifasApi } from './rifas.api';
import { ResumenRifa } from './rifas.models';

const CLAVE = 'tiqueo.rifa-activa';

/**
 * Rifa de trabajo elegida en la barra superior (RF-RIF-05). Solo puede ser una rifa ACTIVA. Se recuerda en
 * este equipo con localStorage: guarda solo el número de la rifa, nunca datos de la sesión ni del usuario.
 * Si hay una sola rifa activa se elige sola.
 */
@Injectable({ providedIn: 'root' })
export class RifaActivaStore {
  private readonly api = inject(RifasApi);

  private readonly _activas = signal<ResumenRifa[]>([]);
  private readonly _elegida = signal<number | null>(leerElegida());
  private readonly _cargada = signal(false);

  readonly activas = this._activas.asReadonly();
  readonly cargada = this._cargada.asReadonly();

  readonly rifa = computed<ResumenRifa | null>(() => {
    const activas = this._activas();
    const elegida = activas.find((r) => r.id === this._elegida());
    return elegida ?? (activas.length === 1 ? activas[0] : null);
  });

  /** Vuelve a consultar las rifas activas (al entrar y después de cambiar el estado de una rifa). */
  async recargar(): Promise<void> {
    try {
      const activas = await firstValueFrom(this.api.listar(true));
      this._activas.set(activas);
      // La única rifa activa queda elegida: si luego se activa otra, se sigue trabajando con esta.
      if (activas.length === 1 && !activas.some((r) => r.id === this._elegida())) {
        this.elegir(activas[0].id);
      }
    } catch {
      // Sin conexión con el servidor: se conserva la lista anterior.
    } finally {
      this._cargada.set(true);
    }
  }

  elegir(id: number): void {
    this._elegida.set(id);
    try {
      localStorage.setItem(CLAVE, String(id));
    } catch {
      // Navegador sin almacenamiento local: la elección dura hasta recargar la página.
    }
  }
}

function leerElegida(): number | null {
  try {
    const valor = Number(localStorage.getItem(CLAVE));
    return Number.isInteger(valor) && valor > 0 ? valor : null;
  } catch {
    return null;
  }
}
