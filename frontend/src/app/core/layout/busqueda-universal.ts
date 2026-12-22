import { ChangeDetectionStrategy, Component, computed, effect, ElementRef, inject, model, signal, untracked, viewChild } from '@angular/core';
import { Router } from '@angular/router';
import { LucideArrowRight, LucideSearch, LucideTicket, LucideUsers } from '@lucide/angular';
import { Dialog } from 'primeng/dialog';
import { catchError, forkJoin, map, of, Subscription } from 'rxjs';

import { ClientesApi } from '../../features/clientes/clientes.api';
import { numeroBoleta } from '../../features/generar/entregas.models';
import { HistorialApi } from '../../features/historial/historial.api';
import { SIN_FILTROS } from '../../features/historial/historial.models';
import { AuthStore } from '../auth/auth.store';
import { RifaActivaStore } from '../rifas/rifa-activa.store';

interface Resultado {
  grupo: 'Participantes' | 'Boletas' | 'Acciones';
  titulo: string;
  detalle?: string;
  pista: string;
  ruta: string[];
  parametros?: Record<string, string | number>;
}

const POR_GRUPO = 5;

/** Quita tildes y mayúsculas para comparar. */
export function normalizar(texto: string): string {
  return texto.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase().trim();
}

/** Búsqueda universal Ctrl+K (RF-CFG-07): participantes, boletas y acciones. Flechas y Enter para elegir. */
@Component({
  selector: 'tq-busqueda-universal',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Dialog, LucideSearch, LucideTicket, LucideUsers, LucideArrowRight],
  styles: `
    .entrada { display: flex; align-items: center; gap: 10px; padding-bottom: 12px; border-bottom: 1px solid var(--color-borde); }
    .entrada input { flex: 1; min-width: 0; border: 0; outline: 0; background: none; font: inherit; font-size: 17px; }
    .resultados { max-height: min(420px, 60vh); overflow-y: auto; }
    .grupo { padding: 12px 8px 4px; font-size: 11.5px; font-weight: 600; letter-spacing: .05em; text-transform: uppercase; color: var(--color-texto-3); }
    .opcion { display: flex; align-items: center; gap: 12px; padding: 9px 10px; border-radius: 8px; cursor: pointer; }
    .opcion svg { width: 18px; height: 18px; flex-shrink: 0; color: var(--color-texto-3); }
    .opcion.activa { background: var(--color-accion-50); }
    .textos { flex: 1; min-width: 0; }
    .textos small { display: block; color: var(--color-texto-2); font-size: 12.5px; }
    .pista { font-size: 12px; color: var(--color-accion-600); white-space: nowrap; }
    .nada { padding: 24px 10px; text-align: center; color: var(--color-texto-2); }
  `,
  template: `
    <p-dialog [(visible)]="visible" [modal]="true" [showHeader]="false" [draggable]="false" [dismissableMask]="true" position="top"
              [style]="{ width: 'min(620px, 96vw)' }" [contentStyle]="{ padding: '16px' }" (onShow)="enfocar()">
      <div class="entrada">
        <svg lucideSearch class="h-5 w-5 text-[var(--color-texto-3)]"></svg>
        <input #campo type="text" placeholder="Cédula, nombre, boleta o acción" aria-label="Buscar en Tiqueo" autocomplete="off"
               role="combobox" aria-expanded="true" aria-controls="tq-resultados"
               [attr.aria-activedescendant]="resultados().length ? 'tq-res-' + activa() : null"
               [value]="texto()" (input)="texto.set($any($event.target).value)" (keydown)="teclado($event)" />
        <span class="tq-kbd">Esc</span>
      </div>
      <div class="resultados" id="tq-resultados" role="listbox" aria-label="Resultados">
        @for (r of resultados(); track $index) {
          @if ($first || resultados()[$index - 1].grupo !== r.grupo) { <div class="grupo" role="presentation">{{ r.grupo }}</div> }
          <div class="opcion" role="option" [id]="'tq-res-' + $index" [class.activa]="$index === activa()"
               [attr.aria-selected]="$index === activa()" (mouseenter)="activa.set($index)" (click)="ir(r)">
            @switch (r.grupo) {
              @case ('Participantes') { <svg lucideUsers></svg> }
              @case ('Boletas') { <svg lucideTicket></svg> }
              @default { <svg lucideArrowRight></svg> }
            }
            <div class="textos"><b>{{ r.titulo }}</b>@if (r.detalle) { <small>{{ r.detalle }}</small> }</div>
            <span class="pista">{{ r.pista }}@if ($index === activa()) { ⏎ }</span>
          </div>
        } @empty {
          <p class="nada">{{ buscando() ? 'Buscando…' : fallo() ? 'No se pudo buscar. Intente de nuevo.' : 'Sin resultados.' }}</p>
        }
      </div>
    </p-dialog>
  `,
})
export class BusquedaUniversal {
  private readonly clientes = inject(ClientesApi);
  private readonly historial = inject(HistorialApi);
  private readonly auth = inject(AuthStore);
  private readonly rifaActiva = inject(RifaActivaStore);
  private readonly router = inject(Router);

