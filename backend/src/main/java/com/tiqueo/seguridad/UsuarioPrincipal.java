package com.tiqueo.seguridad;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.tiqueo.compartido.PrincipalTiqueo;
import com.tiqueo.seguridad.dominio.Rol;
import com.tiqueo.seguridad.dominio.Usuario;

/** Usuario autenticado guardado en la sesión. No contiene la contraseña. */
public record UsuarioPrincipal(Long usuarioId, String usuario, String nombreCompleto, Rol rol)
        implements UserDetails, PrincipalTiqueo, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    static UsuarioPrincipal de(Usuario usuario) {
        return new UsuarioPrincipal(usuario.getId(), usuario.getUsuario(), usuario.getNombreCompleto(),
            usuario.getRol());
    }

    public static UsuarioPrincipal de(AutenticacionService.DatosUsuario datos) {
        return new UsuarioPrincipal(datos.id(), datos.usuario(), datos.nombreCompleto(), datos.rol());
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + rol.name()));
    }

    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return usuario;
    }
}
