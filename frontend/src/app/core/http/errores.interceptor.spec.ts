import { HttpClient, HttpContext, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { MessageService } from 'primeng/api';

import { SIN_REDIRECCION_401 } from './contexto';
import { erroresInterceptor } from './errores.interceptor';

describe('erroresInterceptor', () => {
  let http: HttpClient;
  let control: HttpTestingController;
  let router: Router;
  let avisos: MessageService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([erroresInterceptor])),
        provideHttpClientTesting(),
        MessageService,
      ],
    });
    http = TestBed.inject(HttpClient);
    control = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    avisos = TestBed.inject(MessageService);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    vi.spyOn(avisos, 'add');
  });

  afterEach(() => control.verify());

  it('un 401 lleva al login y avisa que la sesión venció', () => {
    http.get('/api/rifas').subscribe({ error: () => undefined });
    control.expectOne('/api/rifas').flush({ codigo: 'NO_AUTENTICADO' }, { status: 401, statusText: 'Unauthorized' });
    expect(router.navigate).toHaveBeenCalledWith(['/login'], expect.anything());
    expect(avisos.add).toHaveBeenCalledWith(expect.objectContaining({ summary: 'Sesión vencida' }));
  });

  it('respeta los 401 que maneja la pantalla', () => {
    http.post('/api/auth/login', {}, { context: new HttpContext().set(SIN_REDIRECCION_401, true) })
      .subscribe({ error: () => undefined });
    control.expectOne('/api/auth/login').flush({ codigo: 'CREDENCIALES_INVALIDAS' }, { status: 401, statusText: 'Unauthorized' });
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('un 500 muestra el mensaje con la referencia', () => {
    http.get('/api/x').subscribe({ error: () => undefined });
    control.expectOne('/api/x').flush(
      { codigo: 'ERROR_INESPERADO', detail: 'Error inesperado (ref. ab12cd34).' },
      { status: 500, statusText: 'Error' },
    );
    expect(avisos.add).toHaveBeenCalledWith(expect.objectContaining({ detail: 'Error inesperado (ref. ab12cd34).' }));
  });

  it('los errores de validación (400) los maneja cada pantalla', () => {
    http.post('/api/x', {}).subscribe({ error: () => undefined });
    control.expectOne('/api/x').flush({ codigo: 'VALIDACION', detail: 'Revise' }, { status: 400, statusText: 'Bad Request' });
    expect(avisos.add).not.toHaveBeenCalled();
  });
});
