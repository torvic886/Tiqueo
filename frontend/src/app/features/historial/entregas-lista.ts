import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, output, signal, untracked } from '@angular/core';
import { LucideChevronRight, LucideTicket } from '@lucide/angular';
import { Button } from 'primeng/button';
import { Paginator, PaginatorState } from 'primeng/paginator';
import { Subscription } from 'rxjs';

import { EsqueletoTabla } from '../../shared/esqueleto/esqueleto-tabla';
import { FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { rangoBoletas } from '../generar/entregas.models';
import { HistorialApi } from './historial.api';
import { FiltrosHistorial, PaginaEntregas } from './historial.models';

/** Lista de entregas (RF-HIS-04). Al elegir una se abren sus boletas. */
@Component({
  selector: 'tq-entregas-lista',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, Button, Paginator, EsqueletoTabla, LucideChevronRight, LucideTicket],
  styleUrl: './lista-historial.css',
  template: `
    @if (error()) {
      <div class="vacio">
        <p>No se pudieron cargar las entregas.</p>
        <p-button label="Reintentar" [outlined]="true" (onClick)="recargar()" />
      </div>
    } @else if (resultado(); as r) {
      @if (r.elementos.length === 0) {
        <div class="vacio">
          <svg lucideTicket class="h-8 w-8 text-[var(--color-texto-3)]"></svg>
          <p>No hay entregas que coincidan con los filtros.</p>
        </div>
      } @else {
        <div class="contenedor-tabla" [class.cargando]="cargando()">
          <table class="tq-tabla">
            <thead>
              <tr>
                <th>Fecha</th><th>Participante</th><th>Cédula</th>
                @if (conRifa()) { <th>Rifa</th> }
                <th>Premio</th><th>Números</th><th>Cant.</th><th>Operador</th>
                <th><span class="sr-only">Abrir</span></th>
              </tr>
            </thead>
            <tbody>
              @for (e of r.elementos; track e.id) {
                <tr class="tq-fila-enlace" (click)="abrir.emit(e.id)">
                  <td class="tq-num menor">{{ e.creadoEn | date: formato : zona }}</td>
                  <td class="fuerte ancho">{{ e.cliente }}</td>
                  <td class="tq-num menor">{{ e.cedula }}</td>
                  @if (conRifa()) { <td class="menor">{{ e.rifa }}</td> }
                  <td class="menor">{{ e.premio }}</td>
                  <td><button type="button" class="enlace tq-numero">{{ rango(e.numeroDesde, e.numeroHasta) }}</button></td>
                  <td>
                    {{ e.cantidad }}
                    @if (e.anuladas) { <span class="tq-badge tq-badge-err">{{ e.anuladas }} {{ e.anuladas === 1 ? 'anulada' : 'anuladas' }}</span> }
                  </td>
                  <td class="menor">{{ e.usuario }}</td>
                  <td class="flecha"><svg lucideChevronRight class="h-4 w-4"></svg></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div class="pie">
          <span>{{ r.totalElementos.toLocaleString('es-CO') }} {{ r.totalElementos === 1 ? 'entrega' : 'entregas' }}</span>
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
export class EntregasLista {
  private readonly api = inject(HistorialApi);

  readonly filtros = input.required<FiltrosHistorial>();
  readonly conRifa = input(false);
  readonly abrir = output<number>();

  protected readonly rango = rangoBoletas;
  protected readonly formato = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;
  protected readonly resultado = signal<PaginaEntregas | null>(null);
  protected readonly cargando = signal(true);
  protected readonly error = signal(false);
  private pagina = 0;
  private consulta: Subscription | null = null;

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

  recargar(): void {
    this.consulta?.unsubscribe();
    this.cargando.set(true);
    this.consulta = this.api.entregas(this.filtros(), this.pagina, 20).subscribe({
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

  protected cambiarPagina(evento: PaginatorState): void {
    this.pagina = evento.page ?? 0;
    this.recargar();
  }
}
