import { ChangeDetectionStrategy, Component, ElementRef, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

/** Secciones de Configuración (mockup, más Acceso de D-37). */
const SECCIONES = [
  { ruta: 'boleta', etiqueta: 'Boleta', fase: null },
  { ruta: 'general', etiqueta: 'General', fase: null },
  { ruta: 'impresora', etiqueta: 'Impresora', fase: null },
  { ruta: 'usuarios', etiqueta: 'Usuarios', fase: null },
  { ruta: 'acceso', etiqueta: 'Acceso', fase: null },
  { ruta: 'respaldos', etiqueta: 'Respaldos', fase: null },
  { ruta: 'auditoria', etiqueta: 'Auditoría', fase: null },
] as const;

/** Configuración (solo ADM). Las secciones con fase todavía no están disponibles. */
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
          <a class="pestana" [routerLink]="s.ruta" routerLinkActive="activa" (isActiveChange)="$event && mostrarActiva()">{{ s.etiqueta }}</a>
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
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly secciones = SECCIONES;

  /** En un celular no caben todas: la activa siempre queda a la vista. */
  protected mostrarActiva(): void {
    setTimeout(() => {
      const activa = this.host.nativeElement.querySelector<HTMLElement>('.pestana.activa');
      const barra = activa?.parentElement;
      if (activa && barra) {
        barra.scrollLeft = activa.offsetLeft - barra.offsetLeft - (barra.clientWidth - activa.offsetWidth) / 2;
      }
    });
  }
}
