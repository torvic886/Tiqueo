import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, output, signal, untracked } from '@angular/core';
import { Dialog } from 'primeng/dialog';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom } from 'rxjs';

import { problemaDe } from '../../core/models/api';
import { FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { EntregasApi } from '../generar/entregas.api';
import { DetalleEntrega, numeroBoleta, rangoBoletas } from '../generar/entregas.models';

/** Una entrega con sus boletas (RF-HIS-04). Al elegir una boleta se abre su detalle. */
@Component({
  selector: 'tq-entrega-detalle',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, Dialog, Skeleton],
  styles: `
    .numeros { display: flex; flex-wrap: wrap; gap: 8px; max-height: 300px; overflow-y: auto; }
    .numeros button { padding: 6px 10px; border-radius: 8px; border: 1px solid var(--color-borde-2); background: #fff; color: inherit; cursor: pointer; }
    .numeros button:hover { border-color: var(--color-accion); }
    .numeros .anulada { text-decoration: line-through; color: var(--color-err); background: var(--color-err-bg); }
  `,
  template: `
    <p-dialog header="Entrega" [visible]="entregaId() !== null" (visibleChange)="$event || cerrar.emit()" [modal]="true"
              [draggable]="false" [dismissableMask]="true" [style]="{ width: 'min(600px, 96vw)' }">
      @if (error(); as mensaje) {
        <p class="m-0">{{ mensaje }}</p>
      } @else if (entrega(); as e) {
        <p class="mt-0">
          <b>{{ e.cliente }}</b> · <span class="tq-num">C.C. {{ e.cedula }}</span><br />
          {{ e.rifa }} · {{ e.premio }}<br />
          {{ e.creadoEn | date: formato : zona }} · {{ e.usuario }}
        </p>
        <span class="tq-etiqueta">{{ e.cantidad }} {{ e.cantidad === 1 ? 'boleta' : 'boletas' }} · {{ rango(e.numeroDesde, e.numeroHasta) }}</span>
        <div class="numeros">
          @for (b of e.boletas; track b.id) {
            <button type="button" class="tq-numero" [class.anulada]="b.estado === 'ANULADA'"
                    [attr.aria-label]="'Boleta ' + numero(b.numero) + (b.estado === 'ANULADA' ? ', anulada' : '')"
                    (click)="abrirBoleta.emit(b.id)">{{ numero(b.numero) }}</button>
          }
        </div>
      } @else {
        <div role="status" aria-label="Cargando" class="flex flex-col gap-3"><p-skeleton width="60%" /><p-skeleton height="70px" /></div>
      }
    </p-dialog>
  `,
})
export class EntregaDetalleDialogo {
  private readonly api = inject(EntregasApi);

  readonly entregaId = input.required<number | null>();
  readonly cerrar = output<void>();
  readonly abrirBoleta = output<number>();

  protected readonly numero = numeroBoleta;
  protected readonly rango = rangoBoletas;
  protected readonly formato = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;
  protected readonly entrega = signal<DetalleEntrega | null>(null);
  protected readonly error = signal<string | null>(null);

  constructor() {
    effect(() => {
      const id = this.entregaId();
      untracked(() => {
        this.entrega.set(null);
        this.error.set(null);
        if (id !== null) {
          void this.cargar(id);
        }
      });
    });
  }

  private async cargar(id: number): Promise<void> {
    try {
      const entrega = await firstValueFrom(this.api.detalle(id));
      if (this.entregaId() === id) {
        this.entrega.set(entrega);
      }
    } catch (e) {
      if (this.entregaId() === id) {
        this.error.set(problemaDe(e).detail);
      }
    }
  }
}
