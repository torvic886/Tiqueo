import { ChangeDetectionStrategy, Component, computed, inject, input, OnInit, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { LucideImage } from '@lucide/angular';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom, Observable } from 'rxjs';

import { problemaDe } from '../../core/models/api';
import { CodigoQr } from '../../shared/ui/codigo-qr';
import { Ajustes, ConfiguracionApi } from './configuracion.api';

const BYTES_LOGO = 2 * 1024 * 1024;
/** Mismo límite que la plantilla del agente: un logo más ancho va encima del nombre. */
const ANCHO_LOGO_AL_LADO = 240 / 96;

/** Nombre, mensaje y logo de la boleta, con vista previa del papel de 80 mm (RF-CFG-01, RF-BOL-04). */
@Component({
  selector: 'tq-boleta-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, RouterLink, Button, InputText, Message, Skeleton, LucideImage, CodigoQr],
  templateUrl: './boleta.page.html',
  styleUrl: './boleta.page.css',
})
export class BoletaPage implements OnInit {
  private readonly api = inject(ConfiguracionApi);
  private readonly avisos = inject(MessageService);

  /** /configuracion/boleta?inicio=1: se acaba de crear el administrador (05_FLUJOS F8). */
  readonly inicio = input<string>();

  protected readonly ajustes = signal<Ajustes | null>(null);
  protected readonly fallo = signal(false);
  protected readonly guardando = signal(false);
  protected readonly subiendo = signal(false);
  protected readonly errorLogo = signal<string | null>(null);

  protected readonly form = inject(NonNullableFormBuilder).group({
    nombreVisible: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(40)]],
    mensajeAgradecimiento: ['', Validators.maxLength(120)],
  });
  private readonly valores = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  protected readonly nombre = computed(() => this.valores().nombreVisible?.trim() || 'Nombre visible');
  protected readonly mensaje = computed(() => this.valores().mensajeAgradecimiento?.trim() ?? '');

  /** La fecha en la dirección evita ver un logo anterior guardado por el navegador. */
  protected readonly urlLogo = computed(() => {
    const version = this.ajustes()?.logoActualizadoEn;
    return version ? `/api/configuracion/logo?v=${encodeURIComponent(version)}` : null;
  });

  /** Mismo formato que una boleta real, pero sin una firma válida: Verificar boleta lo rechaza. */
  protected readonly qrEjemplo = 'JUAN PEREZ ROJAS CC 1098765432 TQ2.0.1245.1.0.2V6K0QHT9ABM4RD7NE1UGS5CJP';
  protected readonly logoAncho = signal(false);

  protected medirLogo(evento: Event): void {
    const logo = evento.target as HTMLImageElement;
    this.logoAncho.set(logo.naturalWidth / logo.naturalHeight > ANCHO_LOGO_AL_LADO);
  }

  ngOnInit(): void {
    void this.cargar();
  }

  protected async cargar(): Promise<void> {
    this.fallo.set(false);
    try {
      this.mostrar(await firstValueFrom(this.api.ajustes()));
    } catch {
      this.fallo.set(true);
    }
  }

  protected async guardar(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.guardando()) {
      return;
    }
    this.guardando.set(true);
    try {
      this.mostrar(await firstValueFrom(this.api.guardar(this.form.getRawValue())));
      this.avisos.add({ severity: 'success', summary: 'Boleta actualizada', detail: 'Se usará en las próximas impresiones.', key: 'global' });
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.status !== 0 && problema.status < 500) {
        this.avisos.add({ severity: 'error', summary: 'No se guardó', detail: problema.errores?.[0]?.mensaje ?? problema.detail, key: 'global' });
      }
    } finally {
      this.guardando.set(false);
    }
  }

  protected elegirLogo(entrada: HTMLInputElement): void {
    const archivo = entrada.files?.[0];
    entrada.value = '';
    if (!archivo) {
      return;
    }
    if (archivo.size > BYTES_LOGO) {
      this.errorLogo.set('La imagen supera el máximo de 2 MB.');
      return;
    }
    void this.cambiarLogo(this.api.cambiarLogo(archivo), 'Logo actualizado');
  }

  protected quitarLogo(): void {
    void this.cambiarLogo(this.api.quitarLogo(), 'Logo retirado');
  }

  private async cambiarLogo(accion: Observable<Ajustes>, resumen: string): Promise<void> {
    if (this.subiendo()) {
      return;
    }
    this.subiendo.set(true);
    this.errorLogo.set(null);
    try {
      // Solo cambia el logo: lo que se esté escribiendo en el formulario se conserva.
      this.ajustes.set(await firstValueFrom(accion));
      this.avisos.add({ severity: 'success', summary: resumen, key: 'global' });
    } catch (e) {
      const problema = problemaDe(e);
      this.errorLogo.set(problema.errores?.[0]?.mensaje ?? problema.detail);
    } finally {
      this.subiendo.set(false);
    }
  }

  private mostrar(ajustes: Ajustes): void {
    this.ajustes.set(ajustes);
    this.form.reset(ajustes);
  }
}
