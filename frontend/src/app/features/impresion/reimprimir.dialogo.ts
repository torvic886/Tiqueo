import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Checkbox } from 'primeng/checkbox';
import { Dialog } from 'primeng/dialog';
import { InputText } from 'primeng/inputtext';
import { firstValueFrom } from 'rxjs';

import { ImpresionApi } from '../../core/impresora/impresion.api';
import { problemaDe } from '../../core/models/api';
import { numeroBoleta } from '../generar/entregas.models';

export interface BoletaReimprimible {
  id: number;
  numero: number;
  copia: number;
}

const OTRO = 'Otro';
const MOTIVOS = ['Atasco', 'Borrosa', 'Cortada', OTRO];

/** Reimprimir una o varias boletas dañadas (RF-PRN-05, flujo F3). Se abre con la lista y se cierra con null. */
@Component({
  selector: 'tq-reimprimir',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, Button, Checkbox, Dialog, InputText],
  styles: `
    .numeros { display: flex; flex-wrap: wrap; gap: 8px; max-height: 220px; padding: 3px; overflow-y: auto; }
    .retirada { display: flex; align-items: flex-start; gap: 10px; padding: 12px; border: 1px solid var(--color-borde); border-radius: 10px; cursor: pointer; }
  `,
  template: `
    <p-dialog [header]="varias() ? 'Reimprimir boletas' : 'Reimprimir boleta'" [visible]="boletas() !== null"
              (visibleChange)="$event || ocupado() || cerrar.emit()" [modal]="true" [draggable]="false"
              [style]="{ width: 'min(480px, 96vw)' }">
      @if (boletas(); as lista) {
        <form class="flex flex-col gap-4" (ngSubmit)="reimprimir()">
          @if (varias()) {
            <div>
              <span class="tq-etiqueta">¿Cuáles salieron mal?</span>
              <div class="numeros">
                @for (b of lista; track b.id) {
                  <button type="button" class="tq-chip tq-numero" [attr.aria-pressed]="elegidas().has(b.id)" (click)="alternar(b.id)">{{ numero(b.numero) }}</button>
                }
              </div>
            </div>
          } @else {
            <p class="m-0">Boleta <b class="tq-numero">{{ numero(lista[0].numero) }}</b></p>
          }
          <div>
            <span class="tq-etiqueta">Motivo</span>
            <div class="flex flex-wrap gap-2" role="group" aria-label="Motivo">
              @for (m of motivos; track m) {
                <button type="button" class="tq-chip" [attr.aria-pressed]="motivo() === m" (click)="motivo.set(m)">{{ m }}</button>
              }
            </div>
            @if (motivo() === otro) {
              <input pInputText class="mt-2" name="detalle" maxlength="200" autocomplete="off" placeholder="¿Qué pasó?" aria-label="Otro motivo"
                     [fluid]="true" [ngModel]="detalle()" (ngModelChange)="detalle.set($event)" />
            }
          </div>
          <label class="retirada">
            <p-checkbox [binary]="true" name="retirada" inputId="reimp-retirada" [ngModel]="retirada()" (ngModelChange)="retirada.set($event)" />
            <span>
              {{ elegidas().size > 1 ? 'Retiré las boletas dañadas.' : 'Retiré la boleta dañada.' }}
              <small class="tq-ayuda block">El número no cambia. La copia nueva reemplaza a la anterior, que ya no vale en el sorteo.</small>
            </span>
          </label>
          @if (error(); as mensaje) { <small class="tq-error-campo" role="alert">{{ mensaje }}</small> }
          <div class="flex justify-end gap-2">
            <p-button type="button" label="Cancelar" severity="secondary" [text]="true" [disabled]="ocupado()" (onClick)="cerrar.emit()" />
            <p-button type="submit" label="Reimprimir" [disabled]="!completo()" [loading]="ocupado()" />
          </div>
        </form>
      }
    </p-dialog>
  `,
})
export class ReimprimirDialogo {
  private readonly api = inject(ImpresionApi);
  private readonly avisos = inject(MessageService);

  readonly boletas = input.required<readonly BoletaReimprimible[] | null>();
  readonly cerrar = output<void>();
  /** Al menos una boleta quedó en la cola. */
  readonly hecho = output<void>();

  protected readonly numero = numeroBoleta;
  protected readonly motivos = MOTIVOS;
  protected readonly otro = OTRO;
  protected readonly elegidas = signal<ReadonlySet<number>>(new Set());
  protected readonly motivo = signal('');
  protected readonly detalle = signal('');
  protected readonly retirada = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly varias = computed(() => (this.boletas()?.length ?? 0) > 1);
  private readonly motivoFinal = computed(() => (this.motivo() === OTRO ? this.detalle().trim() : this.motivo()));
  protected readonly completo = computed(() => this.elegidas().size > 0 && this.motivoFinal() !== '' && this.retirada());

  constructor() {
    effect(() => {
      const lista = this.boletas();
      untracked(() => {
        this.elegidas.set(new Set(lista?.length === 1 ? [lista[0].id] : []));
        this.motivo.set('');
        this.detalle.set('');
        this.retirada.set(false);
        this.error.set(null);
      });
    });
  }

  protected alternar(id: number): void {
    const copia = new Set(this.elegidas());
    if (!copia.delete(id)) {
      copia.add(id);
    }
    this.elegidas.set(copia);
  }

  protected async reimprimir(): Promise<void> {
    if (!this.completo() || this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    this.error.set(null);
    const pendientes = (this.boletas() ?? []).filter((b) => this.elegidas().has(b.id));
    const enviadas: BoletaReimprimible[] = [];
    try {
      for (const b of pendientes) {
        await firstValueFrom(this.api.reimprimir(b.id, this.motivoFinal(), true));
        enviadas.push(b);
      }
      this.avisar(enviadas);
      this.hecho.emit();
    } catch (e) {
      const problema = problemaDe(e);
      const mensaje = problema.errores?.[0]?.mensaje ?? problema.detail;
      if (enviadas.length) {
        // Las que sí se enviaron no se repiten: se cierra y se dice cuál faltó.
        this.avisar(enviadas);
        this.avisos.add({ severity: 'error', summary: `Falta la ${numeroBoleta(pendientes[enviadas.length].numero)}`, detail: mensaje, key: 'global', life: 10000 });
        this.hecho.emit();
      } else {
        this.error.set(mensaje);
      }
    } finally {
      this.ocupado.set(false);
    }
  }

  private avisar(enviadas: BoletaReimprimible[]): void {
    this.avisos.add({
      severity: 'success',
      summary: enviadas.length === 1 ? 'Boleta enviada a reimprimir' : `${enviadas.length} boletas enviadas a reimprimir`,
      detail: enviadas.map((b) => `${numeroBoleta(b.numero)} (copia ${b.copia + 1})`).join(', '),
      key: 'global',
    });
  }
}
