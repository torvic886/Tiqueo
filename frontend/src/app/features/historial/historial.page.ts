import { ChangeDetectionStrategy, Component, computed, effect, inject, input, numberAttribute, signal, untracked, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Button } from 'primeng/button';
import { LucideSearch } from '@lucide/angular';
import { DatePicker } from 'primeng/datepicker';
import { InputText } from 'primeng/inputtext';
import { Select } from 'primeng/select';
import { firstValueFrom } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { RifaActivaStore } from '../../core/rifas/rifa-activa.store';
import { RifasApi } from '../../core/rifas/rifas.api';
import { ResumenRifa } from '../../core/rifas/rifas.models';
import { aIso } from '../../shared/formato/fecha-iso';
import { UsuariosApi } from '../configuracion/usuarios.api';
import { ColaLista } from '../impresion/cola-lista';
import { BoletaDetalleDialogo } from './boleta-detalle.dialogo';
import { BoletasLista } from './boletas-lista';
import { EntregaDetalleDialogo } from './entrega-detalle.dialogo';
import { EntregasLista } from './entregas-lista';
import { FiltrosHistorial } from './historial.models';

type Pestana = 'boletas' | 'entregas' | 'cola';
interface Opcion {
  id: number;
  nombre: string;
}

/** Historial (RF-HIS, mockup "Historial") y cola de impresión (RF-PRN-07). */
@Component({
  selector: 'tq-historial-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, RouterLink, Button, DatePicker, InputText, Select, LucideSearch, BoletasLista, EntregasLista, BoletaDetalleDialogo, EntregaDetalleDialogo, ColaLista],
  templateUrl: './historial.page.html',
  styleUrl: './historial.page.css',
})
export class HistorialPage {
  private readonly rifasApi = inject(RifasApi);
  private readonly usuariosApi = inject(UsuariosApi);
  private readonly router = inject(Router);
  private readonly rifaActiva = inject(RifaActivaStore);
  protected readonly auth = inject(AuthStore);

  /** /historial?boleta=ID abre el detalle (Ctrl+K). */
  readonly boleta = input(null, { transform: (v: unknown) => (v == null ? null : numberAttribute(v)) });

  /** /historial?ver=cola abre la cola de impresión (barra superior). */
  readonly ver = input<string>();

  protected readonly pestana = signal<Pestana>('boletas');
  protected readonly rifas = signal<Opcion[]>([]);
  protected readonly premios = signal<Opcion[]>([]);
  protected readonly operadores = signal<Opcion[]>([]);

  protected readonly rifa = signal<number | null>(null);
  protected readonly premio = signal<number | null>(null);
  protected readonly operador = signal<number | null>(null);
  protected readonly fechas = signal<Date[] | null>(null);
  protected readonly texto = signal('');
  private readonly busqueda = signal('');
  /** Se consulta cuando ya se sabe con qué rifa empezar, para no cargar dos veces. */
  protected readonly listo = signal(false);

  protected readonly entregaAbierta = signal<number | null>(null);
  private readonly listaBoletas = viewChild(BoletasLista);
  private readonly listaEntregas = viewChild(EntregasLista);
  private readonly listaCola = viewChild(ColaLista);

  protected readonly filtros = computed<FiltrosHistorial>(() => {
    const [desde, hasta] = this.fechas() ?? [];
    return {
      rifa: this.rifa(),
      premio: this.premio(),
      cliente: null,
      usuario: this.operador(),
      q: this.busqueda(),
      desde: aIso(desde ?? null),
      hasta: aIso(hasta ?? desde ?? null),
    };
  });

  private pausa: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    // Empieza con la rifa de trabajo y sigue sus cambios.
    effect(() => {
      if (this.rifaActiva.cargada()) {
        const id = this.rifaActiva.rifa()?.id ?? null;
        untracked(() => {
          this.elegirRifa(id);
          this.listo.set(true);
        });
      }
    });
    effect(() => {
      if (this.ver() === 'cola') {
        this.pestana.set('cola');
      }
    });
    void this.cargarOpciones();
  }

  protected escribir(valor: string): void {
    this.texto.set(valor);
    clearTimeout(this.pausa);
    this.pausa = setTimeout(() => this.busqueda.set(valor.replace(/\D/g, '')), 250);
  }

  protected elegirRifa(id: number | null): void {
    this.rifa.set(id);
    this.premio.set(null);
    this.premios.set([]);
    if (id !== null) {
      this.rifasApi.detalle(id).subscribe({
        next: (r) => this.rifa() === id && this.premios.set(r.premios.map((p) => ({ id: p.id, nombre: p.retirado ? `${p.nombre} (retirado)` : p.nombre }))),
        error: () => undefined,
      });
    }
  }

  protected abrirBoleta(id: number): void {
    void this.router.navigate([], { queryParams: { boleta: id } });
  }

  protected cerrarBoleta(): void {
    if (this.boleta() !== null) {
      void this.router.navigate([], { queryParams: {}, replaceUrl: true });
    }
  }

  protected desdeEntrega(boletaId: number): void {
    this.entregaAbierta.set(null);
    this.abrirBoleta(boletaId);
  }

  protected actualizar(): void {
    this.listaBoletas()?.recargar();
    this.listaEntregas()?.recargar();
    this.listaCola()?.recargar();
  }

  private async cargarOpciones(): Promise<void> {
    try {
      const rifas = await firstValueFrom(this.rifasApi.listar());
      // La fecha distingue rifas con el mismo nombre.
      this.rifas.set(rifas.map((r: ResumenRifa) => ({ id: r.id, nombre: `${r.nombre} · ${r.fechaSorteo.split('-').reverse().join('/')}` })));
      if (this.auth.esAdmin()) {
        const usuarios = await firstValueFrom(this.usuariosApi.listar());
        this.operadores.set(usuarios.map((u) => ({ id: u.id, nombre: u.nombreCompleto })));
      }
    } catch {
      // Sin opciones, los demás filtros siguen funcionando.
    }
  }
}
