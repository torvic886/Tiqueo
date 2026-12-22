import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { InputText } from 'primeng/inputtext';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom } from 'rxjs';

import { problemaDe } from '../../core/models/api';
import { SoloDigitosDirective } from '../../shared/formato/solo-digitos.directive';
import { ConfiguracionApi } from './configuracion.api';

/** Ajustes de uso diario (RF-CFG-01). */
@Component({
  selector: 'tq-general-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, Button, InputText, Skeleton, SoloDigitosDirective],
  template: `
    <section class="tq-tarjeta max-w-[560px]">
      <header class="border-b border-[var(--color-borde)] px-4 py-3"><h2 class="m-0 text-[15px] font-semibold">Entrega de boletas</h2></header>
      <div class="p-4">
        @if (fallo()) {
          <p class="m-0 mb-3 text-[var(--color-texto-2)]">No se pudo cargar la configuración.</p>
          <p-button label="Reintentar" [outlined]="true" (onClick)="cargar()" />
        } @else if (cargado()) {
          <form [formGroup]="form" (ngSubmit)="guardar()" novalidate class="flex flex-col gap-4">
            <div>
              <label class="tq-etiqueta" for="g-confirmar">Pedir confirmación si son más de</label>
              <div class="flex items-center gap-2">
                <input pInputText tqSoloDigitos id="g-confirmar" formControlName="confirmar" inputmode="numeric" maxlength="4" autocomplete="off"
                       class="tq-num w-24" />
                <span>boletas</span>
              </div>
              @if (confirmar.touched && confirmar.invalid) {
                <small class="tq-error-campo">Escriba un número entre 1 y 1000.</small>
              }
              <small class="tq-ayuda">Evita entregas por error al digitar, por ejemplo 50 en lugar de 5.</small>
            </div>
            <div class="flex justify-end"><p-button type="submit" label="Guardar" [loading]="guardando()" /></div>
          </form>
        } @else {
          <p-skeleton height="40px" />
        }
      </div>
    </section>
  `,
})
export class GeneralPage implements OnInit {
  private readonly api = inject(ConfiguracionApi);
  private readonly avisos = inject(MessageService);

  protected readonly cargado = signal(false);
  protected readonly fallo = signal(false);
  protected readonly guardando = signal(false);
  protected readonly confirmar = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.min(1), Validators.max(1000)],
  });
  protected readonly form = new FormGroup({ confirmar: this.confirmar });

  ngOnInit(): void {
    void this.cargar();
  }

  protected async cargar(): Promise<void> {
    this.fallo.set(false);
    try {
      this.confirmar.reset(String((await firstValueFrom(this.api.ajustes())).confirmarCantidadMayorA));
      this.cargado.set(true);
    } catch {
      this.fallo.set(true);
    }
  }

  protected async guardar(): Promise<void> {
    if (this.confirmar.invalid) {
      this.confirmar.markAsTouched();
      return;
    }
    if (this.guardando()) {
      return;
    }
    this.guardando.set(true);
    try {
      await firstValueFrom(this.api.guardar({ confirmarCantidadMayorA: Number(this.confirmar.value) }));
      this.avisos.add({ severity: 'success', summary: 'Cambios guardados', key: 'global' });
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.status !== 0 && problema.status < 500) {
        this.avisos.add({ severity: 'error', summary: 'No se guardó', detail: problema.errores?.[0]?.mensaje ?? problema.detail, key: 'global' });
      }
    } finally {
      this.guardando.set(false);
    }
  }
}
