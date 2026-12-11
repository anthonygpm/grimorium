package io.github.anthonygpm.grimorium.mesa;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MesaRepository extends JpaRepository<Mesa, UUID> {

    List<Mesa> findBySistemaSlug(String sistemaSlug);
}
