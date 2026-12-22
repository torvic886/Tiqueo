import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Dialog } from 'primeng/dialog';
import { Message } from 'primeng/message';
import { Skeleton } from 'primeng/skeleton';
import { ToggleSwitch } from 'primeng/toggleswitch';
import { firstValueFrom } from 'rxjs';

import { problemaDe } from '../../core/models/api';
import { CodigoQr } from '../../shared/ui/codigo-qr';
import { AccesoRed, ConfiguracionApi, Firewall } from './configuracion.api';

/** Acceso desde celulares y tablets de la misma red (RF-CFG-08, D-37). */
@Component({
  selector: 'tq-acceso-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, Button, Dialog, Message, Skeleton, ToggleSwitch, CodigoQr],
  templateUrl: './acceso.page.html',
  styleUrl: './acceso.page.css',
})
export class AccesoPage implements OnInit {
  private readonly api = inject(ConfiguracionApi);
  private readonly avisos = inject(MessageService);

  protected readonly estado = signal<AccesoRed | null>(null);
  /** Al cancelar, el interruptor vuelve a su posición. */
  private readonly interruptor = viewChild<ToggleSwitch>('interruptor');
  protected readonly fallo = signal(false);
  protected readonly enviando = signal(false);
  protected readonly confirmando = signal(false);
  /** `undefined` mientras Windows responde. */
  protected readonly firewall = signal<Firewall | undefined>(undefined);
  /** Quien entró por la red se queda sin conexión al apagar el acceso. */
  protected readonly desdeLaRed = location.protocol === 'https:';

  protected readonly urlCertificado = computed(() => `${this.estado()?.url}/api/acceso/tiqueo.crt`);
  protected readonly comando = computed(() =>
    `New-NetFirewallRule -DisplayName 'Tiqueo (red local)' -Direction Inbound -Action Allow -Protocol TCP `
    + `-LocalPort ${this.estado()?.puerto} -Profile Private -RemoteAddress LocalSubnet`);

  ngOnInit(): void {
    void this.cargar();
  }

  protected async cargar(): Promise<void> {
    this.fallo.set(false);
    try {
      this.mostrar(await firstValueFrom(this.api.acceso()));
    } catch {
      this.fallo.set(true);
    }
  }

  /** Encender pide confirmación; apagar, solo si deja sin conexión a quien lo hace. */
  protected alternar(): void {
    if (!this.estado()?.activo || this.desdeLaRed) {
      this.confirmando.set(true);
    } else {
      void this.cambiar();
    }
  }

  protected async cambiar(): Promise<void> {
    const actual = this.estado();
    if (!actual || this.enviando()) {
      return;
    }
    this.enviando.set(true);
    try {
      const nuevo = await firstValueFrom(this.api.cambiarAcceso(!actual.activo));
      this.mostrar(nuevo);
      this.avisos.add({
        severity: 'success',
        summary: nuevo.activo ? 'Acceso activado' : 'Acceso desactivado',
        detail: nuevo.activo ? undefined : 'Los demás dispositivos ya no pueden entrar.',
        key: 'global',
      });
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.status !== 0 && problema.status < 500) {
        this.avisos.add({ severity: 'error', summary: 'No se cambió el acceso', detail: problema.detail, key: 'global', life: 8000 });
      }
    } finally {
      this.enviando.set(false);
      this.confirmando.set(false);
    }
  }

  protected cancelado(): void {
    this.interruptor()?.writeModelValue(this.estado()?.activo ?? false);
  }

  protected async revisarFirewall(): Promise<void> {
    this.firewall.set(undefined);
    try {
      this.firewall.set(await firstValueFrom(this.api.firewall()));
    } catch {
      this.firewall.set({ publica: null, regla: null });
    }
  }

  protected async copiar(texto: string): Promise<void> {
    try {
      await navigator.clipboard.writeText(texto);
      this.avisos.add({ severity: 'success', summary: 'Copiado', key: 'global' });
    } catch {
      this.avisos.add({ severity: 'warn', summary: 'No se pudo copiar', detail: 'Seleccione el texto y cópielo a mano.', key: 'global' });
    }
  }

  private mostrar(estado: AccesoRed): void {
    this.estado.set(estado);
    if (estado.activo) {
      void this.revisarFirewall();
    }
  }
}
