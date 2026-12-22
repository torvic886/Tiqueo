import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';

import { Agrupacion, escala, etiquetaPunto, Punto } from './reportes.models';

/** Columnas de boletas entregadas por día o por mes. Una sola serie: el título de la tarjeta la nombra. */
@Component({
  selector: 'tq-grafico-boletas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="grafico" (pointerleave)="activo.set(null)">
      <div class="eje" aria-hidden="true">
        @for (v of ticks(); track v) { <span [style.bottom.%]="(v / tope()) * 100">{{ n(v) }}</span> }
      </div>
      <div class="zona" role="list" [attr.aria-label]="'Boletas entregadas por ' + (agrupacion() === 'MES' ? 'mes' : 'día')">
        @for (v of ticks(); track v) { <i class="linea" [class.base]="v === 0" [style.bottom.%]="(v / tope()) * 100"></i> }
        @for (b of barras(); track b.fecha; let i = $index) {
          <div class="banda" role="listitem" tabindex="0" [attr.aria-label]="b.etiqueta + ': ' + n(b.boletas) + ' boletas'"
               (pointerenter)="activo.set(i)" (focus)="activo.set(i)" (blur)="activo.set(null)">
            <div class="barra" [class.apagada]="activo() !== null && activo() !== i" [style.height.%]="(b.boletas / tope()) * 100"></div>
            @if (b.rotulo) { <span class="rotulo" aria-hidden="true">{{ b.etiqueta }}</span> }
          </div>
        }
        @if (detalle(); as d) {
          <div class="globo" aria-hidden="true" [style.left.%]="d.centro" [style.transform]="d.ajuste">
            <b>{{ n(d.boletas) }}</b> {{ d.boletas === 1 ? 'boleta' : 'boletas' }}<br /><span>{{ d.etiqueta }}</span>
          </div>
        }
      </div>
    </div>
  `,
  styles: `
    .grafico { display: flex; gap: 8px; height: 240px; padding: 18px 16px 34px; }
    .eje { position: relative; width: 38px; flex: none; }
    .eje span { position: absolute; right: 0; transform: translateY(50%); font-size: 12px; color: var(--color-texto-3); font-variant-numeric: tabular-nums; }
    .zona { position: relative; display: flex; flex: 1; min-width: 0; }
    .linea { position: absolute; left: 0; right: 0; height: 1px; background: var(--color-borde); }
    .linea.base { background: var(--color-borde-2); }
    .banda { position: relative; display: flex; flex: 1; min-width: 0; align-items: flex-end; justify-content: center; padding: 0 1px; }
    .barra { width: 100%; max-width: 24px; border-radius: 4px 4px 0 0; background: var(--color-accion); transition: opacity 0.12s; }
    .barra.apagada { opacity: 0.45; }
    .rotulo { position: absolute; top: calc(100% + 8px); left: 50%; transform: translateX(-50%); font-size: 12px; white-space: nowrap; color: var(--color-texto-3); }
    .globo {
      position: absolute; top: -10px; z-index: 1; padding: 7px 10px; border-radius: 8px; pointer-events: none; white-space: nowrap;
      background: var(--color-noche-900); color: #fff; font-size: 13px; box-shadow: 0 4px 14px rgb(15 27 51 / 22%);
    }
    .globo span { color: #c3cee2; font-size: 12px; }
  `,
})
export class GraficoBoletas {
  readonly serie = input.required<Punto[]>();
  readonly agrupacion = input.required<Agrupacion>();

  protected readonly activo = signal<number | null>(null);
  protected readonly ticks = computed(() => escala(Math.max(...this.serie().map((p) => p.boletas), 1)));
  protected readonly tope = computed(() => this.ticks().at(-1)!);
  /** Como mucho seis rótulos en el eje, para que no se encimen en el celular. */
  protected readonly barras = computed(() => {
    const cada = Math.ceil(this.serie().length / 6);
    return this.serie().map((p, i) => ({ ...p, etiqueta: etiquetaPunto(p.fecha, this.agrupacion()), rotulo: i % cada === 0 }));
  });
  protected readonly detalle = computed(() => {
    const i = this.activo();
    const barra = i === null ? undefined : this.barras()[i];
    if (i === null || !barra) {
      return null;
    }
    const centro = ((i + 0.5) / this.barras().length) * 100;
    // En los extremos se alinea hacia adentro para no salirse de la tarjeta.
    return { ...barra, centro, ajuste: `translateX(${centro < 20 ? '0' : centro > 80 ? '-100%' : '-50%'})` };
  });

  protected n(valor: number): string {
    return valor.toLocaleString('es-CO');
  }
}