  readonly visible = model(false);
  protected readonly campo = viewChild<ElementRef<HTMLInputElement>>('campo');
  protected readonly texto = signal('');
  protected readonly activa = signal(0);
  protected readonly buscando = signal(false);
  protected readonly fallo = signal(false);
  private readonly encontrados = signal<Resultado[]>([]);
  private consulta: Subscription | null = null;

  private readonly acciones = computed<Resultado[]>(() => {
    const accion = (titulo: string, ...ruta: string[]): Resultado => ({ grupo: 'Acciones', titulo, pista: 'Ir', ruta });
    const comunes = [accion('Generar boletas', '/'), accion('Historial', '/historial'), accion('Rifas y premios', '/rifas'), accion('Clientes', '/clientes'), accion('Verificar boleta', '/verificar')];
    return this.auth.esAdmin()
      ? [...comunes, accion('Usuarios', '/configuracion', 'usuarios'), accion('Boleta', '/configuracion', 'boleta'),
          accion('Respaldos', '/configuracion', 'respaldos'),
          accion('Acceso desde el celular', '/configuracion', 'acceso'), accion('Auditoría', '/configuracion', 'auditoria')]
      : comunes;
  });

  protected readonly resultados = computed(() => {
    const buscado = normalizar(this.texto());
    return [...this.encontrados(), ...this.acciones().filter((a) => normalizar(a.titulo).includes(buscado))];
  });

  constructor() {
    effect(() => {
      if (this.visible()) {
        untracked(() => this.texto.set(''));
      }
    });
    effect((alLimpiar) => {
      const texto = this.texto().trim();
      untracked(() => {
        this.activa.set(0);
        this.encontrados.set([]);
        this.fallo.set(false);
        this.buscando.set(texto.length >= 2);
      });
      if (texto.length < 2 && !/^\d$/.test(texto)) {
        return;
      }
      const espera = setTimeout(() => this.buscar(texto), 200);
      alLimpiar(() => {
        clearTimeout(espera);
        this.consulta?.unsubscribe();
      });
    });
  }

  protected enfocar(): void {
    this.campo()?.nativeElement.focus();
  }

  protected teclado(evento: KeyboardEvent): void {
    const total = this.resultados().length;
    if (evento.key === 'ArrowDown' || evento.key === 'ArrowUp') {
      evento.preventDefault();
      if (total) {
        this.activa.update((i) => (i + (evento.key === 'ArrowDown' ? 1 : total - 1)) % total);
        setTimeout(() => document.getElementById(`tq-res-${this.activa()}`)?.scrollIntoView({ block: 'nearest' }));
      }
    } else if (evento.key === 'Enter') {
      evento.preventDefault();
      const elegido = this.resultados()[this.activa()];
      // Mientras busca no se elige: Enter abriría una acción que está a punto de cambiar de lugar.
      if (elegido && !this.buscando()) {
        this.ir(elegido);
      }
    }
  }

  protected ir(r: Resultado): void {
    this.visible.set(false);
    void this.router.navigate(r.ruta, { queryParams: r.parametros });
  }

  private buscar(texto: string): void {
    const digitos = /^[\d.\s]+$/.test(texto) ? texto.replace(/\D/g, '') : '';
    const hayRifa = this.rifaActiva.rifa() !== null;
    const participantes = this.clientes.buscar(texto.replace(/(\d)\.(?=\d)/g, '$1'), 'TODOS', 'NOMBRE', 0, POR_GRUPO).pipe(
      map((p) => p.elementos.map((c): Resultado => ({
        grupo: 'Participantes',
        titulo: `${c.nombres} ${c.apellidos}`,
        detalle: `C.C. ${c.cedula}${c.activo ? '' : ' · inactivo'}`,
        ...(hayRifa
          ? { pista: 'Generar boletas', ruta: ['/'], parametros: { cliente: c.id } }
          : { pista: 'Ver cliente', ruta: ['/clientes', String(c.id)] }),
      }))),
    );
    const boletas = digitos
      ? this.historial.boletas({ ...SIN_FILTROS, q: digitos }, 'TODAS', 0, POR_GRUPO).pipe(
          map((p) => p.elementos.map((b): Resultado => ({
            grupo: 'Boletas',
            titulo: numeroBoleta(b.numero),
            detalle: `${b.cliente} · ${b.rifa} · ${b.premio}${b.estado === 'ANULADA' ? ' · anulada' : ''}`,
            pista: 'Ver boleta',
            ruta: ['/historial'],
            parametros: { boleta: b.id },
          }))),
        )
      : of<Resultado[]>([]);
    this.consulta = forkJoin([participantes, boletas]).pipe(
      map(([p, b]) => [...p, ...b]),
      catchError(() => {
        this.fallo.set(true);
        return of<Resultado[]>([]);
      }),
    ).subscribe((r) => {
      this.encontrados.set(r);
      this.buscando.set(false);
    });
  }
}
