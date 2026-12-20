import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

/** Secciones de Configuración (mockup: Boleta, General, Impresora, Usuarios, Respaldos, Auditoría). */
const SECCIONES = [
  { ruta: 'boleta', etiqueta: 'Boleta', fase: 'F6' },
  { ruta: 'general', etiqueta: 'General', fase: 'F11' },
  { ruta: 'impresora', etiqueta: 'Impresora', fase: 'F6' },
  { ruta: 'usuarios', etiqueta: 'Usuarios', fase: null },
  { ruta: 'respaldos', etiqueta: 'Respaldos', fase: 'F11' },
  { ruta: 'auditoria', etiqueta: 'Auditoría', fase: 'F11' },
] as const;

/** Configuración (solo ADM). En F3 solo funciona Usuarios; el resto llega en su fase. */
@Component({
  selector: 'tq-configuracion-layout',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header class="tq-cabecera">
      <div>
        <h1>Configuración</h1>
        <p>Solo administradores.</p>
      </div>
    </header>
    <nav class="pestanas" aria-label="Secciones de configuración">
      @for (s of secciones; track s.ruta) {
        @if (s.fase) {
          <span class="pestana deshabilitada" [title]="'Llega en la fase ' + s.fase">{{ s.etiqueta }}</span>
        } @else {
          <a class="pestana" [routerLink]="s.ruta" routerLinkActive="activa">{{ s.etiqueta }}</a>
        }
      }
    </nav>
    <router-outlet />
  `,
  styles: `
    .pestanas { display: flex; gap: 4px; margin-bottom: 18px; border-bottom: 1px solid var(--color-borde);
                overflow-x: auto; overflow-y: hidden; scrollbar-width: none; }
    .pestana { padding: 9px 14px; margin-bottom: -1px; border-bottom: 2px solid transparent; white-space: nowrap;
               color: var(--color-texto-2); font-weight: 500; text-decoration: none; }
    .pestana.activa { color: var(--color-accion-600); border-bottom-color: var(--color-accion); }
    .pestana.deshabilitada { color: var(--color-texto-3); opacity: .6; cursor: default; }
  `,
})
export class ConfiguracionLayout {
  protected readonly secciones = SECCIONES;
}
