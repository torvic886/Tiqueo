import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { LucideArrowLeft, LucideCircleCheck, LucideDownload, LucideFileSpreadsheet } from '@lucide/angular';
import { ConfirmationService, MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { ConfirmDialog } from 'primeng/confirmdialog';
import { Message } from 'primeng/message';
import { Paginator } from 'primeng/paginator';
import { Select } from 'primeng/select';
import { firstValueFrom, Subscription } from 'rxjs';

import { problemaDe } from '../../../core/models/api';
import { EsqueletoTabla } from '../../../shared/esqueleto/esqueleto-tabla';
import { formatearTelefono } from '../../../shared/formato/formato';
import { ImportacionApi } from './importacion.api';
import {
  ArchivoImportacion,
  cambiarNombre,
  Campo,
  CAMPOS,
  camposDe,
  contarActualizaciones,
  decidir,
  Decision,
  errorDeArchivo,
  EstadoFila,
  ESTADOS,
  Mapeo,
  OMITIR_TODAS,
  PaginaFilas,
  ResultadoImportacion,
  seActualiza,
  textoImportar,
  VistaPrevia,
} from './importacion.models';
import { ImportacionesHistorial } from './importaciones-historial';

const FILAS_POR_PAGINA = 20;
const PASOS = ['Archivo', 'Columnas', 'Vista previa', 'Resultado'];

/** Importar clientes desde Excel en cuatro pasos (RF-IMP, 05_FLUJOS F6). Nada se guarda antes de confirmar. */
@Component({
  selector: 'tq-importacion-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule, RouterLink, Button, ConfirmDialog, Message, Paginator, Select, EsqueletoTabla, ImportacionesHistorial,
    LucideArrowLeft, LucideCircleCheck, LucideDownload, LucideFileSpreadsheet,
  ],
  providers: [ConfirmationService],
  templateUrl: './importacion.page.html',
  styleUrl: './importacion.page.css',
})
export class ImportacionPage {
  private readonly api = inject(ImportacionApi);
  private readonly avisos = inject(MessageService);
  private readonly confirmacion = inject(ConfirmationService);

  protected readonly pasos = PASOS;
  protected readonly campos = computed(() => camposDe(this.nombreEnUna()));
  protected readonly paso = signal(1);
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly arrastrando = signal(false);

  protected readonly archivo = signal<ArchivoImportacion | null>(null);
  protected readonly mapeo = signal<Mapeo>({});
  protected readonly nombreEnUna = signal(false);
  protected readonly erroresMapeo = signal<Partial<Record<Campo, string>>>({});
  protected readonly vista = signal<VistaPrevia | null>(null);
  protected readonly estado = signal<EstadoFila>('NUEVA');
  protected readonly filas = signal<PaginaFilas | null>(null);
  protected readonly errorFilas = signal(false);
  protected readonly decision = signal<Decision>(OMITIR_TODAS);
  protected readonly resultado = signal<ResultadoImportacion | null>(null);
  private original: File | null = null;
  private consulta: Subscription | null = null;

  protected readonly columnas = computed(() =>
    (this.archivo()?.columnas ?? []).map((c) => ({
      indice: c.indice,
      nombre: c.titulo ? `${c.titulo} (${c.letra})` : `Columna ${c.letra}`,
      ejemplos: c.ejemplos.join(' · '),
    })),
  );
  protected readonly filtros = computed(() =>
    ESTADOS.map((e) => ({ ...e, n: this.vista()?.contadores[e.estado] ?? 0 })));
  protected readonly conError = computed(() => {
    const c = this.vista()?.contadores;
    return c ? c.DUPLICADA + c.INCOMPLETA + c.INVALIDA : 0;
  });
  protected readonly actualizaciones = computed(() =>
    contarActualizaciones(this.decision(), this.vista()?.contadores.CON_CAMBIOS ?? 0));
  protected readonly nuevas = computed(() => this.vista()?.contadores.NUEVA ?? 0);
  protected readonly textoImportar = computed(() => textoImportar(this.nuevas(), this.actualizaciones()));
  protected readonly urlErrores = computed(() => this.api.urlErrores(this.archivo()?.token ?? ''));

  // ───────────── Paso 1 ─────────────

  protected elegir(campo: HTMLInputElement): void {
    const archivo = campo.files?.[0];
    campo.value = '';
    if (archivo) {
      void this.cargar(archivo);
    }
  }

  protected soltar(evento: DragEvent): void {
    evento.preventDefault();
    this.arrastrando.set(false);
    const archivo = evento.dataTransfer?.files[0];
    if (archivo && !this.ocupado()) {
      void this.cargar(archivo);
    }
  }

  protected async cargar(archivo: File, hoja?: string): Promise<void> {
    const problema = errorDeArchivo(archivo);
    this.error.set(problema);
    if (problema) {
      return;
    }
    await this.intentar(async () => {
      const leido = await firstValueFrom(this.api.analizar(archivo, hoja));
      this.original = archivo;
      this.archivo.set(leido);
      this.mapeo.set(leido.mapeo);
      this.nombreEnUna.set(leido.mapeo.nombreCompleto != null);
      this.erroresMapeo.set({});
      this.paso.set(2);
    });
  }

