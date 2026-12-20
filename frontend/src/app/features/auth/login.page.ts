import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { Button } from 'primeng/button';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { Password } from 'primeng/password';

import { AuthStore } from '../../core/auth/auth.store';
import { InactividadService } from '../../core/auth/inactividad.service';
import { problemaDe } from '../../core/models/api';
import { AccesoLayout } from './acceso-layout';

/** Inicio de sesión (RF-SEG-01, 05_FLUJOS F8). */
@Component({
  selector: 'tq-login-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, AccesoLayout, InputText, Password, Button, Message],
  template: `
    <tq-acceso-layout titulo="Iniciar sesión" subtitulo="Escriba su usuario y contraseña.">
      <form [formGroup]="formulario" (ngSubmit)="entrar()" class="flex flex-col gap-4" novalidate>
        <div>
          <label class="tq-etiqueta" for="usuario">Usuario</label>
          <input pInputText id="usuario" formControlName="usuario" autocomplete="username" [fluid]="true"
                 autocapitalize="none" spellcheck="false" [autofocus]="true" />
        </div>
        <div>
          <label class="tq-etiqueta" for="password">Contraseña</label>
          <p-password inputId="password" formControlName="password" [feedback]="false" [toggleMask]="true"
                      [fluid]="true" autocomplete="current-password" />
        </div>
        @if (error(); as mensaje) {
          <p-message severity="error" data-testid="error-login">{{ mensaje }}</p-message>
        }
        <p-button type="submit" label="Entrar" [fluid]="true" [loading]="enviando()" />
      </form>
    </tq-acceso-layout>
  `,
})
export class LoginPage {
  private readonly auth = inject(AuthStore);
  private readonly inactividad = inject(InactividadService);
  private readonly router = inject(Router);

  /** Pantalla a la que volver tras iniciar sesión (query param ?volver=). */
  readonly volver = input<string>();

  protected readonly formulario = inject(NonNullableFormBuilder).group({
    usuario: ['', Validators.required],
    password: ['', Validators.required],
  });
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected async entrar(): Promise<void> {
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
      const { usuario, password } = this.formulario.getRawValue();
      await this.auth.login(usuario, password);
      this.inactividad.limpiar();
      await this.router.navigateByUrl(destinoSeguro(this.volver()));
    } catch (e) {
      this.error.set(mensajeDe(e));
      this.formulario.controls.password.reset();
    } finally {
      this.enviando.set(false);
    }
  }
}

function mensajeDe(error: unknown): string {
  const problema = problemaDe(error);
  const restantes = problema['intentosRestantes'];
  if (problema.codigo === 'CREDENCIALES_INVALIDAS' && typeof restantes === 'number' && restantes <= 2) {
    return `${problema.detail} Le quedan ${restantes} ${restantes === 1 ? 'intento' : 'intentos'} antes del bloqueo.`;
  }
  return problema.detail;
}

/** Solo rutas internas: evita redirecciones a otros sitios con ?volver=. */
function destinoSeguro(volver: string | undefined): string {
  return volver && volver.startsWith('/') && !volver.startsWith('//') ? volver : '/';
}
