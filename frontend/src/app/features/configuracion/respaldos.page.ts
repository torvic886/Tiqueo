import { DatePipe, NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { FormsModule, NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { LucideDatabaseBackup } from '@lucide/angular';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Dialog } from 'primeng/dialog';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { problemaDe } from '../../core/models/api';
import { AvisoRespaldoStore } from '../../core/respaldos/aviso-respaldo.store';
import { EsqueletoTabla } from '../../shared/esqueleto/esqueleto-tabla';
import { formatearBytes } from '../../shared/formato/bytes';
import { FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { ConfiguracionApi, EstadoRespaldos, Respaldo, UnidadUsb } from './configuracion.api';

type Dialogo = { tipo: 'copiar' | 'restaurar'; respaldo: Respaldo } | { tipo: 'programar' };

export const PALABRA_RESTAURAR = 'RESTAURAR';

/** Respaldos (RF-CFG-02 a 05, flujo F9): programación, copia a USB y restauración. */
@Component({
  selector: 'tq-respaldos-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, NgTemplateOutlet, FormsModule, ReactiveFormsModule, Button, Dialog, InputText, Message, Skeleton, EsqueletoTabla, LucideDatabaseBackup],
  templateUrl: './respaldos.page.html',
  styleUrl: './respaldos.page.css',
})
export class RespaldosPage implements OnInit {
  private readonly api = inject(ConfiguracionApi);
  private readonly auth = inject(AuthStore);
  private readonly aviso = inject(AvisoRespaldoStore);
  private readonly avisos = inject(MessageService);
  private readonly router = inject(Router);

  protected readonly zona = ZONA_COLOMBIA;
  protected readonly formatoFecha = FORMATO_FECHA_HORA;
  protected readonly bytes = formatearBytes;
  protected readonly palabra = PALABRA_RESTAURAR;

  protected readonly estado = signal<EstadoRespaldos | null>(null);
  /** El más reciente de los datos actuales; los previos guardan datos reemplazados. */
  protected readonly ultimo = computed(() => this.estado()?.respaldos.find((r) => !r.previo)?.archivo);
  protected readonly fallo = signal(false);
  protected readonly respaldando = signal(false);
  protected readonly dialogo = signal<Dialogo | null>(null);
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly unidades = signal<UnidadUsb[] | null>(null);
  protected readonly escrito = signal('');
  protected readonly elegido = computed(() => {
    const d = this.dialogo();
    return d && d.tipo !== 'programar' ? d.respaldo : null;
  });

  protected readonly form = inject(NonNullableFormBuilder).group({
    carpeta: ['', Validators.required],
    hora: ['', Validators.required],
  });

  ngOnInit(): void {
    void this.cargar();
  }

  protected async cargar(): Promise<void> {
    this.fallo.set(false);
    try {
      this.estado.set(await firstValueFrom(this.api.respaldos()));
    } catch {
      this.fallo.set(true);
    }
  }

  protected async respaldar(): Promise<void> {
    if (this.respaldando()) {
      return;
    }
    this.respaldando.set(true);
    try {
      const hecho = await firstValueFrom(this.api.respaldar());
      this.avisos.add({ severity: 'success', summary: 'Respaldo hecho y comprobado', detail: `${hecho.archivo} · ${formatearBytes(hecho.bytes)}`, key: 'global' });
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.status !== 0 && problema.status < 500) {
        this.avisos.add({ severity: 'error', summary: 'No se hizo el respaldo', detail: problema.detail, key: 'global', life: 8000 });
      }
    } finally {
      this.respaldando.set(false);
      void this.cargar();
      void this.aviso.recargar();
    }
  }

  // ───────────── diálogos ─────────────

  protected abrirProgramar(estado: EstadoRespaldos): void {
    this.form.reset({ carpeta: estado.carpeta, hora: estado.hora.slice(0, 5) });
    this.abrir({ tipo: 'programar' });
  }

  protected abrirCopiar(respaldo: Respaldo): void {
    this.abrir({ tipo: 'copiar', respaldo });
    void this.buscarUnidades();
  }

  protected abrirRestaurar(respaldo: Respaldo): void {
    this.escrito.set('');
    this.abrir({ tipo: 'restaurar', respaldo });
  }

  /** Mientras se restaura no se puede cerrar. */
  protected cerrar(): void {
    if (!this.enviando()) {
      this.dialogo.set(null);
    }
  }

  protected async buscarUnidades(): Promise<void> {
    this.unidades.set(null);
    try {
      this.unidades.set(await firstValueFrom(this.api.unidades()));
    } catch {
      this.unidades.set([]);
    }
  }

  protected programar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { carpeta, hora } = this.form.getRawValue();
    void this.enviar(async () => {
      this.estado.set(await firstValueFrom(this.api.programar(carpeta, hora)));
      this.avisos.add({ severity: 'success', summary: 'Programación guardada', key: 'global' });
      void this.aviso.recargar();
    });
  }

  protected copiar(respaldo: Respaldo, unidad: UnidadUsb): void {
    void this.enviar(async () => {
      await firstValueFrom(this.api.copiar(respaldo.archivo, unidad.ruta));
      this.avisos.add({ severity: 'success', summary: 'Copiado y comprobado', detail: `${respaldo.archivo} en ${unidad.ruta}`, key: 'global', life: 8000 });
    });
  }

  protected restaurar(respaldo: Respaldo): void {
    if (this.escrito() !== PALABRA_RESTAURAR) {
      return;
    }
    void this.enviar(async () => {
      const { previo } = await firstValueFrom(this.api.restaurar(respaldo.archivo, this.escrito()));
      // Los usuarios también son los del respaldo: el servidor ya cerró todas las sesiones.
      this.auth.olvidar();
      this.avisos.add({
        severity: 'success',
        summary: 'Respaldo restaurado',
        detail: `Inicie sesión con un usuario de ese respaldo. Los datos anteriores quedaron en ${previo}.`,
        key: 'global',
        life: 15000,
      });
      await this.router.navigate(['/login']);
    });
  }

  private abrir(dialogo: Dialogo): void {
    this.error.set(null);
    this.dialogo.set(dialogo);
  }

  private async enviar(accion: () => Promise<void>): Promise<void> {
    if (this.enviando()) {
      return;
    }
    this.enviando.set(true);
    this.error.set(null);
    try {
      await accion();
      this.dialogo.set(null);
    } catch (e) {
      const problema = problemaDe(e);
      this.error.set(problema.errores?.map((x) => x.mensaje).join(' ') ?? problema.detail);
    } finally {
      this.enviando.set(false);
    }
  }
}