  protected cambiarHoja(hoja: string): void {
    if (this.original && hoja !== this.archivo()?.hoja) {
      void this.cargar(this.original, hoja);
    }
  }

  // ───────────── Paso 2 ─────────────

  protected elegirForma(nombreEnUna: boolean): void {
    if (nombreEnUna !== this.nombreEnUna()) {
      this.nombreEnUna.set(nombreEnUna);
      this.mapeo.update((m) => cambiarNombre(m, nombreEnUna));
      this.erroresMapeo.set({});
    }
  }

  protected relacionar(campo: Campo, columna: number | null): void {
    this.mapeo.update((m) => ({ ...m, [campo]: columna }));
    this.erroresMapeo.update((e) => ({ ...e, [campo]: undefined }));
  }

  protected ejemplos(campo: Campo): string {
    return this.columnas().find((c) => c.indice === this.mapeo()[campo])?.ejemplos ?? '';
  }

  protected async revisar(): Promise<void> {
    await this.intentar(async () => {
      this.vista.set(await firstValueFrom(this.api.clasificar(this.archivo()!.token, this.mapeo())));
      this.decision.set(OMITIR_TODAS);
      this.paso.set(3);
      this.verEstado(this.filtros().find((f) => f.n > 0)?.estado ?? 'NUEVA');
    });
  }

  // ───────────── Paso 3 ─────────────

  protected verEstado(estado: EstadoFila): void {
    this.estado.set(estado);
    this.filas.set(null);
    this.pedirFilas(0);
  }

  protected pedirFilas(pagina: number): void {
    this.consulta?.unsubscribe();
    this.errorFilas.set(false);
    this.consulta = this.api.filas(this.archivo()!.token, this.estado(), pagina, FILAS_POR_PAGINA).subscribe({
      next: (r) => this.filas.set(r),
      error: (e: unknown) => {
        if (!this.volverSiVencio(e)) {
          this.errorFilas.set(true);
        }
      },
    });
  }

  protected actualiza(fila: number): boolean {
    return seActualiza(this.decision(), fila);
  }

  protected decidir(fila: number, actualizar: boolean): void {
    this.decision.update((d) => decidir(d, fila, actualizar));
  }

  protected decidirTodas(actualizarTodas: boolean): void {
    this.decision.set({ actualizarTodas, excepciones: new Set() });
  }

  /** Sobrescribir datos se confirma aparte; agregar clientes nuevos, no. */
  protected pedirImportar(): void {
    const n = this.actualizaciones();
    if (n === 0) {
      void this.importar();
      return;
    }
    this.confirmacion.confirm({
      header: n === 1 ? '¿Actualizar 1 cliente?' : `¿Actualizar ${this.n(n)} clientes?`,
      message: 'Sus datos actuales se reemplazarán por los del archivo. No se puede deshacer.',
      acceptLabel: 'Importar y actualizar',
      rejectLabel: 'Seguir revisando',
      rejectButtonProps: { severity: 'secondary', outlined: true },
      accept: () => void this.importar(),
    });
  }

  private async importar(): Promise<void> {
    await this.intentar(async () => {
      const r = await firstValueFrom(this.api.confirmar(this.archivo()!.token, this.decision()));
      this.resultado.set(r);
      this.paso.set(4);
      this.avisos.add({ severity: 'success', summary: 'Importación terminada', detail: this.archivo()!.nombre, key: 'global' });
    });
  }

  // ───────────── común ─────────────

  protected volver(paso: number): void {
    this.error.set(null);
    this.paso.set(paso);
  }

  protected reiniciar(): void {
    this.consulta?.unsubscribe();
    this.original = null;
    this.archivo.set(null);
    this.vista.set(null);
    this.filas.set(null);
    this.resultado.set(null);
    this.volver(1);
  }

  protected telefono(valor: string): string {
    return /^\d{7,10}$/.test(valor) ? formatearTelefono(valor) : valor;
  }

  protected valorCambio(campo: Campo, valor: string): string {
    return campo === 'telefono' ? this.telefono(valor) : valor;
  }

  protected n(valor: number): string {
    return valor.toLocaleString('es-CO');
  }

  private async intentar(accion: () => Promise<void>): Promise<void> {
    if (this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    this.error.set(null);
    try {
      await accion();
    } catch (e) {
      if (!this.volverSiVencio(e)) {
        const problema = problemaDe(e);
        const porCampo = problema.errores?.filter((x) => CAMPOS.some((c) => c.campo === x.campo)) ?? [];
        this.erroresMapeo.set(Object.fromEntries(porCampo.map((x) => [x.campo, x.mensaje])));
        this.error.set(porCampo.length ? 'Revise las columnas marcadas.' : problema.errores?.[0]?.mensaje ?? problema.detail);
      }
    } finally {
      this.ocupado.set(false);
    }
  }

  /** El análisis dura 30 minutos: si venció, se vuelve al primer paso. */
  private volverSiVencio(e: unknown): boolean {
    const problema = problemaDe(e);
    if (problema.codigo !== 'ANALISIS_VENCIDO') {
      return false;
    }
    this.reiniciar();
    this.error.set(problema.detail);
    return true;
  }
}
