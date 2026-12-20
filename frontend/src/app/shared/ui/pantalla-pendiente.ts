import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { LucideHammer } from '@lucide/angular';

/**
 * Marcador de las pantallas que se construyen en fases posteriores (07_PLAN_IMPLEMENTACION).
 * Recibe los datos desde la ruta (withComponentInputBinding).
 */
@Component({
  selector: 'tq-pantalla-pendiente',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [LucideHammer],
  template: `
    <header class="mb-[18px]">
      <h1 class="m-0 text-[22px] font-bold tracking-tight">{{ titulo() }}</h1>
      <p class="m-0 mt-1 text-[var(--color-texto-2)]">{{ descripcion() }}</p>
    </header>
    <section class="tq-tarjeta p-10 text-center">
      <div class="mx-auto mb-3 grid h-12 w-12 place-items-center rounded-xl bg-[var(--color-accion-50)] text-[var(--color-accion-600)]">
        <svg lucideHammer class="h-6 w-6"></svg>
      </div>
      <div class="text-base font-semibold">En construcción · fase {{ fase() }}</div>
      <p class="mx-auto mt-1 mb-0 max-w-md text-[var(--color-texto-3)]">
        Esta pantalla se construye en la fase {{ fase() }} del plan de implementación, siguiendo los mockups aprobados.
      </p>
    </section>
  `,
})
export class PantallaPendiente {
  readonly titulo = input.required<string>();
  readonly descripcion = input<string>('');
  readonly fase = input.required<string>();
}
