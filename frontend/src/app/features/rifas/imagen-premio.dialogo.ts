import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Dialog } from 'primeng/dialog';
import { firstValueFrom, Observable } from 'rxjs';

import { problemaDe } from '../../core/models/api';
import { RifasApi, urlImagenPremio } from '../../core/rifas/rifas.api';
import { DetalleRifa, Premio } from '../../core/rifas/rifas.models';
import { reducirImagen } from '../../shared/imagen/reducir-imagen';

const LADO_MAXIMO = 800;

/** Ver, cambiar o quitar la imagen de un premio (RF-RIF-02). Solo se ve en pantalla, no en la boleta. */
@Component({
  selector: 'tq-imagen-premio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Button, Dialog],
  template: `
    <p-dialog [header]="premio()?.nombre ?? ''" [visible]="!!premio()" (visibleChange)="!$event && cerrarDialogo()"
              [modal]="true" [draggable]="false" [style]="{ width: 'min(480px, 96vw)' }">
      @if (premio(); as p) {
        @if (url(); as u) {
          <img class="foto" [src]="u" [alt]="p.nombre" />
        } @else {
          <p class="vacia">Este premio no tiene imagen.</p>
        }
        @if (error(); as mensaje) {
          <small class="tq-error-campo" role="alert">{{ mensaje }}</small>
        }
        @if (editable()) {
          <small class="tq-ayuda">PNG o JPG. Solo se ve en la pantalla; no se imprime en la boleta.</small>
          <input #archivo type="file" accept="image/png,image/jpeg" hidden (change)="elegir(archivo)" />
          <div class="mt-4 flex flex-wrap justify-end gap-2">
            @if (p.conImagen) {
              <p-button label="Quitar imagen" severity="danger" [text]="true" [disabled]="ocupado()" (onClick)="quitar()" />
            }
            <p-button [label]="p.conImagen ? 'Cambiar imagen' : 'Elegir imagen'" [loading]="ocupado()"
                      (onClick)="archivo.click()" />
          </div>
        }
      }
    </p-dialog>
  `,
  styles: `
    .foto { display: block; width: 100%; max-height: 50vh; object-fit: contain; border-radius: 10px; background: var(--color-fondo); }
    .vacia { margin: 0; padding: 36px 12px; text-align: center; border-radius: 10px; background: var(--color-fondo); color: var(--color-texto-2); }
  `,
})
export class ImagenPremioDialogo {
  private readonly api = inject(RifasApi);
  private readonly avisos = inject(MessageService);

  readonly rifaId = input.required<number>();
  /** Premio abierto; `null` cierra el diálogo. */
  readonly premio = input<Premio | null>(null);
  readonly editable = input(false);
  readonly cambio = output<DetalleRifa>();
  readonly cerrar = output<void>();

  protected readonly url = computed(() => urlImagenPremio(this.rifaId(), this.premio()));
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);

  protected cerrarDialogo(): void {
    this.error.set(null);
    this.cerrar.emit();
  }

  protected async elegir(entrada: HTMLInputElement): Promise<void> {
    const archivo = entrada.files?.[0];
    const premio = this.premio();
    entrada.value = '';
    if (!archivo || !premio) {
      return;
    }
    this.error.set(null);
    let imagen: Blob;
    try {
      imagen = await reducirImagen(archivo, LADO_MAXIMO);
    } catch {
      this.error.set('No se pudo leer la imagen. Elija un archivo PNG o JPG.');
      return;
    }
    await this.guardar(this.api.cambiarImagen(this.rifaId(), premio, imagen), 'Imagen guardada');
  }

  protected quitar(): void {
    const premio = this.premio();
    if (premio) {
      void this.guardar(this.api.quitarImagen(this.rifaId(), premio), 'Imagen retirada');
    }
  }

  private async guardar(accion: Observable<DetalleRifa>, exito: string): Promise<void> {
    this.ocupado.set(true);
    this.error.set(null);
    try {
      this.cambio.emit(await firstValueFrom(accion));
      this.avisos.add({ severity: 'success', summary: exito, key: 'global' });
      this.cerrarDialogo();
    } catch (e) {
      const problema = problemaDe(e);
      this.error.set(problema.errores?.[0]?.mensaje ?? problema.detail);
    } finally {
      this.ocupado.set(false);
    }
  }
}
