import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Skeleton } from 'primeng/skeleton';

import { BoletasRifa } from '../historial/historial.models';

/** Cuántas boletas vigentes tiene el cliente en cada rifa y en total (RF-CLI-05, D-22). */
@Component({
  selector: 'tq-boletas-por-rifa',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, Skeleton],
  template: `
    @if (rifas(); as lista) {
      <ul>
        @for (r of lista; track r.rifaId) {
          <li>
            <div class="min-w-0">
              <a [routerLink]="['/rifas', r.rifaId]">{{ r.rifa }}</a>
              <div class="tq-ayuda m-0">
                Sorteo {{ r.fechaSorteo | date: 'dd/MM/yyyy' : 'UTC' }}
                @if (r.anuladas) { · {{ r.anuladas.toLocaleString('es-CO') }} {{ r.anuladas === 1 ? 'anulada' : 'anuladas' }} }
              </div>
            </div>
            <span class="n tq-num">{{ r.emitidas.toLocaleString('es-CO') }}</span>
          </li>
        }
        @if (lista.length > 1) {
          <li class="total"><span>Total</span><span class="n tq-num">{{ total().toLocaleString('es-CO') }}</span></li>
        }
      </ul>
    } @else {
      <div class="p-5" role="status" aria-label="Cargando"><p-skeleton height="38px" /></div>
    }
  `,
  styles: `
    ul { list-style: none; margin: 0; padding: 0; }
    li { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 20px; }
    li + li { border-top: 1px solid var(--color-borde); }
    a { color: var(--color-texto); font-weight: 600; text-decoration: none; overflow-wrap: anywhere; }
    a:hover { color: var(--color-accion-600); text-decoration: underline; }
    .n { font-size: 17px; font-weight: 650; }
    .total { font-weight: 600; background: var(--color-fondo); }
  `,
})
export class BoletasPorRifa {
  /** `null` mientras carga. */
  readonly rifas = input.required<BoletasRifa[] | null>();

  protected readonly total = computed(() => this.rifas()?.reduce((suma, r) => suma + r.emitidas, 0) ?? 0);
}
