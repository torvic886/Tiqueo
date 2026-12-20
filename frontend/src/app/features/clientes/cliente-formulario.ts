import { ChangeDetectionStrategy, Component, effect, inject, input, output } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Button } from 'primeng/button';
import { Checkbox } from 'primeng/checkbox';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';

import { SoloDigitosDirective } from '../../shared/formato/solo-digitos.directive';
import { DatosClienteForm, NuevoCliente } from './clientes.models';

/** Mismas reglas que el backend (DatosCliente) y la base de datos (V2): RN-CLI-01 y RN-CLI-02. */
export const PATRON_CEDULA = /^\d{4,10}$/;
export const PATRON_TELEFONO = /^\d{7,10}$/;
const MAX_NOMBRE = 80;

/**
 * Formulario de cliente (RF-CLI-01 y 03). Componente de presentación: no llama a la API.
 * En modo "nuevo" incluye la casilla de autorización de datos (D-25). Se reutiliza en Generar (F5).
 */
@Component({
  selector: 'tq-cliente-formulario',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, InputText, Checkbox, Button, Message, SoloDigitosDirective],
  template: `
    <form [formGroup]="formulario" (ngSubmit)="enviar()" class="flex flex-col gap-4" novalidate>
      <div>
        <label class="tq-etiqueta" for="cli-cedula">Cédula</label>
        <input pInputText tqSoloDigitos id="cli-cedula" formControlName="cedula" maxlength="20" [fluid]="true"
               class="tq-numero" [invalid]="invalido('cedula')" />
        @if (error('cedula'); as mensaje) {
          <small class="tq-error-campo">{{ mensaje }}</small>
        }
      </div>
      <div class="grid gap-4 sm:grid-cols-2">
        <div>
          <label class="tq-etiqueta" for="cli-nombres">Nombres</label>
          <input pInputText id="cli-nombres" formControlName="nombres" maxlength="80" autocomplete="off"
                 autocapitalize="words" [fluid]="true" [invalid]="invalido('nombres')" />
          @if (error('nombres'); as mensaje) {
            <small class="tq-error-campo">{{ mensaje }}</small>
          }
        </div>
        <div>
          <label class="tq-etiqueta" for="cli-apellidos">Apellidos</label>
          <input pInputText id="cli-apellidos" formControlName="apellidos" maxlength="80" autocomplete="off"
                 autocapitalize="words" [fluid]="true" [invalid]="invalido('apellidos')" />
          @if (error('apellidos'); as mensaje) {
            <small class="tq-error-campo">{{ mensaje }}</small>
          }
        </div>
      </div>
      <div>
        <label class="tq-etiqueta" for="cli-telefono">Teléfono</label>
        <input pInputText tqSoloDigitos id="cli-telefono" formControlName="telefono" maxlength="20" [fluid]="true"
               class="tq-numero" [invalid]="invalido('telefono')" />
        @if (error('telefono'); as mensaje) {
          <small class="tq-error-campo">{{ mensaje }}</small>
        } @else {
          <small class="tq-ayuda">De 7 a 10 dígitos.</small>
        }
      </div>
      @if (modo() === 'nuevo') {
        <label class="flex items-start gap-3 rounded-lg border border-[var(--color-borde)] p-3 cursor-pointer">
          <p-checkbox formControlName="autorizaDatos" [binary]="true" inputId="cli-autoriza" />
          <span>
            <span class="font-semibold">Autorizó el tratamiento de datos personales</span>
            <small class="tq-ayuda m-0">Sin esta autorización el cliente queda registrado, pero no puede recibir boletas.</small>
          </span>
        </label>
      }
      @if (mensajeError(); as mensaje) {
        <p-message severity="error">{{ mensaje }}</p-message>
      }
      <div class="flex justify-end gap-2">
        <p-button type="button" label="Cancelar" severity="secondary" [text]="true" (onClick)="cancelar.emit()" />
        <p-button type="submit" [label]="modo() === 'nuevo' ? 'Registrar cliente' : 'Guardar cambios'"
                  [loading]="enviando()" />
      </div>
    </form>
  `,
})
export class ClienteFormulario {
  /** Datos iniciales: en "editar" los del cliente; en "nuevo", por ejemplo, la cédula ya digitada. */
  readonly inicial = input<Partial<DatosClienteForm> | null>(null);
  readonly modo = input<'nuevo' | 'editar'>('nuevo');
  readonly enviando = input(false);
  /** Errores del backend por campo (respuesta VALIDACION o CEDULA_DUPLICADA). */
  readonly erroresServidor = input<Record<string, string>>({});
  readonly mensajeError = input<string | null>(null);

  readonly guardar = output<NuevoCliente>();
  readonly cancelar = output<void>();

  protected readonly formulario = inject(NonNullableFormBuilder).group({
    cedula: ['', [Validators.required, Validators.pattern(PATRON_CEDULA)]],
    nombres: ['', [Validators.required, Validators.maxLength(MAX_NOMBRE), Validators.pattern(/\S/)]],
    apellidos: ['', [Validators.required, Validators.maxLength(MAX_NOMBRE), Validators.pattern(/\S/)]],
    telefono: ['', [Validators.required, Validators.pattern(PATRON_TELEFONO)]],
    autorizaDatos: [false],
  });

  constructor() {
    effect(() => {
      const datos = this.inicial();
      this.formulario.reset({ cedula: '', nombres: '', apellidos: '', telefono: '', autorizaDatos: false, ...datos });
    });
  }

  protected invalido(campo: 'cedula' | 'nombres' | 'apellidos' | 'telefono'): boolean {
    return this.error(campo) !== null;
  }

  protected error(campo: 'cedula' | 'nombres' | 'apellidos' | 'telefono'): string | null {
    const control = this.formulario.controls[campo];
    if (control.touched && control.invalid) {
      return mensajeLocal(campo, !control.hasError('maxlength'));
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
      cedula: valor.cedula,
      nombres: valor.nombres.trim().replace(/\s+/g, ' '),
      apellidos: valor.apellidos.trim().replace(/\s+/g, ' '),
      telefono: valor.telefono,
      autorizaDatos: valor.autorizaDatos,
    });
  }
}

function mensajeLocal(campo: 'cedula' | 'nombres' | 'apellidos' | 'telefono', vacio: boolean): string {
  switch (campo) {
    case 'cedula':
      return 'La cédula debe tener de 4 a 10 dígitos.';
    case 'telefono':
      return 'El teléfono debe tener de 7 a 10 dígitos.';
    case 'nombres':
      return vacio ? 'Escriba los nombres.' : `Máximo ${MAX_NOMBRE} caracteres.`;
    case 'apellidos':
      return vacio ? 'Escriba los apellidos.' : `Máximo ${MAX_NOMBRE} caracteres.`;
  }
}
