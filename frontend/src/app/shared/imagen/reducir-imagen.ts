/**
 * Reduce una foto antes de enviarla: las del celular pesan varios MB y a veces vienen giradas. El navegador la
 * endereza al abrirla. El servidor vuelve a comprobarla.
 */
export async function reducirImagen(archivo: Blob, lado: number): Promise<Blob> {
  const imagen = await createImageBitmap(archivo);
  try {
    const escala = Math.min(1, lado / Math.max(imagen.width, imagen.height));
    const lienzo = document.createElement('canvas');
    lienzo.width = Math.max(1, Math.round(imagen.width * escala));
    lienzo.height = Math.max(1, Math.round(imagen.height * escala));
    const contexto = lienzo.getContext('2d')!;
    contexto.fillStyle = '#fff'; // El JPG no tiene transparencia.
    contexto.fillRect(0, 0, lienzo.width, lienzo.height);
    contexto.imageSmoothingQuality = 'high';
    contexto.drawImage(imagen, 0, 0, lienzo.width, lienzo.height);
    return await new Promise<Blob>((listo, error) =>
      lienzo.toBlob((b) => (b ? listo(b) : error(new Error('No se pudo convertir la imagen'))), 'image/jpeg', 0.85));
  } finally {
    imagen.close();
  }
}
