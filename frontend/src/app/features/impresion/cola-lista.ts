import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, effect, inject, input, output, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { LucidePrinter } from '@lucide/angular';
import { ConfirmationService, MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { ConfirmDialog } from 'primeng/confirmdialog';
import { Message } from 'primeng/message';
import { Paginator, PaginatorState } from 'primeng/paginator';
import { firstValueFrom, Subscription } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { ImpresionApi } from '../../core/impresora/impresion.api';
import { EstadoTrabajo, FilaTrabajo, FiltrosCola, PaginaTrabajos } from '../../core/impresora/impresion.models';
import { ImpresoraStore } from '../../core/impresora/impresora.store';
import { problemaDe } from '../../core/models/api';
import { EsqueletoTabla } from '../../shared/esqueleto/esqueleto-tabla';
import { FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { BADGE_IMPRESION, ETIQUETA_IMPRESION, numeroBoleta } from '../generar/entregas.models';
import { FiltrosHistorial } from '../historial/historial.models';

const TAMANO = 20;
const INTERVALO_MS = 4000;
const TIPOS = { ORIGINAL: 'Original', REIMPRESION: 'Reimpresión', PRUEBA: 'Prueba' };

/** Cola e historial de impresión (RF-PRN-07), con reintento. Se actualiza sola. */
@Component({
  selector: 'tq-cola-lista',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, FormsModule, Button, ConfirmDialog, Message, Paginator, EsqueletoTabla, LucidePrinter],
  providers: [ConfirmationService],
  styleUrl: '../historial/lista-historial.css',
  template: `
    @if (impresora.estado(); as e) {
      @if (e.situacion !== 'LISTA') {
        <p-message severity="warn" styleClass="m-[14px] mb-0">{{ e.detalle }}</p-message>
      }
    }
    <div class="chips" role="group" aria-label="Filtrar por estado">
      @for (f of estados; track f.valor) {
        <button type="button" class="tq-chip" [attr.aria-pressed]="estado() === f.valor" (click)="elegir(f.valor)">{{ f.etiqueta }}</button>
      }
      <button type="button" class="tq-chip" [attr.aria-pressed]="soloReimpresiones()" (click)="alternarReimpresiones()">Solo reimpresiones</button>
      @if (auth.esAdmin() && (impresora.estado()?.enCola ?? 0) > 0) {
        <p-button class="ml-auto" label="Vaciar la cola…" severity="danger" size="small" [text]="true" (onClick)="pedirVaciar()" />
      }
    </div>
    @if (error()) {
      <div class="vacio">
        <p>No se pudo cargar la cola de impresión.</p>
        <p-button label="Reintentar" [outlined]="true" (onClick)="recargar()" />
      </div>
    } @else if (resultado(); as r) {
      @if (r.elementos.length === 0) {
        <div class="vacio">
          <svg lucidePrinter class="h-8 w-8 text-[var(--color-texto-3)]"></svg>
          <p>No hay trabajos de impresión que coincidan con los filtros.</p>
        </div>
      } @else {
        <div class="contenedor-tabla">
          <table class="tq-tabla">
            <thead>
              <tr><th>Número</th><th>Participante</th><th>Tipo</th><th>Solicitada</th><th>Estado</th><th><span class="sr-only">Acciones</span></th></tr>
            </thead>
            <tbody>
              @for (t of r.elementos; track t.id) {
                <tr>
                  <td>
                    @if (t.boletaId; as boleta) {
                      <button type="button" class="enlace tq-numero" (click)="abrir.emit(boleta)">{{ numero(t.numero!) }}</button>
                    } @else { <span class="tq-numero">Prueba</span> }
                  </td>
                  <td class="ancho"><span class="fuerte">{{ t.cliente ?? 'Impresora' }}</span>
                    @if (t.rifa) { <br /><span class="tq-ayuda">{{ t.rifa }}</span> }</td>
                  <td class="menor">{{ tipos[t.tipo] }}@if (t.tipo === 'REIMPRESION') { · copia {{ t.copia }}<br /><span class="tq-ayuda">{{ t.motivo }}</span> }</td>
                  <td class="tq-num menor">{{ t.creadoEn | date: formato : zona }}<br /><span class="tq-ayuda">{{ t.solicitadoPor }}</span></td>
                  <td>
                    <span class="tq-badge" [class]="badge[t.estado]">{{ etiqueta[t.estado] }}</span>
                    @if (t.intentos > 1) { <span class="tq-ayuda"> {{ t.intentos }} intentos</span> }
                    @if (t.error) { <div class="tq-ayuda max-w-[320px]">{{ t.error }}</div> }
                  </td>
                  <td>
                    @if (t.reintentable) {
                      <div class="flex justify-end gap-1">
                        @if (t.estado === 'FALLIDO' && t.boletaId) {
                          <p-button label="Sí salió" size="small" severity="secondary" [text]="true" [disabled]="ocupado() !== null" (onClick)="confirmar(t)" />
                        }
                        <p-button label="Reintentar" size="small" [outlined]="true" [loading]="ocupado() === t.id" (onClick)="reintentar(t)" />
                      </div>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div class="pie">
          <span>{{ r.total.toLocaleString('es-CO') }} {{ r.total === 1 ? 'trabajo' : 'trabajos' }}</span>
          @if (r.total > r.tamano) {
            <p-paginator [rows]="r.tamano" [totalRecords]="r.total" [first]="r.pagina * r.tamano" [pageLinkSize]="3" (onPageChange)="cambiarPagina($event)" />
          }
        </div>
      }
    } @else {
      <tq-esqueleto-tabla [filas]="8" [columnas]="5" />
    }
    <p-confirmdialog />
  `,
})
export class ColaLista {
  private readonly api = inject(ImpresionApi);
  private readonly avisos = inject(MessageService);
  private readonly confirmacion = inject(ConfirmationService);
  protected readonly auth = inject(AuthStore);
  protected readonly impresora = inject(ImpresoraStore);

  readonly filtros = input.required<FiltrosHistorial>();
  readonly abrir = output<number>();

  protected readonly numero = numeroBoleta;
  protected readonly etiqueta = ETIQUETA_IMPRESION;
  protected readonly badge = BADGE_IMPRESION;
  protected readonly tipos = TIPOS;
  protected readonly formato = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;
  protected readonly estados: readonly { valor: EstadoTrabajo | null; etiqueta: string }[] = [
    { valor: null, etiqueta: 'Todos' },
    { valor: 'PENDIENTE', etiqueta: 'En cola' },
    { valor: 'FALLIDO', etiqueta: 'Fallidas' },
    { valor: 'IMPRESO', etiqueta: 'Impresas' },
    { valor: 'CANCELADO', etiqueta: 'Canceladas' },
  ];

  protected readonly estado = signal<EstadoTrabajo | null>(null);
  protected readonly soloReimpresiones = signal(false);
  protected readonly resultado = signal<PaginaTrabajos | null>(null);
  protected readonly error = signal(false);
  protected readonly ocupado = signal<number | null>(null);
  private pagina = 0;
  private consulta: Subscription | null = null;

  private readonly consultados = computed<FiltrosCola>(() => {
    const { rifa, q, desde, hasta } = this.filtros();
    return { rifa, q, desde, hasta, estado: this.estado(), tipo: this.soloReimpresiones() ? 'REIMPRESION' : null };
  });

  constructor() {
    effect(() => {
      this.consultados();
      untracked(() => {
        this.pagina = 0;
        this.recargar();
      });
    });
    const reloj = setInterval(() => !document.hidden && this.ocupado() === null && this.recargar(), INTERVALO_MS);
    inject(DestroyRef).onDestroy(() => {
      clearInterval(reloj);
      this.consulta?.unsubscribe();
    });
  }

  recargar(): void {
    this.consulta?.unsubscribe();
    this.consulta = this.api.trabajos(this.consultados(), this.pagina, TAMANO).subscribe({
      next: (r) => {
        this.resultado.set(r);
        this.error.set(false);
      },
      error: () => this.error.set(true),
    });
  }

  protected elegir(estado: EstadoTrabajo | null): void {
    this.estado.set(estado);
  }

  protected alternarReimpresiones(): void {
    this.soloReimpresiones.update((v) => !v);
  }

  protected cambiarPagina(evento: PaginatorState): void {
    this.pagina = evento.page ?? 0;
    this.recargar();
  }

  protected reintentar(t: FilaTrabajo): Promise<void> {
    return this.hacer(t.id, async () => {
      await firstValueFrom(this.api.reintentar(t.id));
      return { summary: 'De nuevo en la cola', detail: t.numero === null ? 'Prueba de impresora' : numeroBoleta(t.numero) };
    });
  }

  protected confirmar(t: FilaTrabajo): Promise<void> {
    return this.hacer(t.id, async () => {
      await firstValueFrom(this.api.confirmar(t.id));
      return { summary: 'Marcada como impresa', detail: numeroBoleta(t.numero!) };
    });
  }

  protected pedirVaciar(): void {
    this.confirmacion.confirm({
      header: 'Vaciar la cola',
      message: 'Se cancelan todas las boletas en cola, de todas las rifas y operadores. Conservan su número y se pueden reintentar una por una.',
      acceptLabel: 'Vaciar la cola',
      rejectLabel: 'Volver',
      acceptButtonProps: { severity: 'danger' },
      rejectButtonProps: { severity: 'secondary', text: true },
      accept: () =>
        void this.hacer(-1, async () => {
          const { canceladas } = await firstValueFrom(this.api.vaciar());
          return { summary: 'Cola vaciada', detail: canceladas === 1 ? '1 boleta cancelada' : `${canceladas} boletas canceladas` };
        }),
    });
  }

  private async hacer(id: number, accion: () => Promise<{ summary: string; detail: string }>): Promise<void> {
    if (this.ocupado() !== null) {
      return;
    }
    this.ocupado.set(id);
    try {
      this.avisos.add({ severity: 'success', key: 'global', ...(await accion()) });
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.status === 404 || problema.status === 409) {
        this.avisos.add({ severity: 'warn', summary: 'No se pudo', detail: problema.detail, key: 'global' });
      }
    } finally {
      this.ocupado.set(null);
      this.recargar();
      void this.impresora.recargar();
    }
  }
}
