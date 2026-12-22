import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, output, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Dialog } from 'primeng/dialog';
import { Skeleton } from 'primeng/skeleton';
import { Textarea } from 'primeng/textarea';
import { firstValueFrom } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { problemaDe } from '../../core/models/api';
import { FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { BADGE_IMPRESION, ETIQUETA_IMPRESION, numeroBoleta, rangoBoletas } from '../generar/entregas.models';
import { ReimprimirDialogo } from '../impresion/reimprimir.dialogo';
import { ImpresionApi } from '../../core/impresora/impresion.api';
import { HistorialApi } from './historial.api';
import { DetalleBoleta } from './historial.models';

/** Detalle de una boleta y su anulación (RF-HIS-02 y 03, flujo F4). Se abre con el id y se cierra con null. */
@Component({
  selector: 'tq-boleta-detalle',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, FormsModule, RouterLink, Button, Dialog, Skeleton, Textarea, ReimprimirDialogo],
  // PrimeNG ignora Esc mientras haya un aviso (toast) por encima del diálogo.
  host: { '(document:keydown.escape)': 'escape()' },
  styles: `
    .datos { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 14px 20px; margin: 0; }
    dt { font-size: 12px; font-weight: 600; letter-spacing: .05em; text-transform: uppercase; color: var(--color-texto-3); margin-bottom: 2px; }
    dd { margin: 0; }
    .num { font-size: 28px; }
    .num.anulada { text-decoration: line-through; color: var(--color-texto-3); }
    .anulacion { padding: 12px 14px; border-radius: 10px; background: var(--color-err-bg); color: var(--color-err); }
    .trabajo { display: flex; flex-wrap: wrap; align-items: center; gap: 4px 10px; padding: 8px 0; border-top: 1px solid var(--color-borde); }
  `,
  template: `
    <p-dialog [header]="anulando() ? 'Anular boleta' : 'Detalle de la boleta'" [visible]="boletaId() !== null"
              (visibleChange)="$event || cerrar.emit()" [modal]="true" [draggable]="false" [dismissableMask]="!anulando()"
              [style]="{ width: 'min(600px, 96vw)' }">
      @if (error(); as mensaje) {
        <p class="m-0">{{ mensaje }}</p>
      } @else if (boleta(); as b) {
        @if (anulando()) {
          <form class="flex flex-col gap-4" (ngSubmit)="anular(b)">
            <p class="m-0">
              Anular la boleta <b class="tq-numero">{{ numero(b.numero) }}</b> de {{ b.cliente }}.
              <b>Esta acción no se puede deshacer</b> y el número no se volverá a usar.
            </p>
            <div>
              <label class="tq-etiqueta" for="motivo-anulacion">Motivo</label>
              <textarea pTextarea id="motivo-anulacion" name="motivo" [(ngModel)]="motivo" rows="3" maxlength="300"
                        [fluid]="true" [invalid]="!!errorMotivo()"></textarea>
              @if (errorMotivo(); as mensaje) { <small class="tq-error-campo">{{ mensaje }}</small> }
            </div>
            <div class="flex justify-end gap-2">
              <p-button type="button" label="Volver" severity="secondary" [text]="true" (onClick)="anulando.set(false)" />
              <p-button type="submit" label="Anular boleta" severity="danger" [loading]="ocupado()" />
            </div>
          </form>
        } @else {
          <div class="flex flex-col gap-4">
            <div class="flex flex-wrap items-center gap-3">
              <span class="tq-numero num" [class.anulada]="b.anulacion">{{ numero(b.numero) }}</span>
              @if (b.anulacion) {
                <span class="tq-badge tq-badge-err">Anulada</span>
              } @else {
                <span class="tq-badge tq-badge-ok">Emitida</span>
              }
              @if (b.ganadora) { <span class="tq-badge tq-badge-ok">Ganadora</span> }
              @if (b.copia > 1) { <span class="tq-badge tq-badge-pend">Copia {{ b.copia }}</span> }
            </div>
            @if (b.anulacion; as a) {
              <div class="anulacion">
                <b>{{ a.motivo }}</b><br />
                Anulada por {{ a.usuario }} · {{ a.creadoEn | date: formato : zona }}
              </div>
            }
            <dl class="datos">
              <div><dt>Participante</dt><dd><a [routerLink]="['/clientes', b.clienteId]" (click)="cerrar.emit()">{{ b.cliente }}</a><br /><span class="tq-num">C.C. {{ b.cedula }}</span></dd></div>
              <div><dt>Rifa</dt><dd>{{ b.rifa }}</dd></div>
              <div><dt>Premio</dt><dd>{{ b.premio }}</dd></div>
              <div><dt>Entregada</dt><dd>{{ b.creadoEn | date: formato : zona }}<br />por {{ b.usuario }}</dd></div>
              <div><dt>Entrega</dt><dd>{{ b.entregaCantidad }} {{ b.entregaCantidad === 1 ? 'boleta' : 'boletas' }}<br /><span class="tq-numero">{{ rango(b.entregaDesde, b.entregaHasta) }}</span></dd></div>
            </dl>
            <div>
              <span class="tq-etiqueta">Impresión</span>
              @for (t of b.trabajos; track t.id) {
                <div class="trabajo">
                  <span class="tq-badge" [class]="badge[t.estado]">{{ etiqueta[t.estado] }}</span>
                  <span>{{ t.copia > 1 ? 'Reimpresión · copia ' + t.copia : 'Original' }}</span>
                  <span class="text-[var(--color-texto-3)]">{{ t.creadoEn | date: formato : zona }} · {{ t.solicitadoPor }}</span>
                  @if (t.motivo) { <span>{{ t.motivo }}</span> }
                  @if (t.error) { <span class="tq-error-campo">{{ t.error }}</span> }
                </div>
              } @empty {
                <p class="tq-ayuda">Sin trabajos de impresión.</p>
              }
            </div>
            @if (!b.anulacion && !b.ganadora) {
              <div class="flex flex-wrap justify-end gap-2">
                @if (auth.esAdmin()) {
                  <p-button label="Anular boleta…" severity="danger" [outlined]="true" (onClick)="pedirMotivo()" />
                }
                @if (b.trabajos.at(-1); as t) {
                  @if (t.estado === 'FALLIDO' || t.estado === 'CANCELADO') {
                    <p-button label="Reintentar impresión" [loading]="ocupado()" (onClick)="reintentar(b, t.id)" />
                  } @else if (t.estado === 'IMPRESO') {
                    <p-button label="Reimprimir…" [outlined]="true" (onClick)="reimprimiendo.set([b])" />
                  }
                }
              </div>
            }
          </div>
        }
      } @else {
        <div role="status" aria-label="Cargando" class="flex flex-col gap-4">
          <p-skeleton width="140px" height="30px" /><p-skeleton height="80px" /><p-skeleton height="50px" />
        </div>
      }
    </p-dialog>
    <tq-reimprimir [boletas]="reimprimiendo()" (cerrar)="reimprimiendo.set(null)" (hecho)="reimpresa()" />
  `,
})
export class BoletaDetalleDialogo {
  private readonly api = inject(HistorialApi);
  private readonly impresion = inject(ImpresionApi);
  private readonly avisos = inject(MessageService);
  protected readonly auth = inject(AuthStore);

