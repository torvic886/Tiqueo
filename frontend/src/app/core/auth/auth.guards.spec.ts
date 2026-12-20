import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, provideRouter, Router, RouterStateSnapshot, UrlTree } from '@angular/router';

import { UsuarioActual } from '../models/api';
import { authGuard, bienvenidaGuard } from './auth.guards';

const ADMIN: UsuarioActual = { id: 1, usuario: 'admin', nombreCompleto: 'Ana Prueba', rol: 'ADM', debeCambiarPassword: false };

describe('authGuard', () => {
  let http: HttpTestingController;
  let router: Router;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  });

  afterEach(() => http.verify());

  function ejecutar(url: string): Promise<unknown> {
    return TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot) as Promise<unknown>,
    );
  }

  /** Responde peticiones a medida que el guard las hace (son secuenciales). */
  async function responder(url: string, cuerpo: object, status = 200): Promise<void> {
    // match() retira la petición del controlador; por eso se guarda la que se encontró.
    const [peticion] = await vi.waitFor(() => {
      const encontradas = http.match(url);
      expect(encontradas.length).toBe(1);
      return encontradas;
    });
    if (status === 200) {
      peticion.flush(cuerpo);
    } else {
      peticion.flush(cuerpo, { status, statusText: 'Error' });
    }
  }

  it('sin sesión lleva al login recordando la pantalla', async () => {
    const resultado = ejecutar('/historial');
    await responder('/api/auth/yo', { codigo: 'NO_AUTENTICADO' }, 401);
    await responder('/api/auth/estado', { requiereConfiguracionInicial: false });
    expect(router.serializeUrl((await resultado) as UrlTree)).toBe('/login?volver=%2Fhistorial');
  });

  it('sin administrador lleva a la bienvenida', async () => {
    const resultado = ejecutar('/');
    await responder('/api/auth/yo', { codigo: 'NO_AUTENTICADO' }, 401);
    await responder('/api/auth/estado', { requiereConfiguracionInicial: true });
    expect(router.serializeUrl((await resultado) as UrlTree)).toBe('/bienvenida');
  });

  it('con sesión deja pasar', async () => {
    const resultado = ejecutar('/');
    await responder('/api/auth/yo', ADMIN);
    expect(await resultado).toBe(true);
  });

  it('obliga a cambiar la contraseña cuando corresponde', async () => {
    const resultado = ejecutar('/rifas');
    await responder('/api/auth/yo', { ...ADMIN, debeCambiarPassword: true });
    expect(router.serializeUrl((await resultado) as UrlTree)).toBe('/cambiar-password');
  });

  it('la bienvenida no se muestra si ya hay administrador', async () => {
    const resultado = TestBed.runInInjectionContext(() =>
      bienvenidaGuard({} as ActivatedRouteSnapshot, { url: '/bienvenida' } as RouterStateSnapshot) as Promise<unknown>,
    );
    await responder('/api/auth/yo', { codigo: 'NO_AUTENTICADO' }, 401);
    await responder('/api/auth/estado', { requiereConfiguracionInicial: false });
    expect(router.serializeUrl((await resultado) as UrlTree)).toBe('/login');
  });
});
