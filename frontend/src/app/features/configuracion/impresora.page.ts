import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ConfirmationService, MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { ConfirmDialog } from 'primeng/confirmdialog';
import { Select } from 'primeng/select';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom } from 'rxjs';

import { ImpresionApi } from '../../core/impresora/impresion.api';
import { AjustesImpresora, FilaTrabajo, terminado } from '../../core/impresora/impresion.models';
import { ImpresoraStore } from '../../core/impresora/impresora.store';
import { problemaDe } from '../../core/models/api';
import { BADGE_IMPRESION, ETIQUETA_IMPRESION } from '../generar/entregas.models';

const SEGUIR_PRUEBA_MS = 1000;
const ACTUALIZAR_MS = 5000;

/** Impresora y agente (RF-PRN-06 y 09, solo ADM). */
@Component({
  selector: 'tq-impresora-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, Button, ConfirmDialog, Select, Skeleton],
  providers: [ConfirmationService],
  styles: `
    :host { display: grid; gap: 14px; max-width: 640px; }
    section > header { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 12px 16px; border-bottom: 1px solid var(--color-borde); }
    h2 { margin: 0; font-size: 15px; font-weight: 600; }
    .cuerpo { display: flex; flex-direction: column; align-items: flex-start; gap: 14px; padding: 16px; }
    p { margin: 0; }
    .campo { width: 100%; }
  `,
  template: `
    @if (fallo()) {
      <section class="tq-tarjeta"><div class="cuerpo">
        <p>No se pudo cargar el estado de la impresora.</p>
        <p-button label="Reintentar" [outlined]="true" (onClick)="cargar()" />
      </div></section>
    } @else if (ajustes(); as a) {
      <section class="tq-tarjeta">
        <header>
          <h2>Impresora de boletas</h2>
          <span class="tq-badge" [class]="listo() ? 'tq-badge-ok' : 'tq-badge-err'">{{ listo() ? 'Lista' : 'No disponible' }}</span>
        </header>
        <div class="cuerpo">
          @if (a.estado.detalle; as detalle) { <p>{{ detalle }}</p> }
          @if (a.estado.simulacion) {
            <p>Modo simulación: cada boleta se guarda como imagen y no sale en papel.</p>
          } @else if (a.disponibles.length) {
            <div class="campo">
              <label class="tq-etiqueta" for="imp-nombre">Impresora</label>
              <p-select inputId="imp-nombre" [options]="a.disponibles" placeholder="Elija la impresora" appendTo="body" [fluid]="true"
                        [disabled]="ocupado()" [ngModel]="a.estado.impresora || null" (ngModelChange)="elegir($event)" />
              <small class="tq-ayuda">Son las instaladas en Windows, en el equipo del agente de impresión.</small>
            </div>
          }
          <div class="flex flex-wrap items-center gap-3">
            <p-button label="Imprimir una prueba" [disabled]="!listo()" [loading]="probando()" (onClick)="probar()" />
            @if (prueba(); as t) {
              <span class="tq-badge" [class]="badge[t.estado]" role="status">{{ etiqueta[t.estado] }}</span>
              @if (t.error) { <span class="tq-error-campo">{{ t.error }}</span> }
            }
          </div>
          <small class="tq-ayuda">La prueba no usa números de ninguna rifa. Revise las tildes, el corte y que el código QR se lea.</small>
        </div>
      </section>
      <section class="tq-tarjeta">
        <header><h2>Agente de impresión</h2><span class="tq-ayuda">{{ a.versionAgente ? 'Versión ' + a.versionAgente : 'Sin conexión' }}</span></header>
        <div class="cuerpo">
          <p>Es el programa que envía las boletas a la impresora. Se identifica con una clave que Tiqueo guarda en este equipo.</p>
          <p-button label="Renovar la clave…" severity="secondary" [outlined]="true" [disabled]="ocupado()" (onClick)="pedirRenovar()" />
        </div>
      </section>
    } @else {
      <section class="tq-tarjeta" role="status" aria-label="Cargando"><div class="cuerpo"><p-skeleton width="50%" /><p-skeleton height="42px" /><p-skeleton width="160px" height="40px" /></div></section>
    }
    <p-confirmdialog />
  `,
})
export class ImpresoraPage implements OnInit {
  private readonly api = inject(ImpresionApi);
  private readonly store = inject(ImpresoraStore);
  private readonly avisos = inject(MessageService);
  private readonly confirmacion = inject(ConfirmationService);
  private readonly destruir = inject(DestroyRef);

