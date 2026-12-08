package io.github.anthonygpm.grimorium.estado;

/** Pedido inválido para o estado da ficha (ex.: recurso desconhecido ou gasto acima do máximo). */
public class EstadoInvalidoException extends RuntimeException {

    public EstadoInvalidoException(String mensagem) {
        super(mensagem);
    }
}
