package com.tiqueo.compartido;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.util.EnumSet;
import java.util.List;

/** Archivos con claves: en Windows solo los puede leer la cuenta que ejecuta Tiqueo. */
public final class ArchivoPrivado {

    private ArchivoPrivado() {
    }

    /** Crea un archivo vacío ya protegido: su contenido nunca queda a la vista de otras cuentas. */
    public static void crear(Path archivo) throws IOException {
        Files.createDirectories(archivo.getParent());
        Files.deleteIfExists(archivo);
        Files.createFile(archivo);
        AclFileAttributeView permisos = Files.getFileAttributeView(archivo, AclFileAttributeView.class);
        if (permisos != null) {
            permisos.setAcl(List.of(AclEntry.newBuilder().setType(AclEntryType.ALLOW)
                .setPrincipal(permisos.getOwner()).setPermissions(EnumSet.allOf(AclEntryPermission.class)).build()));
        }
    }
}
