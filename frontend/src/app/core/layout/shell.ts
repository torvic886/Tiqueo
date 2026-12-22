import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import {
  LucideChartColumn,
  LucideChevronDown,
  LucideClock,
  LucideGift,
  LucidePrinter,
  LucideSearch,
  LucideSlidersHorizontal,
  LucideTicket,
  LucideUsers,
} from '@lucide/angular';
import { MenuItem } from 'primeng/api';
import { Menu } from 'primeng/menu';

import { AuthStore } from '../auth/auth.store';
import { InactividadService } from '../auth/inactividad.service';
import { ImpresoraStore } from '../impresora/impresora.store';
import { AvisoRespaldoStore } from '../respaldos/aviso-respaldo.store';
import { RifaActivaStore } from '../rifas/rifa-activa.store';
import { BloqueoPantalla } from './bloqueo-pantalla';
import { BusquedaUniversal } from './busqueda-universal';

/** Destinos de la navegación (D-09: sin menú lateral; D-36: barra inferior en celular). */
const DESTINOS = [
  { ruta: '/', etiqueta: 'Generar', exacto: true, principal: true },
  { ruta: '/historial', etiqueta: 'Historial', exacto: false, principal: false },
  { ruta: '/rifas', etiqueta: 'Rifas', exacto: false, principal: false },
  { ruta: '/clientes', etiqueta: 'Clientes', exacto: false, principal: false },
  { ruta: '/reportes', etiqueta: 'Reportes', exacto: false, principal: false },
] as const;

const REVISAR_RESPALDO_MS = 15 * 60_000;

/**
 * Estructura de la aplicación: barra superior (rifa activa, destinos, búsqueda, impresora y usuario),
 * barra inferior en tablet y celular, y bloqueo de pantalla por inactividad.
 */
@Component({
  selector: 'tq-shell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    DatePipe,
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    Menu,
    BloqueoPantalla,
    BusquedaUniversal,
    LucideTicket,
    LucideClock,
    LucideGift,
    LucideUsers,
    LucideChartColumn,
    LucideSearch,
    LucidePrinter,
    LucideSlidersHorizontal,
    LucideChevronDown,
  ],
  templateUrl: './shell.html',
  styleUrl: './shell.css',
  host: { '(document:keydown)': 'atajo($event)' },
})
export class Shell implements OnInit {
  protected readonly auth = inject(AuthStore);
  protected readonly inactividad = inject(InactividadService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly destinos = DESTINOS;
  protected readonly buscando = signal(false);
  protected readonly rifaActiva = inject(RifaActivaStore);
  protected readonly respaldo = inject(AvisoRespaldoStore);
  protected readonly impresora = inject(ImpresoraStore);
  protected readonly menuUsuario: MenuItem[] = this.crearMenuUsuario();

  /** Rifas activas para elegir la de trabajo, y acceso a la lista completa. */
  protected readonly menuRifas = computed<MenuItem[]>(() => {
    const elegida = this.rifaActiva.rifa()?.id;
    const activas = this.rifaActiva.activas();
    return [
      {
        label: activas.length ? 'Rifa de trabajo' : 'No hay rifas activas',
        items: [
          ...activas.map((r) => ({
            // La fecha distingue rifas con el mismo nombre.
            label: `${r.nombre} · sorteo ${r.fechaSorteo.split('-').reverse().join('/')}`,
            styleClass: r.id === elegida ? 'tq-menu-elegido' : undefined,
            command: () => this.rifaActiva.elegir(r.id),
          })),
          { separator: true },
          { label: 'Ver todas las rifas', command: () => void this.router.navigate(['/rifas']) },
        ],
      },
    ];
  });

  ngOnInit(): void {
    this.inactividad.vigilar(this.destroyRef);
    void this.rifaActiva.recargar();
    this.impresora.vigilar(this.destroyRef, () => !this.inactividad.bloqueada());
    if (this.auth.esAdmin()) {
      void this.respaldo.recargar();
      const reloj = setInterval(() => void this.respaldo.recargar(), REVISAR_RESPALDO_MS);
      this.destroyRef.onDestroy(() => clearInterval(reloj));
    }
  }

  /** Ctrl+K (o ⌘K) abre la búsqueda, salvo con la pantalla bloqueada o un diálogo abierto. */
  protected atajo(evento: KeyboardEvent): void {
    if ((evento.ctrlKey || evento.metaKey) && evento.key.toLowerCase() === 'k') {
      evento.preventDefault();
      if (!this.inactividad.bloqueada() && !document.querySelector('.p-dialog-mask')) {
        this.buscando.set(true);
      }
    }
  }

  protected async cerrarSesion(): Promise<void> {
    this.inactividad.limpiar();
    await this.auth.logout().catch(() => undefined);
    await this.router.navigate(['/login']);
  }

  private crearMenuUsuario(): MenuItem[] {
    const usuario = this.auth.usuario();
    return [
      {
        label: usuario ? `${usuario.nombreCompleto} · ${usuario.rol === 'ADM' ? 'Administrador' : 'Operador'}` : '',
        items: [
          { label: 'Configuración', visible: this.auth.esAdmin(), command: () => void this.router.navigate(['/configuracion']) },
          { label: 'Cambiar contraseña', command: () => void this.router.navigate(['/cambiar-password']) },
          { label: 'Bloquear pantalla', command: () => this.inactividad.bloquear() },
          { separator: true },
          { label: 'Cerrar sesión', command: () => void this.cerrarSesion() },
        ],
      },
    ];
  }
}
