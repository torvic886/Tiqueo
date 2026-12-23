export interface EventoAuditoria {
  id: number;
  ocurridoEn: string;
  usuario: string | null;
  accion: string;
  entidad: string;
  entidadId: number | null;
  referencia: string | null;
  detalle: Record<string, unknown>;
}

export interface PaginaAuditoria {
  elementos: EventoAuditoria[];
  totalElementos: number;
  pagina: number;
  tamano: number;
}

export const ENTIDADES = [
  { valor: 'BOLETA', etiqueta: 'Boletas' },
  { valor: 'ENTREGA', etiqueta: 'Entregas' },
  { valor: 'TRABAJO', etiqueta: 'Impresión' },
  { valor: 'CLIENTE', etiqueta: 'Clientes' },
  { valor: 'IMPORTACION', etiqueta: 'Importaciones' },
  { valor: 'RIFA', etiqueta: 'Rifas' },
  { valor: 'PREMIO', etiqueta: 'Premios' },
  { valor: 'USUARIO', etiqueta: 'Usuarios y accesos' },
  { valor: 'CONFIGURACION', etiqueta: 'Configuración' },
  { valor: 'RESPALDO', etiqueta: 'Respaldos' },
];

const ACCIONES: Record<string, string> = {
  BOLETA_ANULADA: 'Boleta anulada',
  BOLETA_REIMPRESA: 'Boleta reimpresa',
  IMPRESION_REINTENTADA: 'Impresión reintentada',
  IMPRESION_CONFIRMADA: 'Boleta fallida confirmada como impresa',
  COLA_VACIADA: 'Cola de impresión vaciada',
  PRUEBA_IMPRESORA: 'Prueba de impresora',
  IMPRESORA_ELEGIDA: 'Impresora elegida',
  TOKEN_AGENTE_RENOVADO: 'Clave del agente de impresión renovada',
  BOLETA_VERIFICADA: 'Boleta verificada',
  SORTEO_BOLETA_DEVUELTA: 'Sorteo: boleta devuelta a la urna',
  SORTEO_BOLETA_RECHAZADA: 'Sorteo: boleta rechazada',
  GANADOR_REGISTRADO: 'Ganador registrado',
  RIFA_SORTEADA: 'Rifa sorteada',
  ENTREGA_CREADA: 'Boletas entregadas',
  CLIENTE_CREADO: 'Cliente registrado',
  CLIENTE_EDITADO: 'Cliente editado',
  CLIENTES_IMPORTADOS: 'Clientes importados desde Excel',
  CLIENTE_ACTIVADO: 'Cliente activado',
  CLIENTE_DESACTIVADO: 'Cliente desactivado',
  CLIENTE_AUTORIZA_DATOS: 'Autorización de datos registrada',
  RIFA_CREADA: 'Rifa creada',
  RIFA_EDITADA: 'Rifa editada',
  RIFA_ACTIVADA: 'Rifa activada',
  RIFA_CERRADA: 'Rifa cerrada',
  RIFA_REABIERTA: 'Rifa reabierta',
  RIFA_CANCELADA: 'Rifa cancelada',
  PREMIO_CREADO: 'Premio agregado',
  PREMIO_EDITADO: 'Premio editado',
  PREMIO_RETIRADO: 'Premio retirado',
  PREMIO_IMAGEN_CAMBIADA: 'Imagen del premio cambiada',
  PREMIO_IMAGEN_RETIRADA: 'Imagen del premio retirada',
  PREMIOS_ORDENADOS: 'Orden de los premios cambiado',
  USUARIO_CREADO: 'Usuario creado',
  USUARIO_EDITADO: 'Usuario editado',
  USUARIO_BLOQUEADO: 'Usuario bloqueado por intentos',
  PASSWORD_CAMBIADA: 'Contraseña cambiada',
  PASSWORD_RESTABLECIDA: 'Contraseña restablecida',
  CAMBIO_PASSWORD_FALLIDO: 'Cambio de contraseña fallido',
  LOGIN_OK: 'Inicio de sesión',
  LOGIN_FALLIDO: 'Inicio de sesión fallido',
  LOGOUT: 'Cierre de sesión',
  PANTALLA_DESBLOQUEADA: 'Pantalla desbloqueada',
  DESBLOQUEO_FALLIDO: 'Desbloqueo fallido',
  CONFIGURACION_EDITADA: 'Configuración cambiada',
  LOGO_CAMBIADO: 'Logo cambiado',
  LOGO_RETIRADO: 'Logo retirado',
  ACCESO_RED_ACTIVADO: 'Acceso desde otros dispositivos activado',
  ACCESO_RED_DESACTIVADO: 'Acceso desde otros dispositivos desactivado',
  RESPALDO_CREADO: 'Respaldo hecho',
  RESPALDO_FALLIDO: 'Respaldo fallido',
  RESPALDO_COPIADO: 'Respaldo copiado a USB',
  RESPALDO_RESTAURADO: 'Respaldo restaurado',
};

