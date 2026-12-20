-- V3 · La contraseña temporal vence en minutos y sirve para un solo ingreso (D-42).
-- NULL cuando el usuario no tiene contraseña temporal. Al usarla para entrar se fija en el momento del ingreso,
-- así no sirve para un segundo ingreso aunque no haya vencido.
ALTER TABLE usuarios ADD COLUMN password_temporal_vence_en timestamptz;

-- Las contraseñas temporales que ya existían se consideran vencidas: el administrador las restablece.
UPDATE usuarios SET password_temporal_vence_en = now() WHERE debe_cambiar_password;

ALTER TABLE usuarios ADD CONSTRAINT ck_usuarios_password_temporal
    CHECK (password_temporal_vence_en IS NULL OR debe_cambiar_password);