  protected readonly etiqueta = ETIQUETA_IMPRESION;
  protected readonly badge = BADGE_IMPRESION;
  protected readonly ajustes = signal<AjustesImpresora | null>(null);
  protected readonly fallo = signal(false);
  protected readonly ocupado = signal(false);
  protected readonly prueba = signal<FilaTrabajo | null>(null);
  protected readonly probando = signal(false);
  protected readonly listo = computed(() => this.ajustes()?.estado.situacion === 'LISTA');

  private vivo = true;

  ngOnInit(): void {
    void this.cargar();
    const reloj = setInterval(() => !document.hidden && !this.ocupado() && !this.fallo() && void this.cargar(), ACTUALIZAR_MS);
    this.destruir.onDestroy(() => {
      clearInterval(reloj);
      this.vivo = false;
    });
  }

  protected async cargar(): Promise<void> {
    try {
      const ajustes = await firstValueFrom(this.api.ajustes());
      if (!this.ocupado()) {
        this.ajustes.set(ajustes);
      }
      this.fallo.set(false);
    } catch {
      this.fallo.set(true);
    }
  }

  protected async elegir(nombre: string): Promise<void> {
    this.ocupado.set(true);
    try {
      this.ajustes.set(await firstValueFrom(this.api.elegir(nombre)));
      this.avisos.add({ severity: 'success', summary: 'Impresora elegida', detail: nombre, key: 'global' });
      void this.store.recargar();
    } catch (e) {
      this.avisarError(e, 'No se guardó');
    } finally {
      this.ocupado.set(false);
    }
  }

  protected async probar(): Promise<void> {
    this.probando.set(true);
    try {
      let trabajo = await firstValueFrom(this.api.prueba());
      this.prueba.set(trabajo);
      while (this.vivo && !terminado(trabajo.estado)) {
        await new Promise((r) => setTimeout(r, SEGUIR_PRUEBA_MS));
        trabajo = await firstValueFrom(this.api.trabajo(trabajo.id));
        this.prueba.set(trabajo);
      }
    } catch (e) {
      this.avisarError(e, 'No se imprimió la prueba');
    } finally {
      this.probando.set(false);
    }
  }

  protected pedirRenovar(): void {
    this.confirmacion.confirm({
      header: 'Renovar la clave del agente',
      message: 'La clave actual deja de servir. El agente de este equipo toma la nueva solo.',
      acceptLabel: 'Renovar',
      rejectLabel: 'Cancelar',
      rejectButtonProps: { severity: 'secondary', text: true },
      accept: () => void this.renovar(),
    });
  }

  private async renovar(): Promise<void> {
    this.ocupado.set(true);
    try {
      await firstValueFrom(this.api.renovarToken());
      this.avisos.add({ severity: 'success', summary: 'Clave renovada', key: 'global' });
    } catch (e) {
      this.avisarError(e, 'No se renovó la clave');
    } finally {
      this.ocupado.set(false);
    }
  }

  /** Los fallos de conexión y del servidor ya los avisa el interceptor. */
  private avisarError(e: unknown, resumen: string): void {
    const problema = problemaDe(e);
    if (problema.status >= 400 && problema.status < 500) {
      this.avisos.add({ severity: 'error', summary: resumen, detail: problema.errores?.[0]?.mensaje ?? problema.detail, key: 'global' });
    }
  }
}
