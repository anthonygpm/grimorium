package io.github.anthonygpm.grimorium.sistema;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SistemaRepository extends JpaRepository<Sistema, UUID> {

    Optional<Sistema> findBySlug(String slug);

    boolean existsBySlug(String slug);
}
