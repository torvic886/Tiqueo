import { ChangeDetectionStrategy, Component, effect, inject, input, output } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Button } from 'primeng/button';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { Textarea } from 'primeng/textarea';

import { DatosPremio } from '../../core/rifas/rifas.models';

/** Formulario de premio (RF-RIF-02). Mismas reglas que el backend (DatosPremio). */
@Component({
  selector: 'tq-premio-formulario',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, InputText, Textarea, Button, Message],
  template: `
    <form [formGroup]="formulario" (ngSubmit)="enviar()" class="flex flex-col gap-4" novalidate>
      <div>
        <label class="tq-etiqueta" for="premio-nombre">Premio</label>
        <input pInputText id="premio-nombre" formControlName="nombre" maxlength="120" autocomplete="off" [fluid]="true"
               [invalid]="!!error()" />
        @if (error(); as mensaje) {
          <small class="tq-error-campo">{{ mensaje }}</small>
        } @else {
          <small class="tq-ayuda">Por ejemplo: Televisor 55". Se imprime en la boleta.</small>
        }
      </div>
      <div>
        <label class="tq-etiqueta" for="premio-descripcion">Descripción <span class="font-normal normal-case tracking-normal text-[var(--color-texto-3)]">(opcional)</span></label>
        <textarea pTextarea id="premio-descripcion" formControlName="descripcion" rows="2" maxlength="500"
                  [fluid]="true" [autoResize]="true"></textarea>
      </div>
      @if (mensajeError(); as mensaje) {
        <p-message severity="error">{{ mensaje }}</p-message>
      }
      <div class="flex justify-end gap-2">
        <p-button type="button" label="Cancelar" severity="secondary" [text]="true" (onClick)="cancelar.emit()" />
        <p-button type="submit" [label]="textoGuardar()" [loading]="enviando()" />
      </div>
    </form>
  `,
})
export class PremioFormulario {
  readonly inicial = input<Partial<DatosPremio> | null>(null);
  readonly textoGuardar = input('Agregar premio');
  readonly enviando = input(false);
  readonly erroresServidor = input<Record<string, string>>({});
  readonly mensajeError = input<string | null>(null);

  readonly guardar = output<DatosPremio>();
  readonly cancelar = output<void>();

  protected readonly formulario = inject(NonNullableFormBuilder).group({
    nombre: ['', [Validators.required, Validators.maxLength(120), Validators.pattern(/\S/)]],
    descripcion: ['', [Validators.maxLength(500)]],
  });

  constructor() {
    effect(() => {
      const datos = this.inicial();
      this.formulario.reset({ nombre: datos?.nombre ?? '', descripcion: datos?.descripcion ?? '' });
    });
  }

  protected error(): string | null {
    const control = this.formulario.controls.nombre;
    if (control.touched && control.invalid) {
      return control.hasError('maxlength') ? 'Máximo 120 caracteres.' : 'Escriba el nombre del premio.';
    }
    return this.erroresServidor()['nombre'] ?? null;
  }

  protected enviar(): void {
    if (this.enviando()) {
      return;
    }
    if (this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      return;
    }
    const valor = this.formulario.getRawValue();
    this.guardar.emit({
      nombre: valor.nombre.trim().replace(/\s+/g, ' '),
      descripcion: valor.descripcion.trim() || null,
    });
  }
}
