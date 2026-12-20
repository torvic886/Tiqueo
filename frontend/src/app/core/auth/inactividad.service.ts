import { DestroyRef, inject, Injectable, signal } from '@angular/core';
import { DOCUMENT } from '@angular/common';

/** Minutos sin uso antes de bloquear la pantalla (RF-SEG-06). */
export const MINUTOS_INACTIVIDAD = 15;
const CLAVE_BLOQUEO = 'tiqueo.pantalla-bloqueada';
const EVENTOS = ['pointerdown', 'keydown', 'wheel', 'touchstart'] as const;

/**
 * Bloquea la pantalla tras 15 minutos sin actividad. El bloqueo sobrevive a una recarga de la página
 * (sessionStorage) para que no se pueda saltar con F5.
 */
@Injectable({ providedIn: 'root' })
export class InactividadService {
  private readonly documento = inject(DOCUMENT);
  private readonly _bloqueada = signal(sessionStorage.getItem(CLAVE_BLOQUEO) === '1');
  private temporizador: ReturnType<typeof setTimeout> | undefined;
  private vigilando = false;

  readonly bloqueada = this._bloqueada.asReadonly();

  /** Empieza a vigilar la actividad mientras viva el componente que lo llama. */
  vigilar(destroyRef: DestroyRef): void {
    if (this.vigilando) {
      return;
    }
    this.vigilando = true;
    const alActuar = () => this.reiniciar();
    EVENTOS.forEach((evento) => this.documento.addEventListener(evento, alActuar, { passive: true }));
    this.reiniciar();
    destroyRef.onDestroy(() => {
      EVENTOS.forEach((evento) => this.documento.removeEventListener(evento, alActuar));
      clearTimeout(this.temporizador);
      this.vigilando = false;
    });
  }

  bloquear(): void {
    clearTimeout(this.temporizador);
    sessionStorage.setItem(CLAVE_BLOQUEO, '1');
    this._bloqueada.set(true);
  }

  desbloquear(): void {
    sessionStorage.removeItem(CLAVE_BLOQUEO);
    this._bloqueada.set(false);
    this.reiniciar();
  }

  /** Al cerrar sesión no debe quedar el bloqueo pendiente para el siguiente usuario. */
  limpiar(): void {
    sessionStorage.removeItem(CLAVE_BLOQUEO);
    this._bloqueada.set(false);
    clearTimeout(this.temporizador);
  }

  private reiniciar(): void {
    if (this._bloqueada()) {
      return;
    }
    clearTimeout(this.temporizador);
    this.temporizador = setTimeout(() => this.bloquear(), MINUTOS_INACTIVIDAD * 60_000);
  }
}
