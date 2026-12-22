import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Paginator } from 'primeng/paginator';

import { EsqueletoTabla } from '../../../shared/esqueleto/esqueleto-tabla';
import { FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../../shared/formato/formato';
import { ImportacionApi } from './importacion.api';
import { PaginaImportaciones } from './importacion.models';

/** Importaciones anteriores: archivo, fecha, usuario y totales (RF-IMP-06). */
@Component({
  selector: 'tq-importaciones-historial',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, Paginator, EsqueletoTabla],
  styleUrl: '../../historial/lista-historial.css',
  template: `
    <section class="tq-tarjeta">
      <h2 class="m-0 px-[14px] py-3 text-[15px] font-semibold border-b border-[var(--color-borde)]">Importaciones anteriores</h2>
      @if (error()) {
        <div class="vacio"><p>No se pudo cargar el historial de importaciones.</p></div>
      } @else if (resultado(); as r) {
        @if (r.elementos.length === 0) {
          <div class="vacio"><p>Todavía no se ha importado ningún archivo.</p></div>
        } @else {
          <div class="contenedor-tabla">
            <table class="tq-tabla">
              <thead>
                <tr><th>Fecha</th><th>Archivo</th><th>Filas</th><th>Creados</th><th>Actualizados</th><th>Omitidos</th><th>Con error</th><th>Usuario</th></tr>
              </thead>
              <tbody>
                @for (i of r.elementos; track i.id) {
                  <tr>
                    <td class="tq-num menor">{{ i.creadoEn | date: formato : zona }}</td>
                    <td class="fuerte ancho">{{ i.archivo }}</td>
                    <td class="tq-num menor">{{ n(i.totalFilas) }}<span class="sm:hidden"> filas</span></td>
                    <td class="tq-num menor">{{ n(i.creados) }}<span class="sm:hidden"> creados</span></td>
                    <td class="tq-num menor">{{ n(i.actualizados) }}<span class="sm:hidden"> actualizados</span></td>
                    <td class="tq-num menor">{{ n(i.omitidos) }}<span class="sm:hidden"> omitidos</span></td>
                    <td class="tq-num menor">{{ n(i.conError) }}<span class="sm:hidden"> con error</span></td>
                    <td class="menor">{{ i.usuario }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          @if (r.totalElementos > r.tamano) {
            <div class="pie">
              <span>{{ n(r.totalElementos) }} importaciones</span>
              <p-paginator [rows]="r.tamano" [totalRecords]="r.totalElementos" [first]="r.pagina * r.tamano" [pageLinkSize]="3"
                           (onPageChange)="cargar($event.page ?? 0)" />
            </div>
          }
        }
      } @else {
        <tq-esqueleto-tabla [filas]="3" [columnas]="6" />
      }
    </section>
  `,
})
export class ImportacionesHistorial {
  private readonly api = inject(ImportacionApi);
  protected readonly formato = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;
  protected readonly resultado = signal<PaginaImportaciones | null>(null);
  protected readonly error = signal(false);

  constructor() {
    this.cargar(0);
  }

  protected cargar(pagina: number): void {
    this.api.historial(pagina, 10).subscribe({
      next: (r) => this.resultado.set(r),
      error: () => this.error.set(true),
    });
  }

  protected n(valor: number): string {
    return valor.toLocaleString('es-CO');
  }
}
