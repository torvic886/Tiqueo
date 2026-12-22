import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, numberAttribute, signal, untracked, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LucideArrowLeft, LucideDownload, LucideTrophy } from '@lucide/angular';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Message } from 'primeng/message';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom } from 'rxjs';

import { problemaDe } from '../../core/models/api';
import { RifaActivaStore } from '../../core/rifas/rifa-activa.store';
import { RifasApi } from '../../core/rifas/rifas.api';
import { ZONA_COLOMBIA } from '../../shared/formato/formato';
import { TelefonoPipe } from '../../shared/formato/telefono.pipe';
import { LectorQr } from '../../shared/ui/lector-qr';
import { numeroBoleta } from '../generar/entregas.models';
import { ResultadoRevision } from './resultado-revision';
import { SorteoApi } from './sorteo.api';
import { EstadoSorteo, PremioSorteo, Revision, siguientePremio } from './sorteo.models';

/** Sorteo con urna y registro de ganadores (RF-GAN, 05_FLUJOS F5). Solo ADM. */
@Component({
  selector: 'tq-sorteo-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, RouterLink, Button, Message, Skeleton, TelefonoPipe, LectorQr, ResultadoRevision,
    LucideArrowLeft, LucideDownload, LucideTrophy],
  templateUrl: './sorteo.page.html',
  styleUrl: './sorteo.page.css',
})
export class SorteoPage {
  private readonly api = inject(SorteoApi);
  private readonly rifas = inject(RifasApi);
  private readonly rifaActiva = inject(RifaActivaStore);
  private readonly avisos = inject(MessageService);

  /** Parámetro de ruta /rifas/:id/sorteo. */
  readonly id = input.required({ transform: numberAttribute });

  protected readonly numero = numeroBoleta;
  protected readonly zona = ZONA_COLOMBIA;
  protected readonly sorteo = signal<EstadoSorteo | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly premio = signal<PremioSorteo | null>(null);
  protected readonly revision = signal<Revision | null>(null);
  protected readonly ocupado = signal(false);
  private readonly lector = viewChild(LectorQr);
  private lectura = '';

  protected readonly fechaDistinta = computed(() => {
    const hoy = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Bogota' }).format(new Date());
    return this.sorteo()?.fechaSorteo !== hoy;
  });

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => void this.cargar(id));
    });
  }

  protected urlActa(id: number): string {
    return this.api.urlActa(id);
  }

  protected elegir(p: PremioSorteo): void {
    this.premio.set(p);
    this.limpiar();
  }

  protected limpiar(): void {
    this.revision.set(null);
    this.lectura = '';
    this.lector()?.enfocar();
  }

  /** Una lectura nueva reemplaza a la anterior: nunca confirma por sí sola al ganador. */
  protected async revisar(lectura: string): Promise<void> {
    const p = this.premio();
    if (!p || this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    this.revision.set(null);
    try {
      const r = await firstValueFrom(this.api.validar(this.id(), p.id, lectura));
      this.lectura = lectura;
      this.revision.set(r);
      if (r.motivo !== 'VALIDA') {
        this.sorteo.set(await firstValueFrom(this.api.estado(this.id())));
      }
    } catch (e) {
      this.avisarError(e);
    } finally {
      this.ocupado.set(false);
    }
  }

  protected async confirmar(): Promise<void> {
    const p = this.premio();
    const boleta = this.revision()?.boleta;
    if (!p || !boleta || this.ocupado()) {
      return;
    }
    this.ocupado.set(true);
    try {
      this.mostrar(await firstValueFrom(this.api.registrarGanador(this.id(), p.id, this.lectura)));
      this.avisos.add({ severity: 'success', summary: `Ganador registrado: ${p.nombre}`, detail: `${numeroBoleta(boleta.numero)} · ${boleta.cliente}`, key: 'global' });
    } catch (e) {
      this.avisarError(e);
    } finally {
      this.ocupado.set(false);
    }
  }

  protected async cerrarRifa(): Promise<void> {
    this.ocupado.set(true);
    try {
      const rifa = await firstValueFrom(this.rifas.detalle(this.id()));
      await firstValueFrom(this.rifas.cambiarEstado(rifa.id, 'CERRADA', rifa.version));
      void this.rifaActiva.recargar();
      await this.cargar(this.id());
    } catch (e) {
      this.avisarError(e);
    } finally {
      this.ocupado.set(false);
    }
  }

  private async cargar(id: number): Promise<void> {
    try {
      this.mostrar(await firstValueFrom(this.api.estado(id)));
    } catch (e) {
      this.error.set(problemaDe(e).detail);
    }
  }

  private mostrar(s: EstadoSorteo): void {
    this.sorteo.set(s);
    this.premio.set(siguientePremio(s.premios));
    this.limpiar();
    setTimeout(() => this.lector()?.enfocar());
  }

  private avisarError(e: unknown): void {
    const problema = problemaDe(e);
    this.avisos.add({ severity: 'error', summary: 'No se pudo completar', detail: problema.errores?.[0]?.mensaje ?? problema.detail, key: 'global', life: 6000 });
  }
}
