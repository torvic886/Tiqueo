import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { providePrimeNG } from 'primeng/config';

import { BienvenidaPage } from './bienvenida.page';

describe('BienvenidaPage', () => {
  it('después de crear el administrador abre la configuración de la boleta', async () => {
    TestBed.configureTestingModule({
      imports: [BienvenidaPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), providePrimeNG({ theme: 'none' })],
    });
    const fixture = TestBed.createComponent(BienvenidaPage);
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    await fixture.whenStable();
    const raiz = fixture.nativeElement as HTMLElement;
    for (const [id, valor] of [['nombre', 'Ana'], ['usuario', 'admin'], ['password', 'clave-segura-1'], ['confirmacion', 'clave-segura-1']]) {
      const campo = raiz.querySelector<HTMLInputElement>(`#${id}`)!;
      campo.value = valor;
      campo.dispatchEvent(new Event('input'));
    }
    raiz.querySelector('form')!.dispatchEvent(new Event('submit'));
    TestBed.inject(HttpTestingController).expectOne('/api/auth/configuracion-inicial')
      .flush({ id: 1, usuario: 'admin', nombreCompleto: 'Ana', rol: 'ADM', debeCambiarPassword: false });
    await fixture.whenStable();
    expect(navegar).toHaveBeenCalledWith(['/configuracion/boleta'], { queryParams: { inicio: 1 } });
  });
});
