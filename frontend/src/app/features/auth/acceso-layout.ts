import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { LucideTicket } from '@lucide/angular';

/** Marco común de las pantallas sin sesión (login, bienvenida, cambio de contraseña). */
@Component({
  selector: 'tq-acceso-layout',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [LucideTicket],
  template: `
    <div class="fondo">
      <section class="tq-tarjeta caja">
        <header class="flex items-center gap-3 mb-5">
          <span class="logo"><svg lucideTicket class="w-5 h-5"></svg></span>
          <div>
            <div class="text-[17px] font-bold leading-tight">Tiqueo</div>
            <div class="text-xs text-[var(--color-texto-3)]">Rifas y sorteos</div>
          </div>
        </header>
        <h1 class="m-0 text-[21px] font-bold tracking-tight">{{ titulo() }}</h1>
        @if (subtitulo()) {
          <p class="mt-1 mb-0 text-[var(--color-texto-2)]">{{ subtitulo() }}</p>
        }
        <div class="mt-5">
          <ng-content />
        </div>
      </section>
    </div>
  `,
  styles: `
    .fondo { min-height: 100dvh; display: grid; place-items: center; padding: 20px;
             background: radial-gradient(1200px 600px at 10% -10%, #1f3563 0%, transparent 60%), var(--color-noche-950); }
    .caja { width: min(420px, 100%); padding: 28px; }
    .logo { width: 38px; height: 38px; border-radius: 10px; display: grid; place-items: center; color: #fff;
            background: linear-gradient(135deg, #3b7bff, var(--color-noche-700)); }
  `,
})
export class AccesoLayout {
  readonly titulo = input.required<string>();
  readonly subtitulo = input<string>('');
}
