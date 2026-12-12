package io.github.anthonygpm.grimorium.ficha;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FotoFichaRepository extends JpaRepository<FotoFicha, UUID> {
}
