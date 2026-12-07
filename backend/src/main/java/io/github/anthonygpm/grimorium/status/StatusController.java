package io.github.anthonygpm.grimorium.status;

import java.time.Instant;

import javax.sql.DataSource;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint simples para o front confirmar que a API e o banco estão no ar.
 */
@RestController
@RequestMapping("/api/status")
public class StatusController {

    private final DataSource dataSource;

    public StatusController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping
    public StatusResponse status() {
        return new StatusResponse("grimorium", bancoDisponivel(), Instant.now());
    }

    private boolean bancoDisponivel() {
        try (var conexao = dataSource.getConnection()) {
            return conexao.isValid(2);
        } catch (Exception e) {
            return false;
        }
    }

    public record StatusResponse(String aplicacao, boolean bancoDisponivel, Instant horario) {
    }
}
