import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { Skeleton } from 'primeng/skeleton';

/**
 * Esqueleto de una tabla mientras llegan los datos: mantiene el tamaño de la pantalla y evita el salto
 * cuando aparece el contenido. Lo leen los lectores de pantalla como "Cargando".
 */
@Component({
  selector: 'tq-esqueleto-tabla',
  imports: [Skeleton],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { role: 'status', 'aria-live': 'polite', 'aria-label': 'Cargando', '[style.--columnas]': 'columnas()' },
  template: `
    <div class="cabecera">
      @for (c of cols(); track $index) {
        <p-skeleton width="55%" height="10px" />
      }
    </div>
    @for (f of rows(); track $index) {
      <div class="fila">
        @for (c of cols(); track $index; let primera = $first) {
          <p-skeleton [width]="primera ? '70%' : ($index % 2 ? '85%' : '60%')" height="14px" />
        }
      </div>
    }
  `,
  styles: `
    :host { display: block; }
    .cabecera, .fila { display: grid; grid-template-columns: repeat(var(--columnas), minmax(0, 1fr)); gap: 24px;
                       padding: 14px 18px; align-items: center; }
    .cabecera { padding-block: 12px; border-bottom: 1px solid var(--color-borde); }
    .fila + .fila { border-top: 1px solid var(--color-borde); }
  `,
})
export class EsqueletoTabla {
  readonly filas = input(8);
  readonly columnas = input(5);

  protected readonly rows = computed(() => Array.from({ length: this.filas() }));
  protected readonly cols = computed(() => Array.from({ length: this.columnas() }));
}
