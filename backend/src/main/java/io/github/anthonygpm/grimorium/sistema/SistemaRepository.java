package io.github.anthonygpm.grimorium.sistema;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface SistemaRepository extends JpaRepository<Sistema, UUID> {

    Optional<Sistema> findBySlug(String slug);

    boolean existsBySlug(String slug);

    /** Trava o sistema até o fim da transação: duas atualizações ao mesmo tempo não se atropelam. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sistema s where s.slug = :slug")
    Optional<Sistema> buscarParaAlterar(String slug);
}
