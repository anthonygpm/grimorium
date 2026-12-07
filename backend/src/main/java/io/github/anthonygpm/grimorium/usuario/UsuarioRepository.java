package io.github.anthonygpm.grimorium.usuario;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {

    Optional<Usuario> findByEmailIgnoreCase(String email);

    Optional<Usuario> findByDiscordId(String discordId);

    boolean existsByEmailIgnoreCase(String email);
}
