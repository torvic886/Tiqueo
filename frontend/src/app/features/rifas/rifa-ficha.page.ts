import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, numberAttribute, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { LucideArrowDown, LucideArrowLeft, LucideArrowUp, LucideImage, LucideImagePlus, LucidePlus } from '@lucide/angular';
import { ConfirmationService, MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { ConfirmDialog } from 'primeng/confirmdialog';
import { Dialog } from 'primeng/dialog';
import { Message } from 'primeng/message';
import { Skeleton } from 'primeng/skeleton';
import { Textarea } from 'primeng/textarea';
import { firstValueFrom, Observable } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { problemaDe } from '../../core/models/api';
import { RifaActivaStore } from '../../core/rifas/rifa-activa.store';
import { RifasApi, urlImagenPremio } from '../../core/rifas/rifas.api';
import {
  BADGE_ESTADO,
  DatosPremio,
  DatosRifa,
  DetalleRifa,
  EstadoRifa,
  ETIQUETA_ESTADO,
  Premio,
  ResumenBoletas,
} from '../../core/rifas/rifas.models';
import { FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { numeroBoleta } from '../generar/entregas.models';
import { ImagenPremioDialogo } from './imagen-premio.dialogo';
import { PremioFormulario } from './premio-formulario';
import { RifaFormulario } from './rifa-formulario';

type DialogoPremio = { tipo: 'nuevo' } | { tipo: 'editar'; premio: Premio };

/** Acción de estado que ofrece la ficha (RN-RIF-02), según el estado actual. */
interface AccionEstado {
  estado: EstadoRifa;
  etiqueta: string;
  severidad: 'primary' | 'secondary' | 'danger';
}

/** Ficha de una rifa: datos, estado, premios y rifa de trabajo (RF-RIF-01 a 05, 05_FLUJOS F7). */
@Component({
  selector: 'tq-rifa-ficha-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, FormsModule, RouterLink, Button, ConfirmDialog, Dialog, Message, Skeleton, Textarea,
    RifaFormulario, PremioFormulario, ImagenPremioDialogo, LucideArrowDown, LucideArrowLeft, LucideArrowUp, LucideImage,
    LucideImagePlus, LucidePlus],
  providers: [ConfirmationService],
  templateUrl: './rifa-ficha.page.html',
  styleUrl: './rifa-ficha.page.css',
})
export class RifaFichaPage {
  private readonly api = inject(RifasApi);
  private readonly avisos = inject(MessageService);
  private readonly confirmar = inject(ConfirmationService);
  protected readonly auth = inject(AuthStore);
  protected readonly rifaActiva = inject(RifaActivaStore);

  /** Parámetro de ruta /rifas/:id. */
  readonly id = input.required({ transform: numberAttribute });

  protected readonly etiquetas = ETIQUETA_ESTADO;
  protected readonly badges = BADGE_ESTADO;
  protected readonly numero = numeroBoleta;
  protected readonly formatoFechaHora = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;

  protected readonly rifa = signal<DetalleRifa | null>(null);
  /** `null` mientras carga; si falla, la ficha se muestra sin él. */
  protected readonly resumen = signal<ResumenBoletas | null>(null);
  protected readonly errorResumen = signal(false);
  protected readonly porPremio = computed(() => new Map(this.resumen()?.premios.map((p) => [p.premioId, p])));
  protected readonly imagenDe = signal<number | null>(null);
  protected readonly premioImagen = computed(() => this.rifa()?.premios.find((p) => p.id === this.imagenDe()) ?? null);
  protected readonly urlImagen = urlImagenPremio;
  protected readonly noExiste = signal(false);
  protected readonly ocupado = signal(false);

  protected readonly editando = signal(false);
  protected readonly erroresRifa = signal<Record<string, string>>({});
  protected readonly mensajeRifa = signal<string | null>(null);

  protected readonly dialogoPremio = signal<DialogoPremio | null>(null);
  protected readonly erroresPremio = signal<Record<string, string>>({});
  protected readonly mensajePremio = signal<string | null>(null);

  protected readonly cancelando = signal(false);
  protected motivo = '';
  protected readonly errorMotivo = signal<string | null>(null);

  protected readonly editable = computed(() => {
    const estado = this.rifa()?.estado;
    return this.auth.esAdmin() && estado !== 'SORTEADA' && estado !== 'CANCELADA';
  });

  protected readonly datosRifa = computed<DatosRifa | null>(() => {
    const r = this.rifa();
    return r ? { nombre: r.nombre, descripcion: r.descripcion, fechaSorteo: r.fechaSorteo, autorizacion: r.autorizacion } : null;
  });

  protected readonly acciones = computed<AccionEstado[]>(() => {
    const r = this.rifa();
    if (!r || !this.auth.esAdmin()) {
      return [];
    }
    return r.transiciones
      .filter((e) => e !== 'CANCELADA')
      .map((estado) => ({
        estado,
        etiqueta: estado === 'ACTIVA' ? (r.estado === 'CERRADA' ? 'Reabrir' : 'Activar rifa') : 'Cerrar rifa',
        severidad: estado === 'ACTIVA' && r.estado === 'BORRADOR' ? 'primary' : 'secondary',
      }));
  });

  protected readonly puedeCancelar = computed(() => this.auth.esAdmin() && !!this.rifa()?.transiciones.includes('CANCELADA'));
  protected readonly premiosVigentes = computed(() => this.rifa()?.premios.filter((p) => !p.retirado).length ?? 0);

  constructor() {
    effect(() => {
      void this.cargar(this.id());
    });
  }

  // ───────────── estado ─────────────

  protected cambiarEstado(accion: AccionEstado): void {
    const r = this.rifa();
    if (!r) {
      return;
    }
    const mensajes: Partial<Record<EstadoRifa, string>> = {
      ACTIVA: r.estado === 'CERRADA'
        ? 'Se podrán entregar boletas de nuevo.'
        : 'Desde ahora se podrán entregar boletas de esta rifa.',
      CERRADA: 'No se entregarán más boletas. Podrá reabrirla mientras no haya ganadores.',
    };
    this.confirmar.confirm({
      header: `${accion.etiqueta}: ${r.nombre}`,
      message: mensajes[accion.estado],
      acceptLabel: accion.etiqueta,
      rejectLabel: 'Volver',
      rejectButtonProps: { severity: 'secondary', text: true },
      accept: () => void this.ejecutar(this.api.cambiarEstado(r.id, accion.estado, r.version), this.exitoEstado(accion.estado, r.estado), true),
    });
  }

  protected abrirCancelacion(): void {
    this.motivo = '';
    this.errorMotivo.set(null);
    this.cancelando.set(true);
  }

  protected async cancelarRifa(): Promise<void> {
    const r = this.rifa();
    if (!r) {
      return;
    }
    const motivo = this.motivo.trim();
    if (r.tieneBoletas && !motivo) {
      this.errorMotivo.set('Escriba el motivo de la cancelación.');
      return;
    }
    const ok = await this.ejecutar(this.api.cambiarEstado(r.id, 'CANCELADA', r.version, motivo || null), 'Rifa cancelada', true);
    if (ok) {
      this.cancelando.set(false);
    }
  }

  protected usarDeTrabajo(): void {
    const r = this.rifa();
    if (r) {
      this.rifaActiva.elegir(r.id);
      this.avisos.add({ severity: 'success', summary: 'Rifa de trabajo', detail: r.nombre, key: 'global' });
    }
  }

  // ───────────── edición de la rifa ─────────────

  protected abrirEdicion(): void {
    this.erroresRifa.set({});
    this.mensajeRifa.set(null);
    this.editando.set(true);
  }

  protected async guardarRifa(datos: DatosRifa): Promise<void> {
    const r = this.rifa();
    if (!r) {
      return;
    }
    const ok = await this.enFormulario(this.api.actualizar(r.id, datos, r.version), this.erroresRifa, this.mensajeRifa);
    if (ok) {
      this.editando.set(false);
      this.avisos.add({ severity: 'success', summary: 'Cambios guardados', key: 'global' });
      void this.rifaActiva.recargar();
    }
  }

  // ───────────── premios ─────────────

  protected nuevoPremio(): void {
    this.erroresPremio.set({});
    this.mensajePremio.set(null);
    this.dialogoPremio.set({ tipo: 'nuevo' });
  }

  protected editarPremio(premio: Premio): void {
    this.erroresPremio.set({});
    this.mensajePremio.set(null);
    this.dialogoPremio.set({ tipo: 'editar', premio });
  }

  protected datosPremio(d: DialogoPremio): DatosPremio | null {
    return d.tipo === 'editar' ? { nombre: d.premio.nombre, descripcion: d.premio.descripcion } : null;
  }

  protected async guardarPremio(datos: DatosPremio): Promise<void> {
    const r = this.rifa();
    const d = this.dialogoPremio();
    if (!r || !d) {
      return;
    }
    const peticion = d.tipo === 'nuevo'
      ? this.api.agregarPremio(r.id, datos)
      : this.api.actualizarPremio(r.id, d.premio.id, datos, d.premio.version);
    const ok = await this.enFormulario(peticion, this.erroresPremio, this.mensajePremio);
    if (ok) {
      this.dialogoPremio.set(null);
      this.avisos.add({ severity: 'success', summary: d.tipo === 'nuevo' ? 'Premio agregado' : 'Premio actualizado', key: 'global' });
    }
  }

  protected retirarPremio(premio: Premio): void {
    const r = this.rifa();
    if (!r) {
      return;
    }
    this.confirmar.confirm({
      header: 'Retirar premio',
      message: `"${premio.nombre}" dejará de ofrecerse al entregar boletas. Queda registrado en el historial.`,
      acceptLabel: 'Retirar',
      rejectLabel: 'Volver',
      acceptButtonProps: { severity: 'danger' },
      rejectButtonProps: { severity: 'secondary', text: true },
      accept: () => void this.ejecutar(this.api.retirarPremio(r.id, premio.id, premio.version), 'Premio retirado'),
    });
  }

  /** Sube (-1) o baja (+1) un premio vigente. */
  protected async mover(premio: Premio, paso: -1 | 1): Promise<void> {
    const r = this.rifa();
    if (!r || this.ocupado()) {
      return;
    }
    const orden = r.premios.filter((p) => !p.retirado).map((p) => p.id);
    const desde = orden.indexOf(premio.id);
    const hasta = desde + paso;
    if (hasta < 0 || hasta >= orden.length) {
      return;
    }
    [orden[desde], orden[hasta]] = [orden[hasta], orden[desde]];
    await this.ejecutar(this.api.ordenarPremios(r.id, orden), 'Orden actualizado');
  }

  // ───────────── apoyo ─────────────

  private exitoEstado(nuevo: EstadoRifa, anterior: EstadoRifa): string {
    if (nuevo === 'ACTIVA') {
      return anterior === 'CERRADA' ? 'Rifa reabierta' : 'Rifa activada';
    }
    return 'Rifa cerrada';
  }

  protected async cargarResumen(id: number): Promise<void> {
    this.resumen.set(null);
    this.errorResumen.set(false);
    try {
      this.resumen.set(await firstValueFrom(this.api.resumen(id)));
    } catch {
      this.errorResumen.set(true);
    }
  }

  private async cargar(id: number): Promise<void> {
    this.noExiste.set(false);
    void this.cargarResumen(id);
    try {
      this.rifa.set(await firstValueFrom(this.api.detalle(id)));
    } catch (e) {
      if (problemaDe(e).status === 404) {
        this.noExiste.set(true);
      }
    }
  }

  /** Acciones de un clic: muestra el resultado en un aviso y, si cambia el estado, actualiza la rifa de trabajo. */
  private async ejecutar(accion: Observable<DetalleRifa>, exito: string, cambiaEstado = false): Promise<boolean> {
    this.ocupado.set(true);
    try {
      this.rifa.set(await firstValueFrom(accion));
      this.avisos.add({ severity: 'success', summary: exito, key: 'global' });
      if (cambiaEstado) {
        void this.rifaActiva.recargar();
      }
      return true;
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.codigo === 'VALIDACION' && problema.errores?.some((err) => err.campo === 'motivo')) {
        this.errorMotivo.set(problema.errores.find((err) => err.campo === 'motivo')!.mensaje);
      } else if (problema.status !== 0 && problema.status < 500 && problema.status !== 403) {
        this.avisos.add({ severity: 'error', summary: 'No se pudo completar', detail: problema.detail, key: 'global', life: 6000 });
        if (problema.codigo === 'CONFLICTO_EDICION') {
          void this.cargar(this.id());
        }
      }
      return false;
    } finally {
      this.ocupado.set(false);
    }
  }

  /** Envíos de un formulario: los errores por campo vuelven al formulario. */
  private async enFormulario(
    peticion: Observable<DetalleRifa>,
    errores: ReturnType<typeof signal<Record<string, string>>>,
    mensaje: ReturnType<typeof signal<string | null>>,
  ): Promise<boolean> {
    this.ocupado.set(true);
    errores.set({});
    mensaje.set(null);
    try {
      this.rifa.set(await firstValueFrom(peticion));
      return true;
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.codigo === 'VALIDACION' && problema.errores) {
        errores.set(Object.fromEntries(problema.errores.map((err) => [err.campo, err.mensaje])));
      } else if (problema.status !== 0 && problema.status < 500 && problema.status !== 403) {
        mensaje.set(problema.detail);
      }
      return false;
    } finally {
      this.ocupado.set(false);
    }
  }
}
