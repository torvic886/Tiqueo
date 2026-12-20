import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Message } from 'primeng/message';
import { Password } from 'primeng/password';

import { AuthStore } from '../../core/auth/auth.store';
import { problemaDe } from '../../core/models/api';
import { AccesoLayout } from './acceso-layout';
import { coinciden, PASSWORD_MINIMA } from './validadores';

/** Cambio de contraseña propio (RF-SEG-04). Obligatorio si el administrador la restableció. */
@Component({
  selector: 'tq-cambiar-password-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, AccesoLayout, Password, Button, Message],
  template: `
    <tq-acceso-layout titulo="Cambiar contraseña"
                      [subtitulo]="obligatorio ? 'Debe cambiar su contraseña antes de continuar.' : ''">
      <form [formGroup]="formulario" (ngSubmit)="guardar()" class="flex flex-col gap-4" novalidate>
        <div>
          <label class="tq-etiqueta" for="actual">Contraseña actual</label>
          <p-password inputId="actual" formControlName="actual" [feedback]="false" [toggleMask]="true" [fluid]="true"
                      autocomplete="current-password" [autofocus]="true" />
        </div>
        <div>
          <label class="tq-etiqueta" for="nueva">Nueva contraseña</label>
          <p-password inputId="nueva" formControlName="nueva" [feedback]="false" [toggleMask]="true" [fluid]="true"
                      autocomplete="new-password" />
          <small class="text-[var(--color-texto-3)]">Mínimo {{ minima }} caracteres. Evite contraseñas comunes y su nombre de usuario.</small>
        </div>
        <div>
          <label class="tq-etiqueta" for="confirmacion">Repita la nueva contraseña</label>
          <p-password inputId="confirmacion" formControlName="confirmacion" [feedback]="false" [toggleMask]="true"
                      [fluid]="true" autocomplete="new-password" />
          @if (formulario.hasError('noCoinciden') && formulario.controls.confirmacion.touched) {
            <small class="text-[var(--color-err)]">Las contraseñas no coinciden.</small>
          }
        </div>
        @if (error(); as mensaje) {
          <p-message severity="error">{{ mensaje }}</p-message>
        }
        <div class="flex gap-2">
          @if (!obligatorio) {
            <p-button type="button" label="Volver" severity="secondary" [outlined]="true" (onClick)="volver()" />
          }
          <p-button type="submit" label="Guardar" class="flex-1" [fluid]="true" [loading]="enviando()" />
        </div>
      </form>
    </tq-acceso-layout>
  `,
})
export class CambiarPasswordPage {
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly avisos = inject(MessageService);

  protected readonly minima = PASSWORD_MINIMA;
  protected readonly obligatorio = this.auth.usuario()?.debeCambiarPassword ?? false;
  protected readonly formulario = inject(NonNullableFormBuilder).group(
    {
      actual: ['', Validators.required],
      nueva: ['', [Validators.required, Validators.minLength(PASSWORD_MINIMA)]],
      confirmacion: ['', Validators.required],
    },
    { validators: coinciden('nueva', 'confirmacion') },
  );
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected async guardar(): Promise<void> {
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
      const { actual, nueva } = this.formulario.getRawValue();
      await this.auth.cambiarPassword(actual, nueva);
      this.avisos.add({ severity: 'success', summary: 'Contraseña cambiada', key: 'global' });
      await this.router.navigateByUrl('/');
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.codigo === 'USUARIO_BLOQUEADO' || problema.codigo === 'USUARIO_INACTIVO') {
        this.auth.olvidar();
        await this.router.navigateByUrl('/login');
        return;
      }
      this.error.set(problema.detail);
    } finally {
      this.enviando.set(false);
    }
  }

  protected volver(): void {
    void this.router.navigateByUrl('/');
  }
}
