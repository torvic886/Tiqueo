import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import { GeneralPage } from './general.page';

describe('Configuración general', () => {
  it('guarda el umbral de confirmación y rechaza cero', async () => {
    TestBed.configureTestingModule({
      imports: [GeneralPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), MessageService],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(GeneralPage);
    fixture.detectChanges();
    http.expectOne('/api/configuracion').flush({ nombreVisible: 'Tiqueo', mensajeAgradecimiento: '', confirmarCantidadMayorA: 20, logoActualizadoEn: null });
    await new Promise((r) => setTimeout(r));
    fixture.detectChanges();
    const pagina = fixture.nativeElement as HTMLElement;
    const campo = pagina.querySelector<HTMLInputElement>('#g-confirmar')!;
    const enviar = (valor: string) => {
      campo.value = valor;
      campo.dispatchEvent(new Event('input'));
      pagina.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
    };
    expect(campo.value).toBe('20');

    enviar('0');
    http.expectNone('/api/configuracion');
    enviar('35');
    expect(http.expectOne('/api/configuracion').request.body).toEqual({ confirmarCantidadMayorA: 35 });
  });
});
