package io.github.anthonygpm.grimorium.erro;

import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.anthonygpm.grimorium.estado.EstadoInvalidoException;
import io.github.anthonygpm.grimorium.ficha.ErroDeCalculoException;
import io.github.anthonygpm.grimorium.ficha.ValorBaseInvalidoException;
import io.github.anthonygpm.grimorium.importacao.AtualizacaoPrecisaDeConfirmacaoException;
import io.github.anthonygpm.grimorium.sistema.DefinicaoInvalidaException;

/**
 * Converte exceções em respostas no formato padrão ProblemDetail (RFC 9457),
 * sempre com uma mensagem em português que o front pode mostrar direto.
 */
@RestControllerAdvice
public class TratadorDeErros {

    @ExceptionHandler(ConflitoException.class)
    ProblemDetail conflito(ConflitoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    ProblemDetail naoEncontrado(RecursoNaoEncontradoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(AcessoNegadoException.class)
    ProblemDetail acessoNegado(AcessoNegadoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(RequisicaoInvalidaException.class)
    ProblemDetail requisicaoInvalida(RequisicaoInvalidaException e) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        problema.setProperty("campos", e.campos());
        return problema;
    }

    @ExceptionHandler(EstadoInvalidoException.class)
    ProblemDetail estadoInvalido(EstadoInvalidoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(ValorBaseInvalidoException.class)
    ProblemDetail valorBaseInvalido(ValorBaseInvalidoException e) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        problema.setProperty("campos", Map.of(e.chave(), e.getMessage()));
        return problema;
    }

    @ExceptionHandler(ErroDeCalculoException.class)
    ProblemDetail erroDeCalculo(ErroDeCalculoException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(DefinicaoInvalidaException.class)
    ProblemDetail definicaoInvalida(DefinicaoInvalidaException e) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "A definição do sistema tem problemas.");
        problema.setProperty("erros", e.erros());
        return problema;
    }

    @ExceptionHandler(AtualizacaoPrecisaDeConfirmacaoException.class)
    ProblemDetail atualizacaoPrecisaDeConfirmacao(AtualizacaoPrecisaDeConfirmacaoException e) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problema.setProperty("impactos", e.impactos());
        return problema;
    }

    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail credenciaisInvalidas(AuthenticationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "E-mail ou senha incorretos.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail dadosInvalidos(MethodArgumentNotValidException e) {
        Map<String, String> campos = e.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        erro -> erro.getField(),
                        erro -> erro.getDefaultMessage() == null ? "inválido" : erro.getDefaultMessage(),
                        (primeiro, segundo) -> primeiro));
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Dados inválidos.");
        problema.setProperty("campos", campos);
        return problema;
    }
}
