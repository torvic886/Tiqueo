import { ChangeDetectionStrategy, Component, effect, inject, input, output } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Button } from 'primeng/button';
import { DatePicker } from 'primeng/datepicker';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { Textarea } from 'primeng/textarea';

import { DatosRifa } from '../../core/rifas/rifas.models';
import { aIso, deIso } from '../../shared/formato/fecha-iso';

type Campo = 'nombre' | 'fechaSorteo' | 'autorizacion' | 'descripcion';

/**
 * Formulario de rifa (RF-RIF-01 y 04). Mismas reglas que el backend (DatosRifa). Componente de presentación.
 * Con boletas entregadas la autorización queda bloqueada, porque ya está impresa (D-24).
 */
@Component({
  selector: 'tq-rifa-formulario',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, InputText, DatePicker, Textarea, Button, Message],
  template: `
    <form [formGroup]="formulario" (ngSubmit)="enviar()" class="flex flex-col gap-4" novalidate>
      @if (conBoletas()) {
        <p-message severity="warn">Las boletas ya impresas no cambian; las reimpresiones usarán los datos nuevos.</p-message>
      }
      <div>
        <label class="tq-etiqueta" for="rifa-nombre">Nombre de la rifa</label>
        <input pInputText id="rifa-nombre" formControlName="nombre" maxlength="120" autocomplete="off" [fluid]="true"
               [invalid]="!!error('nombre')" />
        @if (error('nombre'); as mensaje) {
          <small class="tq-error-campo">{{ mensaje }}</small>
        } @else {
          <small class="tq-ayuda">Por ejemplo: Rifa Navideña 2026. Se imprime en la boleta.</small>
        }
      </div>
      <div class="grid gap-4 sm:grid-cols-2">
        <div>
          <label class="tq-etiqueta" for="rifa-fecha">Fecha del sorteo</label>
          <p-datepicker inputId="rifa-fecha" formControlName="fechaSorteo" dateFormat="dd/mm/yy" [showIcon]="true"
                        [fluid]="true" appendTo="body" [invalid]="!!error('fechaSorteo')" />
          @if (error('fechaSorteo'); as mensaje) {
            <small class="tq-error-campo">{{ mensaje }}</small>
          }
        </div>
        <div>
          <label class="tq-etiqueta" for="rifa-autorizacion">Autorización <span class="opcional">(opcional)</span></label>
          <input pInputText id="rifa-autorizacion" formControlName="autorizacion" maxlength="120" autocomplete="off"
                 [fluid]="true" [invalid]="!!error('autorizacion')" />
          @if (error('autorizacion'); as mensaje) {
            <small class="tq-error-campo">{{ mensaje }}</small>
          } @else {
            <small class="tq-ayuda">{{ conBoletas() ? 'Ya está impresa en las boletas.' : 'Se imprime en la boleta.' }}</small>
          }
        </div>
      </div>
      <div>
        <label class="tq-etiqueta" for="rifa-descripcion">Descripción <span class="opcional">(opcional)</span></label>
        <textarea pTextarea id="rifa-descripcion" formControlName="descripcion" rows="3" maxlength="1000"
                  [fluid]="true" [autoResize]="true"></textarea>
      </div>
      @if (mensajeError(); as mensaje) {
        <p-message severity="error">{{ mensaje }}</p-message>
      }
      <div class="flex justify-end gap-2">
        <p-button type="button" label="Cancelar" severity="secondary" [text]="true" (onClick)="cancelar.emit()" />
        <p-button type="submit" [label]="modo() === 'nueva' ? 'Crear rifa' : 'Guardar cambios'" [loading]="enviando()" />
      </div>
    </form>
  `,
  styles: `.opcional { font-weight: 400; text-transform: none; letter-spacing: 0; color: var(--color-texto-3); }`,
})
export class RifaFormulario {
  readonly inicial = input<Partial<DatosRifa> | null>(null);
  readonly modo = input<'nueva' | 'editar'>('nueva');
  readonly conBoletas = input(false);
  readonly enviando = input(false);
  readonly erroresServidor = input<Record<string, string>>({});
  readonly mensajeError = input<string | null>(null);

  readonly guardar = output<DatosRifa>();
  readonly cancelar = output<void>();

  protected readonly formulario = inject(NonNullableFormBuilder).group({
    nombre: ['', [Validators.required, Validators.maxLength(120), Validators.pattern(/\S/)]],
    fechaSorteo: this.fechaControl(),
    autorizacion: ['', [Validators.maxLength(120)]],
    descripcion: ['', [Validators.maxLength(1000)]],
  });

  constructor() {
    effect(() => {
      const datos = this.inicial();
      this.formulario.reset({
        nombre: datos?.nombre ?? '',
        fechaSorteo: deIso(datos?.fechaSorteo),
        autorizacion: datos?.autorizacion ?? '',
        descripcion: datos?.descripcion ?? '',
      });
      if (this.conBoletas()) {
        this.formulario.controls.autorizacion.disable();
      } else {
        this.formulario.controls.autorizacion.enable();
      }
    });
  }

  protected error(campo: Campo): string | null {
    const control = this.formulario.controls[campo];
    if (control.touched && control.invalid) {
      if (control.hasError('maxlength')) {
        return `Máximo ${campo === 'descripcion' ? 1000 : 120} caracteres.`;
      }
      return campo === 'nombre' ? 'Escriba el nombre de la rifa.' : 'Elija la fecha del sorteo.';
    }
    return this.erroresServidor()[campo] ?? null;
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
      fechaSorteo: aIso(valor.fechaSorteo),
      autorizacion: valor.autorizacion.trim() || null,
      descripcion: valor.descripcion.trim() || null,
    });
  }

  private fechaControl() {
    return inject(NonNullableFormBuilder).control<Date | null>(null, Validators.required);
  }
}
