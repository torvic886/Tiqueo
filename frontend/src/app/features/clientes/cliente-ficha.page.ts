import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, numberAttribute, signal, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { LucideArrowLeft, LucideShieldCheck } from '@lucide/angular';
import { ConfirmationService, MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { ConfirmDialog } from 'primeng/confirmdialog';
import { Dialog } from 'primeng/dialog';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom, Observable } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { problemaDe } from '../../core/models/api';
import { FORMATO_FECHA, FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { TelefonoPipe } from '../../shared/formato/telefono.pipe';
import { BoletaDetalleDialogo } from '../historial/boleta-detalle.dialogo';
import { BoletasLista } from '../historial/boletas-lista';
import { HistorialApi } from '../historial/historial.api';
import { BoletasRifa, FiltrosHistorial, SIN_FILTROS } from '../historial/historial.models';
import { BoletasPorRifa } from './boletas-por-rifa';
import { ClienteFormulario } from './cliente-formulario';
import { ClientesApi } from './clientes.api';
import { FichaCliente, NuevoCliente } from './clientes.models';

/** Ficha del cliente (RF-CLI-03 a 05). Incluye sus boletas; el OPE solo ve las que él entregó. */
@Component({
  selector: 'tq-cliente-ficha-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, TelefonoPipe, Button, Dialog, ConfirmDialog, Skeleton, ClienteFormulario,
    LucideArrowLeft, LucideShieldCheck, BoletasLista, BoletasPorRifa, BoletaDetalleDialogo],
  providers: [ConfirmationService],
  templateUrl: './cliente-ficha.page.html',
  styles: `
    .datos { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 18px 24px; }
    .datos dt { font-size: 12px; font-weight: 600; letter-spacing: .05em; text-transform: uppercase;
                color: var(--color-texto-3); margin-bottom: 4px; }
    .datos dd { margin: 0; font-size: 15px; }
    .aviso { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; padding: 12px 14px; border-radius: 10px;
             background: var(--color-pend-bg); color: var(--color-pend); }
    .aviso span { flex: 1; min-width: 200px; }
  `,
})
export class ClienteFichaPage {
  private readonly api = inject(ClientesApi);
  private readonly historial = inject(HistorialApi);
  private readonly router = inject(Router);
  private readonly avisos = inject(MessageService);
  private readonly confirmar = inject(ConfirmationService);
  protected readonly auth = inject(AuthStore);

  /** Parámetro de ruta /clientes/:id. */
  readonly id = input.required({ transform: numberAttribute });

  protected readonly formatoFecha = FORMATO_FECHA;
  protected readonly formatoFechaHora = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;

  protected readonly filtrosBoletas = computed<FiltrosHistorial>(() => ({ ...SIN_FILTROS, cliente: this.id() }));
  protected readonly boletaAbierta = signal<number | null>(null);
  protected readonly listaBoletas = viewChild(BoletasLista);

  protected readonly porRifa = signal<BoletasRifa[] | null>(null);

  protected readonly ficha = signal<FichaCliente | null>(null);
  protected readonly noExiste = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly editando = signal(false);
  protected readonly erroresEdicion = signal<Record<string, string>>({});
  protected readonly mensajeEdicion = signal<string | null>(null);

  constructor() {
    effect(() => {
      const id = this.id();
      void this.cargar(id);
      void this.cargarPorRifa(id);
    });
  }

  protected autorizarDatos(): void {
    void this.ejecutar(this.api.autorizarDatos(this.id()), 'Autorización de datos registrada');
  }

  protected activar(): void {
    void this.ejecutar(this.api.activar(this.id()), 'Cliente activado');
  }

  protected desactivar(): void {
    const ficha = this.ficha();
    this.confirmar.confirm({
      header: 'Desactivar cliente',
      message: `${ficha?.nombres} ${ficha?.apellidos} no podrá recibir boletas hasta que se active de nuevo. Sus datos y su historial se conservan.`,
      acceptLabel: 'Desactivar',
      rejectLabel: 'Cancelar',
      acceptButtonProps: { severity: 'danger' },
      rejectButtonProps: { severity: 'secondary', text: true },
      accept: () => void this.ejecutar(this.api.desactivar(this.id()), 'Cliente desactivado'),
    });
  }

  protected abrirEdicion(): void {
    this.erroresEdicion.set({});
    this.mensajeEdicion.set(null);
    this.editando.set(true);
  }

  protected async guardarEdicion(datos: NuevoCliente): Promise<void> {
    const actual = this.ficha();
    if (!actual) {
      return;
    }
    this.ocupado.set(true);
    this.erroresEdicion.set({});
    this.mensajeEdicion.set(null);
    try {
      const { cedula, nombres, apellidos, telefono } = datos;
      this.ficha.set(await firstValueFrom(
        this.api.actualizar(actual.id, { cedula, nombres, apellidos, telefono, version: actual.version })));
      this.editando.set(false);
      this.avisos.add({ severity: 'success', summary: 'Cambios guardados', key: 'global' });
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.codigo === 'VALIDACION' && problema.errores) {
        this.erroresEdicion.set(Object.fromEntries(problema.errores.map((err) => [err.campo, err.mensaje])));
      } else if (problema.codigo === 'CEDULA_DUPLICADA') {
        this.erroresEdicion.set({ cedula: problema.detail });
      } else if (problema.status !== 0 && problema.status < 500) {
        this.mensajeEdicion.set(problema.detail);
      }
    } finally {
      this.ocupado.set(false);
    }
  }

  protected volver(): void {
    void this.router.navigate(['/clientes']);
  }

  /** Al anular una boleta cambian la lista y las cantidades. */
  protected boletaCambiada(): void {
    this.listaBoletas()?.recargar();
    void this.cargarPorRifa(this.id());
  }

  private async cargarPorRifa(id: number): Promise<void> {
    try {
      this.porRifa.set(await firstValueFrom(this.historial.porRifa(id)));
    } catch {
      this.porRifa.set([]);
    }
  }

  private async cargar(id: number): Promise<void> {
    this.noExiste.set(false);
    try {
      this.ficha.set(await firstValueFrom(this.api.ficha(id)));
    } catch (e) {
      if (problemaDe(e).status === 404) {
        this.noExiste.set(true);
      }
    }
  }

  private async ejecutar(accion: Observable<FichaCliente>, exito: string): Promise<void> {
    this.ocupado.set(true);
    try {
      this.ficha.set(await firstValueFrom(accion));
      this.avisos.add({ severity: 'success', summary: exito, key: 'global' });
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.status !== 0 && problema.status < 500 && problema.status !== 403) {
        this.avisos.add({ severity: 'error', summary: 'No se pudo completar', detail: problema.detail, key: 'global' });
      }
    } finally {
      this.ocupado.set(false);
    }
  }
}
