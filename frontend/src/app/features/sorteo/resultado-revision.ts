import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { LucideCircleCheck, LucideCircleX, LucideUndo2 } from '@lucide/angular';

import { FORMATO_FECHA_HORA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { TelefonoPipe } from '../../shared/formato/telefono.pipe';
import { numeroBoleta } from '../generar/entregas.models';
import { Revision, tonoDe } from './sorteo.models';

/** Resultado de revisar una boleta, en el sorteo o en "Verificar boleta". Las acciones van como contenido. */
@Component({
  selector: 'tq-resultado-revision',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, TelefonoPipe, LucideCircleCheck, LucideCircleX, LucideUndo2],
  styles: `
    .caja { display: flex; flex-direction: column; gap: 14px; padding: 18px 20px; border-radius: 14px; border: 1px solid; background: #fff; }
    .ok { border-color: var(--color-ok); } .pend { border-color: var(--color-pend); } .err { border-color: var(--color-err); }
    .titulo { display: flex; align-items: center; gap: 10px; font-size: 16.5px; font-weight: 650; }
    .titulo svg { width: 24px; height: 24px; flex-shrink: 0; }
    .ok .titulo { color: var(--color-ok); } .pend .titulo { color: var(--color-pend); } .err .titulo { color: var(--color-err); }
    .datos { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 24px; }
    .grande { font-size: 34px; line-height: 1.1; }
    .nombre { font-size: 19px; font-weight: 650; }
    .badges { display: flex; flex-wrap: wrap; gap: 6px; }
  `,
  template: `
    @let r = revision();
    <div class="caja" [class]="tono()">
      <div class="titulo">
        @switch (tono()) {
          @case ('ok') { <svg lucideCircleCheck></svg> }
          @case ('pend') { <svg lucideUndo2></svg> }
          @default { <svg lucideCircleX></svg> }
        }
        <span>{{ r.motivo === 'VALIDA' && !r.conQr ? 'Boleta encontrada' : r.mensaje }}</span>
      </div>
      @if (r.boleta; as b) {
        <div class="datos">
          <span class="tq-numero grande">{{ numero(b.numero) }}</span>
          <div>
            <div class="nombre">{{ b.cliente }}</div>
            <div class="text-[var(--color-texto-2)] tq-num">C.C. {{ b.cedula }} · {{ b.telefono | telefono }}</div>
          </div>
        </div>
        <div class="badges">
          @if (r.conQr) { <span class="tq-badge tq-badge-ok">Firma verificada</span> } @else { <span class="tq-badge tq-badge-pend">Sin comprobar la firma</span> }
          @if (b.ganadora) { <span class="tq-badge tq-badge-ok">Ganadora</span> }
          <span class="tq-badge tq-badge-neutro">{{ b.rifa }}</span>
          <span class="tq-badge tq-badge-neutro">Premio: {{ b.premio }}</span>
          @if (r.copia) { <span class="tq-badge tq-badge-neutro">Copia {{ r.copia }}{{ r.copia === b.copiaVigente ? ' (vigente)' : '' }}</span> }
          <span class="tq-badge tq-badge-neutro">Entregada {{ b.entregadaEn | date: formato : zona }}</span>
        </div>
      }
      <ng-content />
    </div>
  `,
})
export class ResultadoRevision {
  readonly revision = input.required<Revision>();
  protected readonly tono = computed(() => tonoDe(this.revision().motivo));
  protected readonly numero = numeroBoleta;
  protected readonly formato = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;
}
