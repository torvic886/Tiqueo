import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { DatePicker } from 'primeng/datepicker';
import { InputText } from 'primeng/inputtext';
import { Select } from 'primeng/select';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom, Subscription } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { problemaDe } from '../../core/models/api';
import { RifaActivaStore } from '../../core/rifas/rifa-activa.store';
import { RifasApi } from '../../core/rifas/rifas.api';
import { aIso } from '../../shared/formato/fecha-iso';
import { UsuariosApi } from '../configuracion/usuarios.api';
import { GraficoBoletas } from './grafico-boletas';
import { ReportesApi } from './reportes.api';
import { FiltrosReporte, FormatoReporte, Reporte, REPORTES, ResumenReportes } from './reportes.models';

interface Opcion {
  id: number;
  nombre: string;
}

/** Reportes: indicadores, boletas por día y descargas en Excel y PDF (RF-REP). Los filtros valen para todo. */
@Component({
  selector: 'tq-reportes-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, Button, DatePicker, InputText, Select, Skeleton, GraficoBoletas],
  templateUrl: './reportes.page.html',
  styleUrl: './reportes.page.css',
})
export class ReportesPage {
  private readonly api = inject(ReportesApi);
  private readonly rifasApi = inject(RifasApi);
  private readonly usuariosApi = inject(UsuariosApi);
  private readonly avisos = inject(MessageService);
  private readonly rifaActiva = inject(RifaActivaStore);
  protected readonly auth = inject(AuthStore);

  protected readonly reportes = REPORTES.filter((r) => !r.soloAdmin || this.auth.esAdmin());
  protected readonly rifas = signal<Opcion[]>([]);
  protected readonly premios = signal<Opcion[]>([]);
  protected readonly operadores = signal<Opcion[]>([]);

  protected readonly rifa = signal<number | null>(null);
  protected readonly premio = signal<number | null>(null);
  protected readonly operador = signal<number | null>(null);
  protected readonly fechas = signal<Date[] | null>(null);
  protected readonly texto = signal('');
  private readonly cedula = signal('');
  /** Se consulta cuando ya se sabe con qué rifa empezar, para no cargar dos veces. */
  private readonly listo = signal(false);

  protected readonly resumen = signal<ResumenReportes | null>(null);
  protected readonly cargando = signal(true);
  protected readonly error = signal(false);
  /** "ruta.formato" de la descarga en curso. */
  protected readonly descargando = signal<string | null>(null);

  private readonly filtros = computed<FiltrosReporte>(() => {
    const [desde, hasta] = this.fechas() ?? [];
    return {
      rifa: this.rifa(),
      premio: this.premio(),
      usuario: this.operador(),
      cedula: this.cedula(),
      desde: aIso(desde ?? null),
      hasta: aIso(hasta ?? desde ?? null),
    };
  });

  protected readonly tarjetas = computed(() => {
    const i = this.resumen()?.indicadores;
    if (!i) {
      return null;
    }
    const vigentes = i.entregadas - i.anuladas;
    const promedio = i.participantes ? vigentes / i.participantes : 0;
    return [
      { nombre: 'Boletas entregadas', valor: this.n(i.entregadas), nota: `${this.n(i.entregadasHoy)} hoy` },
      { nombre: 'Participantes', valor: this.n(i.participantes), nota: 'con boletas vigentes' },
      { nombre: 'Promedio por persona', valor: this.n(promedio, 1), nota: `máximo ${this.n(i.maximo)}` },
      { nombre: 'Anuladas', valor: this.n(i.anuladas), nota: `${this.n(i.reimpresas)} ${i.reimpresas === 1 ? 'reimpresa' : 'reimpresas'}` },
    ];
  });

  private pausa: ReturnType<typeof setTimeout> | undefined;
  private consulta: Subscription | null = null;

  constructor() {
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
      if (this.listo()) {
        this.filtros();
        untracked(() => this.cargar());
      }
    });
    void this.cargarOpciones();
  }

  protected cargar(): void {
    this.consulta?.unsubscribe();
    this.cargando.set(true);
    this.error.set(false);
    this.consulta = this.api.resumen(this.filtros()).subscribe({
      next: (r) => {
        this.resumen.set(r);
        this.cargando.set(false);
      },
      error: () => {
        this.resumen.set(null);
        this.cargando.set(false);
        this.error.set(true);
      },
    });
  }

  protected escribir(valor: string): void {
    this.texto.set(valor);
    clearTimeout(this.pausa);
    this.pausa = setTimeout(() => this.cedula.set(valor.replace(/\D/g, '')), 300);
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

  protected async descargar(reporte: Reporte, formato: FormatoReporte): Promise<void> {
    if (this.descargando()) {
      return;
    }
    this.descargando.set(`${reporte.ruta}.${formato}`);
    // Una cédula recién escrita también cuenta, aunque no haya pasado la pausa.
    const filtros = { ...this.filtros(), cedula: this.texto().replace(/\D/g, '') };
    try {
      guardar(await this.api.descargar(reporte.ruta, formato, filtros), `${reporte.ruta}-${aIso(new Date())}.${formato}`);
      this.avisos.add({ severity: 'success', summary: 'Reporte descargado', detail: reporte.titulo, key: 'global' });
    } catch (e) {
      const problema = problemaDe(e);
      // Sin conexión, 403 y 5xx ya los avisa el interceptor.
      if (problema.status >= 400 && problema.status < 500 && problema.status !== 403) {
        this.avisos.add({ severity: 'warn', summary: 'No se pudo descargar', detail: problema.errores?.[0]?.mensaje ?? problema.detail, key: 'global', life: 8000 });
      }
    } finally {
      this.descargando.set(null);
    }
  }

  private n(valor: number, decimales = 0): string {
    return valor.toLocaleString('es-CO', { maximumFractionDigits: decimales });
  }

  private async cargarOpciones(): Promise<void> {
    try {
      const rifas = await firstValueFrom(this.rifasApi.listar());
      // La fecha distingue rifas con el mismo nombre.
      this.rifas.set(rifas.map((r) => ({ id: r.id, nombre: `${r.nombre} · ${r.fechaSorteo.split('-').reverse().join('/')}` })));
      if (this.auth.esAdmin()) {
        const usuarios = await firstValueFrom(this.usuariosApi.listar());
        this.operadores.set(usuarios.map((u) => ({ id: u.id, nombre: u.nombreCompleto })));
      }
    } catch {
      // Sin opciones, los demás filtros siguen funcionando.
    }
  }
}

function guardar(contenido: Blob, nombre: string): void {
  const url = URL.createObjectURL(contenido);
  const enlace = document.createElement('a');
  enlace.href = url;
  enlace.download = nombre;
  enlace.click();
  setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
