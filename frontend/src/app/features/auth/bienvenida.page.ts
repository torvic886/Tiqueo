import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { Button } from 'primeng/button';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { Password } from 'primeng/password';

import { AuthStore } from '../../core/auth/auth.store';
import { problemaDe } from '../../core/models/api';
import { AccesoLayout } from './acceso-layout';
import { coinciden, PASSWORD_MINIMA, PATRON_USUARIO } from './validadores';

/** Primer arranque: crear el administrador (RF-SEG-02, 05_FLUJOS F8). */
@Component({
  selector: 'tq-bienvenida-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, AccesoLayout, InputText, Password, Button, Message],
  template: `
    <tq-acceso-layout titulo="Bienvenido a Tiqueo" subtitulo="Cree el usuario administrador para empezar.">
      <form [formGroup]="formulario" (ngSubmit)="crear()" class="flex flex-col gap-4" novalidate>
        <div>
          <label class="tq-etiqueta" for="nombre">Nombre completo</label>
          <input pInputText id="nombre" formControlName="nombreCompleto" autocomplete="name" [fluid]="true" [autofocus]="true" />
        </div>
        <div>
          <label class="tq-etiqueta" for="usuario">Usuario</label>
          <input pInputText id="usuario" formControlName="usuario" autocomplete="username" [fluid]="true"
                 autocapitalize="none" spellcheck="false" />
          @if (formulario.controls.usuario.touched && formulario.controls.usuario.hasError('pattern')) {
            <small class="text-[var(--color-err)]">De 3 a 40 letras, números, punto o guion, sin espacios.</small>
          } @else {
            <small class="text-[var(--color-texto-3)]">Ejemplo: admin</small>
          }
        </div>
        <div>
          <label class="tq-etiqueta" for="password">Contraseña</label>
          <p-password inputId="password" formControlName="password" [feedback]="false" [toggleMask]="true"
                      [fluid]="true" autocomplete="new-password" />
          <small [class]="formulario.controls.password.touched && formulario.controls.password.invalid
                         ? 'text-[var(--color-err)]' : 'text-[var(--color-texto-3)]'">Mínimo {{ minima }} caracteres. Evite contraseñas comunes y su nombre de usuario.</small>
        </div>
        <div>
          <label class="tq-etiqueta" for="confirmacion">Repita la contraseña</label>
          <p-password inputId="confirmacion" formControlName="confirmacion" [feedback]="false" [toggleMask]="true"
                      [fluid]="true" autocomplete="new-password" />
          @if (formulario.hasError('noCoinciden') && formulario.controls.confirmacion.touched) {
            <small class="text-[var(--color-err)]">Las contraseñas no coinciden.</small>
          }
        </div>
        @if (error(); as mensaje) {
          <p-message severity="error">{{ mensaje }}</p-message>
        }
        <p-button type="submit" label="Crear administrador" [fluid]="true" [loading]="enviando()" />
      </form>
    </tq-acceso-layout>
  `,
})
export class BienvenidaPage {
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  protected readonly minima = PASSWORD_MINIMA;
  protected readonly formulario = inject(NonNullableFormBuilder).group(
    {
      nombreCompleto: ['', [Validators.required, Validators.maxLength(120)]],
      usuario: ['', [Validators.required, Validators.pattern(PATRON_USUARIO)]],
      password: ['', [Validators.required, Validators.minLength(PASSWORD_MINIMA)]],
      confirmacion: ['', Validators.required],
    },
    { validators: coinciden('password', 'confirmacion') },
  );
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected async crear(): Promise<void> {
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
      const { nombreCompleto, usuario, password } = this.formulario.getRawValue();
      await this.auth.configurarInicial({ nombreCompleto, usuario, password });
      // 05_FLUJOS F8: primero el nombre, el logo y el mensaje de la boleta.
      await this.router.navigate(['/configuracion/boleta'], { queryParams: { inicio: 1 } });
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.codigo === 'YA_CONFIGURADO') {
        await this.router.navigateByUrl('/login');
        return;
      }
      this.error.set(problema.errores?.[0]?.mensaje ?? problema.detail);
    } finally {
      this.enviando.set(false);
    }
  }
}
