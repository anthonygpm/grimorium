package io.github.anthonygpm.grimorium.historico;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistroAlteracaoFichaRepository extends JpaRepository<RegistroAlteracaoFicha, UUID> {

    List<RegistroAlteracaoFicha> findByMesaIdAndFichaIdOrderByOcorridoEmDesc(UUID mesaId, UUID fichaId, Pageable pageable);
}
