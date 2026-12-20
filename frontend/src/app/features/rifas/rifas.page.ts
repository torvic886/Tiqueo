import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { Router } from '@angular/router';
import { LucideGift, LucidePlus } from '@lucide/angular';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Dialog } from 'primeng/dialog';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { problemaDe } from '../../core/models/api';
import { RifaActivaStore } from '../../core/rifas/rifa-activa.store';
import { RifasApi } from '../../core/rifas/rifas.api';
import { BADGE_ESTADO, DatosRifa, EstadoRifa, ETIQUETA_ESTADO, ResumenRifa } from '../../core/rifas/rifas.models';
import { RifaFormulario } from './rifa-formulario';

type Filtro = 'TODAS' | 'ACTIVA' | 'BORRADOR' | 'CERRADA' | 'FINALIZADAS';

/** Rifas y premios (RF-RIF): tarjetas por rifa, filtros por estado y creación (ADM). */
@Component({
  selector: 'tq-rifas-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, Button, Dialog, Skeleton, RifaFormulario, LucideGift, LucidePlus],
  templateUrl: './rifas.page.html',
  styleUrl: './rifas.page.css',
})
export class RifasPage implements OnInit {
  private readonly api = inject(RifasApi);
  private readonly router = inject(Router);
  private readonly avisos = inject(MessageService);
  protected readonly auth = inject(AuthStore);
  protected readonly rifaActiva = inject(RifaActivaStore);

  protected readonly etiquetas = ETIQUETA_ESTADO;
  protected readonly badges = BADGE_ESTADO;

  protected readonly rifas = signal<ResumenRifa[] | null>(null);
  protected readonly error = signal(false);
  protected readonly filtro = signal<Filtro>('TODAS');
  protected readonly dialogoNueva = signal(false);
  protected readonly enviando = signal(false);
  protected readonly erroresNueva = signal<Record<string, string>>({});
  protected readonly mensajeNueva = signal<string | null>(null);

  protected readonly filtros = computed(() => {
    const lista = this.rifas() ?? [];
    const contar = (estados: EstadoRifa[]) => lista.filter((r) => estados.includes(r.estado)).length;
    return [
      { id: 'TODAS' as Filtro, etiqueta: 'Todas', cantidad: lista.length },
      { id: 'ACTIVA' as Filtro, etiqueta: 'Activas', cantidad: contar(['ACTIVA']) },
      { id: 'BORRADOR' as Filtro, etiqueta: 'Borradores', cantidad: contar(['BORRADOR']) },
      { id: 'CERRADA' as Filtro, etiqueta: 'Cerradas', cantidad: contar(['CERRADA']) },
      { id: 'FINALIZADAS' as Filtro, etiqueta: 'Sorteadas o canceladas', cantidad: contar(['SORTEADA', 'CANCELADA']) },
    ];
  });

  protected readonly visibles = computed(() => {
    const lista = this.rifas() ?? [];
    switch (this.filtro()) {
      case 'TODAS':
        return lista;
      case 'FINALIZADAS':
        return lista.filter((r) => r.estado === 'SORTEADA' || r.estado === 'CANCELADA');
      default:
        return lista.filter((r) => r.estado === this.filtro());
    }
  });

  ngOnInit(): void {
    void this.cargar();
  }

  protected abrir(id: number): void {
    void this.router.navigate(['/rifas', id]);
  }

  protected nueva(): void {
    this.erroresNueva.set({});
    this.mensajeNueva.set(null);
    this.dialogoNueva.set(true);
  }

  protected async crear(datos: DatosRifa): Promise<void> {
    this.enviando.set(true);
    this.erroresNueva.set({});
    this.mensajeNueva.set(null);
    try {
      const rifa = await firstValueFrom(this.api.crear(datos));
      this.dialogoNueva.set(false);
      this.avisos.add({ severity: 'success', summary: 'Rifa creada', detail: 'Ahora agregue los premios y actívela.', key: 'global' });
      void this.router.navigate(['/rifas', rifa.id]);
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.codigo === 'VALIDACION' && problema.errores) {
        this.erroresNueva.set(Object.fromEntries(problema.errores.map((err) => [err.campo, err.mensaje])));
      } else if (problema.status !== 0 && problema.status < 500 && problema.status !== 403) {
        this.mensajeNueva.set(problema.detail);
      }
    } finally {
      this.enviando.set(false);
    }
  }

  protected async cargar(): Promise<void> {
    this.error.set(false);
    try {
      this.rifas.set(await firstValueFrom(this.api.listar()));
    } catch {
      this.error.set(true);
    }
  }
}
