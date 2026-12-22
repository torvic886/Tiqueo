import { DatePipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Button } from 'primeng/button';
import { DatePicker } from 'primeng/datepicker';
import { Paginator } from 'primeng/paginator';
import { Select } from 'primeng/select';
import { Subscription } from 'rxjs';

import { EsqueletoTabla } from '../../shared/esqueleto/esqueleto-tabla';
import { aIso } from '../../shared/formato/fecha-iso';
import { ZONA_COLOMBIA } from '../../shared/formato/formato';
import { ENTIDADES, etiquetaAccion, PaginaAuditoria, resumirDetalle } from './auditoria.models';
import { UsuariosApi } from './usuarios.api';

/** Consulta de la auditoría (RF-CFG-06). Solo ADM y solo lectura: nadie puede modificarla. */
@Component({
  selector: 'tq-auditoria-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, FormsModule, Button, DatePicker, Paginator, Select, EsqueletoTabla],
  styles: `
    .filtros { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 10px; padding: 14px; border-bottom: 1px solid var(--color-borde); }
    .filtros > * { min-width: 0; }
    .detalle { color: var(--color-texto-2); overflow-wrap: anywhere; }
    .vacio { padding: 44px 16px; text-align: center; color: var(--color-texto-2); }
    .pie { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 8px; padding: 8px 14px; border-top: 1px solid var(--color-borde); color: var(--color-texto-3); font-size: 13px; }
    @media (max-width: 640px) {
      .tq-tabla thead { display: none; }
      .tq-tabla, .tq-tabla tbody, .tq-tabla tr, .tq-tabla td { display: block; }
      .tq-tabla tr { padding: 12px 14px; border-bottom: 1px solid var(--color-borde); }
      .tq-tabla td { padding: 1px 0; border: 0; }
    }
  `,
  template: `
    <section class="tq-tarjeta">
      <div class="filtros">
        <p-select [options]="entidades" optionLabel="etiqueta" optionValue="valor" placeholder="Todo" [showClear]="true" ariaLabel="Tipo"
                  appendTo="body" [ngModel]="entidad()" (ngModelChange)="cambiar(entidad, $event)" />
        <p-select [options]="usuarios()" optionLabel="nombreCompleto" optionValue="id" placeholder="Todos los usuarios" [showClear]="true"
                  ariaLabel="Usuario" appendTo="body" [ngModel]="usuario()" (ngModelChange)="cambiar(usuario, $event)" />
        <p-datepicker selectionMode="range" [readonlyInput]="true" [showButtonBar]="true" placeholder="Cualquier fecha" ariaLabel="Fechas"
                      dateFormat="dd/mm/yy" appendTo="body" [fluid]="true" [ngModel]="fechas()" (ngModelChange)="cambiar(fechas, $event)" />
      </div>
      @if (error()) {
        <div class="vacio"><p>No se pudo cargar la auditoría.</p><p-button label="Reintentar" [outlined]="true" (onClick)="consultar()" /></div>
      } @else if (resultado(); as r) {
        @if (r.elementos.length) {
          <div class="overflow-x-auto">
            <table class="tq-tabla">
              <thead><tr><th>Fecha</th><th>Usuario</th><th>Acción</th><th>Sobre</th><th>Detalle</th></tr></thead>
              <tbody>
                @for (e of r.elementos; track e.id) {
                  <tr>
                    <td class="tq-num">{{ e.ocurridoEn | date: 'dd/MM/yyyy HH:mm:ss' : zona }}</td>
                    <td>{{ e.usuario ?? (e.entidad === 'RESPALDO' ? 'Tiqueo (automático)' : 'Sin identificar') }}</td>
                    <td><b>{{ accion(e.accion) }}</b></td>
                    <td>{{ e.referencia ?? '' }}</td>
                    <td class="detalle">{{ detalle(e.detalle) }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <div class="pie">
            <span>{{ r.totalElementos.toLocaleString('es-CO') }} {{ r.totalElementos === 1 ? 'registro' : 'registros' }}</span>
            @if (r.totalElementos > r.tamano) {
              <p-paginator [rows]="r.tamano" [totalRecords]="r.totalElementos" [first]="r.pagina * r.tamano" [pageLinkSize]="3"
                           (onPageChange)="pagina.set($event.page ?? 0)" />
            }
          </div>
        } @else {
          <p class="vacio">No hay registros con esos filtros.</p>
        }
      } @else {
        <tq-esqueleto-tabla [filas]="10" [columnas]="5" />
      }
    </section>
  `,
})
export class AuditoriaPage {
  private readonly http = inject(HttpClient);

  protected readonly entidades = ENTIDADES;
  protected readonly accion = etiquetaAccion;
  protected readonly detalle = resumirDetalle;
  protected readonly zona = ZONA_COLOMBIA;
  protected readonly usuarios = signal<{ id: number; nombreCompleto: string }[]>([]);

  protected readonly entidad = signal<string | null>(null);
  protected readonly usuario = signal<number | null>(null);
  protected readonly fechas = signal<Date[] | null>(null);
  protected readonly pagina = signal(0);
  protected readonly resultado = signal<PaginaAuditoria | null>(null);
  protected readonly error = signal(false);
  private consulta: Subscription | null = null;

  private readonly parametros = computed(() => {
    const [desde, hasta] = this.fechas() ?? [];
    let params = new HttpParams().set('pagina', this.pagina());
    const valores = { entidad: this.entidad(), usuario: this.usuario(), desde: aIso(desde ?? null), hasta: aIso(hasta ?? desde ?? null) };
    for (const [clave, valor] of Object.entries(valores)) {
      if (valor !== null) {
        params = params.set(clave, valor);
      }
    }
    return params;
  });

  constructor() {
    inject(UsuariosApi).listar().subscribe({ next: (u) => this.usuarios.set(u), error: () => undefined });
    effect((alLimpiar) => {
      this.parametros();
      untracked(() => this.consultar());
      alLimpiar(() => this.consulta?.unsubscribe());
    });
  }

  protected cambiar<T>(filtro: { set(valor: T): void }, valor: T): void {
    filtro.set(valor);
    this.pagina.set(0);
  }

  protected consultar(): void {
    this.consulta?.unsubscribe();
    this.consulta = this.http.get<PaginaAuditoria>('/api/auditoria', { params: this.parametros() }).subscribe({
      next: (r) => {
        this.resultado.set(r);
        this.error.set(false);
      },
      error: () => this.error.set(true),
    });
  }
}
