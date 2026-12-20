import { ChangeDetectionStrategy, Component, inject, output, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { LucideLock } from '@lucide/angular';
import { Button } from 'primeng/button';
import { Message } from 'primeng/message';
import { Password } from 'primeng/password';
import { firstValueFrom } from 'rxjs';

import { AuthApi } from '../auth/auth.api';
import { AuthStore } from '../auth/auth.store';
import { InactividadService } from '../auth/inactividad.service';
import { problemaDe } from '../models/api';

/** Pantalla de bloqueo tras 15 minutos de inactividad (05_FLUJOS F8). El trabajo sigue donde estaba. */
@Component({
  selector: 'tq-bloqueo-pantalla',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, Password, Button, Message, LucideLock],
  template: `
    <div class="velo" role="dialog" aria-modal="true" aria-labelledby="titulo-bloqueo">
      <form class="tq-tarjeta caja" [formGroup]="formulario" (ngSubmit)="desbloquear()">
        <div class="icono"><svg lucideLock class="w-6 h-6"></svg></div>
        <h2 id="titulo-bloqueo" class="m-0 text-lg font-bold">Sesión bloqueada</h2>
        <p class="m-0 text-[var(--color-texto-2)]">
          {{ auth.usuario()?.nombreCompleto }}, escriba su contraseña para continuar.
        </p>
        <p-password formControlName="password" [feedback]="false" [toggleMask]="true" [fluid]="true"
                    inputId="password-bloqueo" placeholder="Contraseña" autocomplete="current-password" [autofocus]="true" />
        @if (error(); as mensaje) {
          <p-message severity="error">{{ mensaje }}</p-message>
        }
        <p-button type="submit" label="Desbloquear" [fluid]="true" [loading]="enviando()" />
        <p-button type="button" label="Cerrar sesión" [text]="true" severity="secondary" [fluid]="true" (onClick)="salir.emit()" />
      </form>
    </div>
  `,
  styles: `
    .velo { position: fixed; inset: 0; z-index: 60; display: grid; place-items: center; padding: 16px;
            background: rgb(11 20 40 / 72%); backdrop-filter: blur(8px); }
    .caja { width: min(380px, 100%); padding: 26px; display: flex; flex-direction: column; gap: 14px; text-align: center; }
    .icono { width: 48px; height: 48px; margin: 0 auto; border-radius: 12px; display: grid; place-items: center;
             background: var(--color-accion-50); color: var(--color-accion-600); }
  `,
})
export class BloqueoPantalla {
  protected readonly auth = inject(AuthStore);
  private readonly api = inject(AuthApi);
  private readonly inactividad = inject(InactividadService);

  readonly salir = output<void>();

  protected readonly formulario = inject(NonNullableFormBuilder).group({
    password: ['', Validators.required],
  });
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected async desbloquear(): Promise<void> {
    if (this.enviando()) {
      return;
    }
    if (this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      return;
    }
    this.enviando.set(true);
    this.error.set(null);
    try {
      await firstValueFrom(this.api.desbloquear(this.formulario.getRawValue().password));
      this.inactividad.desbloquear();
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.codigo === 'USUARIO_BLOQUEADO' || problema.codigo === 'NO_AUTENTICADO' || problema.codigo === 'USUARIO_INACTIVO') {
        this.salir.emit();
        return;
      }
      this.error.set(problema.detail);
      this.formulario.reset();
    } finally {
      this.enviando.set(false);
    }
  }
}