/** Códigos que guarda el servidor, en palabras. */
const VALORES: Record<string, string> = {
  BORRADOR: 'borrador',
  ACTIVA: 'activa',
  CERRADA: 'cerrada',
  SORTEADA: 'sorteada',
  CANCELADA: 'cancelada',
  VALIDA: 'válida',
  NO_ES_TIQUEO: 'código ajeno a Tiqueo',
  FIRMA_INVALIDA: 'firma inválida',
  NO_EXISTE: 'no existe',
  OTRA_RIFA: 'es de otra rifa',
  ANULADA: 'anulada',
  COPIA_SUPERADA: 'copia superada',
  OTRO_PREMIO: 'premio distinto',
};

const CAMPOS: Record<string, string> = {
  numero: 'Número',
  cantidad: 'Cantidad',
  desde: 'Desde',
  hasta: 'Hasta',
  hacia: 'Hacia',
  motivo: 'Motivo',
  nombre: 'Nombre',
  campos: 'Campos',
  cedulaAnterior: 'Cédula anterior',
  cedulaNueva: 'Cédula nueva',
  autorizaDatos: 'Autoriza datos',
  usuario: 'Usuario',
  rol: 'Rol',
  activo: 'Activo',
  minutos: 'Minutos',
  premio: 'Premio',
  conQr: 'Con QR',
  desdeExcel: 'Desde Excel',
  creados: 'Creados',
  actualizados: 'Actualizados',
  omitidos: 'Omitidos',
  conError: 'Con error',
  nombres: 'Nombres',
  apellidos: 'Apellidos',
  telefono: 'Teléfono',
  resultado: 'Resultado',
  fechaSorteo: 'Fecha del sorteo',
  descripcion: 'Descripción',
  autorizacion: 'Autorización',
  nombreVisible: 'Nombre visible',
  mensajeAgradecimiento: 'Mensaje de agradecimiento',
  confirmarCantidadMayorA: 'Confirmar si son más de',
  carpeta: 'Carpeta',
  hora: 'Hora',
  archivo: 'Archivo',
  destino: 'Destino',
  previo: 'Datos anteriores en',
};

/** Una acción nueva sin traducir se muestra legible: "ALGO_NUEVO" → "Algo nuevo". */
export function etiquetaAccion(accion: string): string {
  const texto = accion.replaceAll('_', ' ').toLowerCase();
  return ACCIONES[accion] ?? texto.charAt(0).toUpperCase() + texto.slice(1);
}

/** Detalle en una línea; en las ediciones, "Campo: antes → después". Omite los identificadores internos. */
export function resumirDetalle(detalle: Record<string, unknown>): string {
  const antes = detalle['antes'] as Record<string, unknown> | undefined;
  const despues = detalle['despues'] as Record<string, unknown> | undefined;
  if (antes && despues) {
    return Object.keys(despues).map((c) => `${CAMPOS[c] ?? c}: ${valor(antes[c])} → ${valor(despues[c])}`).join(' · ');
  }
  return Object.entries(detalle)
    .filter(([campo]) => !campo.endsWith('Id'))
    .map(([campo, v]) => `${CAMPOS[campo] ?? campo}: ${valor(v)}`)
    .join(' · ');
}

function valor(v: unknown): string {
  if (v === null || v === undefined || v === '') {
    return '—';
  }
  if (typeof v === 'boolean') {
    return v ? 'sí' : 'no';
  }
  if (Array.isArray(v)) {
    return v.map((x) => CAMPOS[String(x)]?.toLowerCase() ?? String(x)).join(', ');
  }
  return typeof v === 'object' ? JSON.stringify(v) : VALORES[String(v)] ?? String(v);
}
