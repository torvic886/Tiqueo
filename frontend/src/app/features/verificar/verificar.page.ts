import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { problemaDe } from '../../core/models/api';
import { LectorQr } from '../../shared/ui/lector-qr';
import { ResultadoRevision } from '../sorteo/resultado-revision';
import { SorteoApi } from '../sorteo/sorteo.api';
import { Revision } from '../sorteo/sorteo.models';

/** Verificar una boleta con su QR (RF-GAN-08, 05_FLUJOS F10). No cambia nada; queda en la auditoría. */
@Component({
  selector: 'tq-verificar-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [LectorQr, ResultadoRevision],
  template: `
    <section class="mx-auto flex max-w-[640px] flex-col gap-5">
      <header class="tq-cabecera">
        <div>
          <h1>Verificar boleta</h1>
          <p>Compruebe si una boleta es auténtica y está vigente. No cambia nada.</p>
        </div>
      </header>
      <tq-lector-qr titulo="Escanee el código QR de la boleta" ayuda="con el lector o con la cámara" marcador="Código QR" (leido)="verificar($event)" />
      <div aria-live="polite">
        @if (error(); as mensaje) {
          <p class="tq-error-campo m-0">{{ mensaje }}</p>
        } @else if (revision(); as r) {
          <tq-resultado-revision [revision]="r" />
        }
      </div>
    </section>
  `,
})
export class VerificarPage {
  private readonly api = inject(SorteoApi);
  protected readonly revision = signal<Revision | null>(null);
  protected readonly error = signal<string | null>(null);
  private readonly lector = viewChild.required(LectorQr);

  constructor() {
    afterNextRender(() => this.lector().enfocar());
  }

  protected async verificar(qr: string): Promise<void> {
    this.revision.set(null);
    this.error.set(null);
    try {
      this.revision.set(await firstValueFrom(this.api.verificar(qr)));
    } catch (e) {
      const problema = problemaDe(e);
      this.error.set(problema.errores?.[0]?.mensaje ?? problema.detail);
    }
  }
}
