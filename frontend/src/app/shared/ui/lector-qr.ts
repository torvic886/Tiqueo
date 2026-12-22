import { ChangeDetectionStrategy, Component, ElementRef, inject, input, OnDestroy, output, signal, viewChild } from '@angular/core';
import { LucideCamera, LucideQrCode } from '@lucide/angular';
import { Button } from 'primeng/button';
import { InputText } from 'primeng/inputtext';

/** Ancho al que se reduce cada cuadro de la cámara: suficiente para el QR y rápido en un celular. */
const ANCHO_CUADRO = 640;
const ENTRE_CUADROS_MS = 150;

/**
 * Lee el QR de una boleta con un lector USB (escribe el código y pulsa Enter) o con la cámara (RF-CFG-09).
 * La cámara solo funciona en este equipo (localhost) o por HTTPS: es una regla de los navegadores.
 */
@Component({
  selector: 'tq-lector-qr',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Button, InputText, LucideCamera, LucideQrCode],
  styles: `
    :host { display: block; }
    .marco { display: flex; flex-direction: column; align-items: center; gap: 12px; padding: 24px 20px; text-align: center;
             border: 2px dashed var(--color-borde-2); border-radius: 14px; background: #fff; }
    .icono { width: 34px; height: 34px; color: var(--color-accion); }
    b { font-size: 16px; }
    form { width: 100%; max-width: 340px; }
    input { text-align: center; font-size: 19px; }
    video { width: 100%; max-width: 420px; border-radius: 10px; background: var(--color-noche-950); }
  `,
  template: `
    <div class="marco">
      @if (camara()) {
        <video #video playsinline muted aria-label="Vista de la cámara"></video>
        <span class="tq-ayuda m-0">Acerque el código QR de la boleta.</span>
        <p-button label="Cerrar la cámara" severity="secondary" [outlined]="true" (onClick)="cerrarCamara()" />
      } @else {
        <svg lucideQrCode class="icono"></svg>
        <div><b>{{ titulo() }}</b><span class="tq-ayuda block m-0">{{ ayuda() }}</span></div>
        <form (submit)="$event.preventDefault(); enviar(campo.value)">
          <input #campo pInputText type="text" [fluid]="true" [placeholder]="marcador()" [attr.aria-label]="titulo()"
                 autocomplete="off" autocapitalize="off" spellcheck="false" maxlength="300" />
        </form>
        <p-button severity="secondary" [outlined]="true" (onClick)="abrirCamara()">
          <svg lucideCamera class="h-4 w-4"></svg> Usar la cámara
        </p-button>
      }
      @if (error(); as mensaje) { <small class="tq-error-campo m-0" role="alert">{{ mensaje }}</small> }
    </div>
  `,
})
export class LectorQr implements OnDestroy {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly titulo = input.required<string>();
  readonly ayuda = input('');
  readonly marcador = input('');
  readonly leido = output<string>();

  protected readonly camara = signal(false);
  protected readonly error = signal<string | null>(null);
  private readonly video = viewChild<ElementRef<HTMLVideoElement>>('video');
  private flujo: MediaStream | null = null;
  private temporizador: ReturnType<typeof setTimeout> | undefined;
  private destruido = false;

  ngOnDestroy(): void {
    this.destruido = true;
    this.detener();
  }

  /** Deja el campo vacío y listo para la siguiente lectura. */
  enfocar(): void {
    setTimeout(() => {
      const campo = this.host.nativeElement.querySelector('input');
      if (campo) {
        campo.value = '';
        campo.focus();
      }
    });
  }

  protected enviar(texto: string): void {
    if (texto.trim()) {
      this.error.set(null);
      this.leido.emit(texto.trim());
      this.enfocar();
    }
  }

  protected async abrirCamara(): Promise<void> {
    this.error.set(null);
    if (!navigator.mediaDevices?.getUserMedia) {
      this.error.set('La cámara necesita una conexión segura (HTTPS). Use el lector o abra Tiqueo en el equipo principal.');
      return;
    }
    try {
      const [flujo, { default: jsQR }] = await Promise.all([
        navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false }),
        import('jsqr'),
      ]);
      this.flujo = flujo;
      if (this.destruido) {
        this.detener();
        return;
      }
      this.camara.set(true);
      setTimeout(() => void this.leer(jsQR));
    } catch (e) {
      const nombre = (e as { name?: string }).name;
      this.error.set(nombre === 'NotAllowedError'
        ? 'El navegador no tiene permiso para usar la cámara.'
        : 'No se pudo abrir la cámara. Compruebe que esté conectada y que otro programa no la esté usando.');
    }
  }

  protected cerrarCamara(): void {
    this.detener();
    this.camara.set(false);
    this.enfocar();
  }

  private async leer(jsQR: typeof import('jsqr').default): Promise<void> {
    const video = this.video()?.nativeElement;
    if (!video || !this.flujo) {
      return;
    }
    video.srcObject = this.flujo;
    await video.play().catch(() => undefined);
    const lienzo = document.createElement('canvas');
    const pincel = lienzo.getContext('2d', { willReadFrequently: true })!;
    const cuadro = () => {
      if (!this.flujo) {
        return;
      }
      if (video.videoWidth) {
        const escala = Math.min(1, ANCHO_CUADRO / video.videoWidth);
        lienzo.width = Math.round(video.videoWidth * escala);
        lienzo.height = Math.round(video.videoHeight * escala);
        pincel.drawImage(video, 0, 0, lienzo.width, lienzo.height);
        const imagen = pincel.getImageData(0, 0, lienzo.width, lienzo.height);
        const texto = jsQR(imagen.data, imagen.width, imagen.height, { inversionAttempts: 'dontInvert' })?.data;
        if (texto) {
          this.cerrarCamara();
          this.leido.emit(texto);
          return;
        }
      }
      this.temporizador = setTimeout(cuadro, ENTRE_CUADROS_MS);
    };
    cuadro();
  }

  private detener(): void {
    clearTimeout(this.temporizador);
    this.flujo?.getTracks().forEach((pista) => pista.stop());
    this.flujo = null;
  }
}
