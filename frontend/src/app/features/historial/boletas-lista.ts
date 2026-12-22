import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal, untracked } from '@angular/core';
import { LucideChevronRight, LucideTicket } from '@lucide/angular';
import { Button } from 'primeng/button';
import { Paginator, PaginatorState } from 'primeng/paginator';
import { Subscription } from 'rxjs';

import { EsqueletoTabla } from '../../shared/esqueleto/esqueleto-tabla';
import { FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { BADGE_IMPRESION, ETIQUETA_IMPRESION, numeroBoleta } from '../generar/entregas.models';
import { HistorialApi } from './historial.api';
import { FiltroEstadoBoleta, FiltrosHistorial, PaginaBoletas } from './historial.models';

/** Lista de boletas con filtro de estado y páginas (RF-HIS-01). La usan Historial y la ficha del cliente. */
@Component({
  selector: 'tq-boletas-lista',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, Button, Paginator, EsqueletoTabla, LucideChevronRight, LucideTicket],
  styleUrl: './lista-historial.css',
  template: `
    <div class="chips" role="group" aria-label="Filtrar por estado">
      @for (f of chips(); track f.valor) {
        <button type="button" class="tq-chip" [attr.aria-pressed]="estado() === f.valor" (click)="elegir(f.valor)">
          {{ f.etiqueta }}
          @if (f.n !== undefined) { <span class="tq-chip-n">{{ f.n.toLocaleString('es-CO') }}</span> }
        </button>
      }
    </div>
    @if (error()) {
      <div class="vacio">
        <p>No se pudieron cargar las boletas.</p>
        <p-button label="Reintentar" [outlined]="true" (onClick)="recargar()" />
      </div>
    } @else if (resultado(); as r) {
      @if (r.elementos.length === 0) {
        <div class="vacio">
          <svg lucideTicket class="h-8 w-8 text-[var(--color-texto-3)]"></svg>
          <p>{{ textoVacio() }}</p>
        </div>
      } @else {
        <div class="contenedor-tabla" [class.cargando]="cargando()">
          <table class="tq-tabla">
            <thead>
              <tr>
                <th>Número</th>
                @if (conCliente()) { <th>Participante</th><th>Cédula</th> }
                @if (conRifa()) { <th>Rifa</th> }
                <th>Premio</th><th>Entregada</th><th>Operador</th><th>Impresión</th><th>Estado</th>
                <th><span class="sr-only">Abrir</span></th>
              </tr>
            </thead>
            <tbody>
              @for (b of r.elementos; track b.id) {
                <tr class="tq-fila-enlace" [class.anulada]="b.estado === 'ANULADA'" (click)="abrir.emit(b.id)">
                  <td><button type="button" class="enlace tq-numero">{{ numero(b.numero) }}</button></td>
                  @if (conCliente()) {
                    <td class="fuerte ancho">{{ b.cliente }}</td>
                    <td class="tq-num menor">{{ b.cedula }}</td>
                  }
                  @if (conRifa()) { <td class="menor">{{ b.rifa }}</td> }
                  <td class="menor">{{ b.premio }}</td>
                  <td class="tq-num menor">{{ b.creadoEn | date: formato : zona }}</td>
                  <td class="menor">{{ b.usuario }}</td>
                  <td>
                    @if (b.impresion && b.estado === 'EMITIDA') {
                      <span class="tq-badge" [class]="badge[b.impresion]">{{ etiqueta[b.impresion] }}</span>
                    } @else { — }
                  </td>
                  <td>
                    @if (b.estado === 'ANULADA') {
                      <span class="tq-badge tq-badge-err">Anulada</span>
                    } @else {
                      <span class="tq-badge tq-badge-ok">Emitida</span>
                    }
                    @if (b.copia > 1) { <span class="tq-badge tq-badge-pend">Copia {{ b.copia }}</span> }
                  </td>
                  <td class="flecha"><svg lucideChevronRight class="h-4 w-4"></svg></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div class="pie">
          <span>
            Mostrando {{ (r.pagina * r.tamano + 1).toLocaleString('es-CO') }}–{{ (r.pagina * r.tamano + r.elementos.length).toLocaleString('es-CO') }}
            de {{ r.totalElementos.toLocaleString('es-CO') }}
          </span>
          @if (r.totalElementos > r.tamano) {
            <p-paginator [rows]="r.tamano" [totalRecords]="r.totalElementos" [first]="r.pagina * r.tamano"
                         [pageLinkSize]="3" (onPageChange)="cambiarPagina($event)" />
          }
        </div>
      }
    } @else {
      <tq-esqueleto-tabla [filas]="8" [columnas]="6" />
    }
  `,
})
export class BoletasLista {
  private readonly api = inject(HistorialApi);

  readonly filtros = input.required<FiltrosHistorial>();
  readonly conCliente = input(true);
  readonly conRifa = input(false);
  readonly tamano = input(20);
  readonly textoVacio = input('No hay boletas que coincidan con los filtros.');
  readonly abrir = output<number>();

  protected readonly numero = numeroBoleta;
  protected readonly etiqueta = ETIQUETA_IMPRESION;
  protected readonly badge = BADGE_IMPRESION;
  protected readonly formato = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;

  protected readonly estado = signal<FiltroEstadoBoleta>('TODAS');
  protected readonly resultado = signal<PaginaBoletas | null>(null);
  protected readonly cargando = signal(true);
  protected readonly error = signal(false);
  private pagina = 0;
  private consulta: Subscription | null = null;

  protected readonly chips = computed(() => {
    const c = this.resultado()?.contadores;
    return [
      { valor: 'TODAS' as const, etiqueta: 'Todas', n: c?.total },
      { valor: 'EMITIDAS' as const, etiqueta: 'Emitidas', n: c?.emitidas },
      { valor: 'ANULADAS' as const, etiqueta: 'Anuladas', n: c?.anuladas },
    ];
  });

  constructor() {
    effect((alLimpiar) => {
      this.filtros();
      untracked(() => {
        this.pagina = 0;
        this.recargar();
      });
      alLimpiar(() => this.consulta?.unsubscribe());
    });
  }

  /** Vuelve a consultar la misma página (por ejemplo, después de anular). */
  recargar(): void {
    this.consulta?.unsubscribe();
    this.cargando.set(true);
    this.consulta = this.api.boletas(this.filtros(), this.estado(), this.pagina, this.tamano()).subscribe({
      next: (r) => {
        this.resultado.set(r);
        this.error.set(false);
        this.cargando.set(false);
      },
      error: () => {
        this.error.set(true);
        this.cargando.set(false);
      },
    });
  }

  protected elegir(estado: FiltroEstadoBoleta): void {
    this.estado.set(estado);
    this.pagina = 0;
    this.recargar();
  }

  protected cambiarPagina(evento: PaginatorState): void {
    this.pagina = evento.page ?? 0;
    this.recargar();
  }
}
