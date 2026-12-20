import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { providePrimeNG } from 'primeng/config';

import { LoginPage } from './login.page';

describe('LoginPage', () => {
  let fixture: ComponentFixture<LoginPage>;
  let http: HttpTestingController;
  let router: Router;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [LoginPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), providePrimeNG({ theme: 'none' })],
    });
    fixture = TestBed.createComponent(LoginPage);
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  function escribir(usuario: string, password: string): void {
    const raiz: HTMLElement = fixture.nativeElement;
    const entradaUsuario = raiz.querySelector<HTMLInputElement>('#usuario')!;
    const entradaPassword = raiz.querySelector<HTMLInputElement>('#password')!;
    entradaUsuario.value = usuario;
    entradaUsuario.dispatchEvent(new Event('input'));
    entradaPassword.value = password;
    entradaPassword.dispatchEvent(new Event('input'));
  }

  function enviar(): void {
    (fixture.nativeElement as HTMLElement).querySelector('form')!.dispatchEvent(new Event('submit'));
  }

  it('no envía el formulario vacío', () => {
    enviar();
    http.expectNone('/api/auth/login');
  });

  it('entra y vuelve a la pantalla pedida', async () => {
    fixture.componentRef.setInput('volver', '/historial');
    escribir('admin', 'clave-segura-1');
    enviar();
    http.expectOne('/api/auth/login').flush({ id: 1, usuario: 'admin', nombreCompleto: 'Ana', rol: 'ADM', debeCambiarPassword: false });
    await fixture.whenStable();
    expect(router.navigateByUrl).toHaveBeenCalledWith('/historial');
  });

  it('no acepta destinos externos en ?volver=', async () => {
    fixture.componentRef.setInput('volver', '//sitio-malicioso.example');
    escribir('admin', 'clave-segura-1');
    enviar();
    http.expectOne('/api/auth/login').flush({ id: 1, usuario: 'admin', nombreCompleto: 'Ana', rol: 'ADM', debeCambiarPassword: false });
    await fixture.whenStable();
    expect(router.navigateByUrl).toHaveBeenCalledWith('/');
  });

  it('muestra los intentos restantes cuando quedan pocos', async () => {
    escribir('admin', 'equivocada');
    enviar();
    http.expectOne('/api/auth/login').flush(
      { codigo: 'CREDENCIALES_INVALIDAS', detail: 'Usuario o contraseña incorrectos.', intentosRestantes: 2 },
      { status: 401, statusText: 'Unauthorized' },
    );
    await fixture.whenStable();
    const error = (fixture.nativeElement as HTMLElement).querySelector('[data-testid="error-login"]');
    expect(error?.textContent).toContain('Le quedan 2 intentos antes del bloqueo.');
  });

  it('muestra el bloqueo con los minutos restantes', async () => {
    escribir('admin', 'equivocada');
    enviar();
    http.expectOne('/api/auth/login').flush(
      { codigo: 'USUARIO_BLOQUEADO', detail: 'Usuario bloqueado por 5 minutos.', minutosRestantes: 5 },
      { status: 401, statusText: 'Unauthorized' },
    );
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Usuario bloqueado por 5 minutos.');
  });
});