  readonly boletaId = input.required<number | null>();
  readonly cerrar = output<void>();
  readonly cambio = output<void>();

  protected readonly numero = numeroBoleta;
  protected readonly rango = rangoBoletas;
  protected readonly etiqueta = ETIQUETA_IMPRESION;
  protected readonly badge = BADGE_IMPRESION;
  protected readonly formato = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;

  protected readonly boleta = signal<DetalleBoleta | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly anulando = signal(false);
  protected readonly reimprimiendo = signal<DetalleBoleta[] | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly errorMotivo = signal<string | null>(null);
  protected motivo = '';

  constructor() {
    effect(() => {
      const id = this.boletaId();
      untracked(() => {
        this.boleta.set(null);
        this.error.set(null);
        this.anulando.set(false);
        this.reimprimiendo.set(null);
        if (id !== null) {
          void this.cargar(id);
        }
      });
    });
  }

  protected escape(): void {
    if (this.boletaId() !== null && !this.ocupado() && this.reimprimiendo() === null) {
      this.cerrar.emit();
    }
  }

  protected pedirMotivo(): void {
    this.motivo = '';
    this.errorMotivo.set(null);
    this.anulando.set(true);
    setTimeout(() => document.getElementById('motivo-anulacion')?.focus());
  }

  protected async anular(b: DetalleBoleta): Promise<void> {
    if (this.ocupado()) {
      return;
    }
    if (!this.motivo.trim()) {
      this.errorMotivo.set('Escriba el motivo de la anulación.');
      return;
    }
    this.ocupado.set(true);
    try {
      this.boleta.set(await firstValueFrom(this.api.anular(b.id, this.motivo)));
      this.anulando.set(false);
      this.avisos.add({ severity: 'success', summary: 'Boleta anulada', detail: `${numeroBoleta(b.numero)} · ${b.cliente}`, key: 'global' });
      this.cambio.emit();
    } catch (e) {
      const problema = problemaDe(e);
      this.errorMotivo.set(problema.errores?.[0]?.mensaje ?? problema.detail);
    } finally {
      this.ocupado.set(false);
    }
  }

  protected reimpresa(): void {
    this.reimprimiendo.set(null);
    this.cambio.emit();
    const id = this.boletaId();
    if (id !== null) {
      void this.cargar(id);
    }
  }

  protected async reintentar(b: DetalleBoleta, trabajo: number): Promise<void> {
    if (this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    try {
      await firstValueFrom(this.impresion.reintentar(trabajo));
      this.avisos.add({ severity: 'success', summary: 'De nuevo en la cola', detail: numeroBoleta(b.numero), key: 'global' });
      this.cambio.emit();
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.status === 404 || problema.status === 409) {
        this.avisos.add({ severity: 'warn', summary: 'No se reintentó', detail: problema.detail, key: 'global' });
      }
    } finally {
      this.ocupado.set(false);
    }
    await this.cargar(b.id);
  }

  private async cargar(id: number): Promise<void> {
    try {
      const boleta = await firstValueFrom(this.api.boleta(id));
      if (this.boletaId() === id) {
        this.boleta.set(boleta);
      }
    } catch (e) {
      if (this.boletaId() === id) {
        this.error.set(problemaDe(e).detail);
      }
    }
  }
}
