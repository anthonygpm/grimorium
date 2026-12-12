package io.github.anthonygpm.grimorium.mesa;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MesaRepository extends JpaRepository<Mesa, UUID> {

    List<Mesa> findBySistemaSlug(String sistemaSlug);

    /**
     * Apaga a mesa direto no banco. Participações, convites, fichas, fotos, estados,
     * rolagens, encontros e histórico saem pelo ON DELETE CASCADE das chaves estrangeiras.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Mesa m WHERE m.id = :mesaId")
    int apagar(UUID mesaId);
}
