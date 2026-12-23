-- Tiqueo · V9 · Imagen y orden de los premios (RF-RIF-02)
-- La imagen es opcional y solo se ve en pantalla: no se imprime en la boleta. El servicio limita su tamaño.
ALTER TABLE premios ADD COLUMN imagen bytea;

-- Aplazable para poder intercambiar posiciones con una sola instrucción; se sigue comprobando al terminarla.
ALTER TABLE premios DROP CONSTRAINT uq_premios_orden;
ALTER TABLE premios ADD CONSTRAINT uq_premios_orden UNIQUE (rifa_id, orden) DEFERRABLE INITIALLY IMMEDIATE;
