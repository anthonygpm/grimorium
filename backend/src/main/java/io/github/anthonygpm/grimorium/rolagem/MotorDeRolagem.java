package io.github.anthonygpm.grimorium.rolagem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import io.github.anthonygpm.grimorium.erro.RequisicaoInvalidaException;

/**
 * Interpreta expressões de dados (ex.: {@code 1d20+5}, {@code 2d6}, {@code 1d8+1d4-1})
 * e executa as rolagens no servidor com suporte a vantagem e desvantagem.
 */
@Component
public class MotorDeRolagem {

    static final int MAX_DADOS_TOTAL = 100;
    static final int MIN_LADOS = 2;
    static final int MAX_LADOS = 1_000;
    static final int MAX_MODIFICADOR = 10_000;

    private static final Pattern TERMO = Pattern.compile("([+-]?)(?:(\\d*)d(\\d+)|(\\d+))");

    private final GeradorDeDados gerador;

    public MotorDeRolagem(GeradorDeDados gerador) {
        this.gerador = gerador;
    }

    public record ResultadoRolagem(
            String expressaoNormalizada,
            ModoRolagem modo,
            List<GrupoDadosRolados> grupos,
            int modificador,
            int total) {
    }

    private record TermoDado(int sinal, int quantidade, int lados) {
    }

    private record ExpressaoParseada(List<TermoDado> termosDados, int modificador, int totalDados, ModoRolagem modo) {
    }

    public ResultadoRolagem rolarExpressao(String expressaoBruta, ModoRolagem modoInformado) {
        ExpressaoParseada parseada = parsear(expressaoBruta, modoInformado);
        List<GrupoDadosRolados> grupos = new ArrayList<>();
        long somaTotal = parseada.modificador();

        for (TermoDado termo : parseada.termosDados()) {
            if (parseada.modo() != ModoRolagem.NORMAL) {
                int primeiro = gerador.rolarDado(termo.lados());
                int segundo = gerador.rolarDado(termo.lados());
                int escolhido = parseada.modo() == ModoRolagem.VANTAGEM
                        ? Math.max(primeiro, segundo)
                        : Math.min(primeiro, segundo);
                grupos.add(new GrupoDadosRolados(termo.lados(), termo.sinal(), List.of(primeiro, segundo), List.of(escolhido)));
                somaTotal += (long) termo.sinal() * escolhido;
            } else {
                List<Integer> valores = new ArrayList<>(termo.quantidade());
                for (int i = 0; i < termo.quantidade(); i++) {
                    int valor = gerador.rolarDado(termo.lados());
                    valores.add(valor);
                    somaTotal += (long) termo.sinal() * valor;
                }
                grupos.add(new GrupoDadosRolados(termo.lados(), termo.sinal(), List.copyOf(valores), List.copyOf(valores)));
            }
        }

        return new ResultadoRolagem(
                formatarExpressao(parseada.termosDados(), parseada.modificador()),
                parseada.modo(),
                List.copyOf(grupos),
                parseada.modificador(),
                Math.toIntExact(somaTotal));
    }

    public ResultadoRolagem registrarValoresManuais(String expressaoBruta,
                                                    ModoRolagem modoInformado,
                                                    List<Integer> valoresInformados) {
        ExpressaoParseada parseada = parsear(expressaoBruta, modoInformado);
        if (valoresInformados == null || valoresInformados.isEmpty()) {
            throw new RequisicaoInvalidaException("valoresDados", "Informe os valores obtidos nos dados.");
        }

        int esperado = parseada.modo() != ModoRolagem.NORMAL ? 2 : parseada.totalDados();
        if (valoresInformados.size() != esperado) {
            throw new RequisicaoInvalidaException("valoresDados",
                    "São necessários exatamente " + esperado + " valores para esta rolagem.");
        }

        List<GrupoDadosRolados> grupos = new ArrayList<>();
        long somaTotal = parseada.modificador();
        int idx = 0;

        for (TermoDado termo : parseada.termosDados()) {
            if (parseada.modo() != ModoRolagem.NORMAL) {
                int primeiro = validarValorDado(valoresInformados.get(idx++), termo.lados());
                int segundo = validarValorDado(valoresInformados.get(idx++), termo.lados());
                int escolhido = parseada.modo() == ModoRolagem.VANTAGEM
                        ? Math.max(primeiro, segundo)
                        : Math.min(primeiro, segundo);
                grupos.add(new GrupoDadosRolados(termo.lados(), termo.sinal(), List.of(primeiro, segundo), List.of(escolhido)));
                somaTotal += (long) termo.sinal() * escolhido;
            } else {
                List<Integer> valores = new ArrayList<>(termo.quantidade());
                for (int i = 0; i < termo.quantidade(); i++) {
                    int valor = validarValorDado(valoresInformados.get(idx++), termo.lados());
                    valores.add(valor);
                    somaTotal += (long) termo.sinal() * valor;
                }
                grupos.add(new GrupoDadosRolados(termo.lados(), termo.sinal(), List.copyOf(valores), List.copyOf(valores)));
            }
        }

        return new ResultadoRolagem(
                formatarExpressao(parseada.termosDados(), parseada.modificador()),
                parseada.modo(),
                List.copyOf(grupos),
                parseada.modificador(),
                Math.toIntExact(somaTotal));
    }

    /** Rola o dado de pavor junto de um teste já rolado e aplica a anulação. */
    public ResultadoRolagem rolarComPavor(ResultadoRolagem teste, int ladosDoPavor) {
        return aplicarPavor(teste, ladosDoPavor, gerador.rolarDado(ladosDoPavor));
    }

    /**
     * Dado de pavor (ex.: Ordem Paranormal 2): não soma; anula os dados do teste com resultado
     * menor que o dele. Se anular todos, o teste vale 0 (falha crítica).
     */
    public ResultadoRolagem aplicarPavor(ResultadoRolagem teste, int ladosDoPavor, int valorDoPavor) {
        int valor = validarValorDado(valorDoPavor, ladosDoPavor);
        List<GrupoDadosRolados> grupos = new ArrayList<>();
        long soma = teste.modificador();
        boolean sobrouAlgum = false;
        for (GrupoDadosRolados grupo : teste.grupos()) {
            List<Integer> mantidos = grupo.escolhidos().stream().filter(v -> v >= valor).toList();
            sobrouAlgum |= !mantidos.isEmpty();
            for (int v : mantidos) {
                soma += (long) grupo.sinal() * v;
            }
            grupos.add(new GrupoDadosRolados(grupo.lados(), grupo.sinal(), grupo.valores(), mantidos, false));
        }
        grupos.add(new GrupoDadosRolados(ladosDoPavor, 0, List.of(valor), List.of(), true));
        return new ResultadoRolagem(teste.expressaoNormalizada(), teste.modo(), List.copyOf(grupos),
                teste.modificador(), sobrouAlgum ? Math.toIntExact(soma) : 0);
    }

    /** Rola o dado de pavor como dado bônus (Abraçar o Pavor): soma ao teste em vez de anular. */
    public ResultadoRolagem rolarPavorComoBonus(ResultadoRolagem teste, int ladosDoPavor) {
        return aplicarPavorComoBonus(teste, ladosDoPavor, gerador.rolarDado(ladosDoPavor));
    }

    /** Dado de pavor convertido em dado bônus: soma ao total e não anula nada. */
    public ResultadoRolagem aplicarPavorComoBonus(ResultadoRolagem teste, int ladosDoPavor, int valorDoPavor) {
        int valor = validarValorDado(valorDoPavor, ladosDoPavor);
        List<GrupoDadosRolados> grupos = new ArrayList<>(teste.grupos());
        grupos.add(new GrupoDadosRolados(ladosDoPavor, 1, List.of(valor), List.of(valor), true));
        return new ResultadoRolagem(teste.expressaoNormalizada(), teste.modo(), List.copyOf(grupos),
                teste.modificador(), Math.toIntExact((long) teste.total() + valor));
    }

    public ResultadoRolagem rolarD20ComModificador(int modificador, ModoRolagem modoInformado) {
        return rolarExpressao(expressaoD20(modificador), modoInformado);
    }

    public ResultadoRolagem registrarD20Manual(int modificador,
                                                 ModoRolagem modoInformado,
                                                 List<Integer> valoresInformados) {
        return registrarValoresManuais(expressaoD20(modificador), modoInformado, valoresInformados);
    }

    private static String expressaoD20(int modificador) {
        if (Math.abs(modificador) > MAX_MODIFICADOR) {
            throw new RequisicaoInvalidaException("bonusExtra",
                    "Modificador total deve ficar entre -" + MAX_MODIFICADOR + " e +" + MAX_MODIFICADOR + ".");
        }
        return modificador == 0
                ? "1d20"
                : modificador > 0 ? "1d20+" + modificador : "1d20" + modificador;
    }

    private static int validarValorDado(Integer valor, int lados) {
        if (valor == null || valor < 1 || valor > lados) {
            throw new RequisicaoInvalidaException("valoresDados",
                    "Valor " + valor + " fora do intervalo do d" + lados + " (1 a " + lados + ").");
        }
        return valor;
    }

    private ExpressaoParseada parsear(String expressaoBruta, ModoRolagem modoInformado) {
        ModoRolagem modo = modoInformado == null ? ModoRolagem.NORMAL : modoInformado;
        if (expressaoBruta == null || expressaoBruta.isBlank()) {
            throw new RequisicaoInvalidaException("expressao", "Informe uma expressão de dados (ex.: 1d20+5).");
        }

        String limpa = expressaoBruta.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        if (limpa.isEmpty() || limpa.length() > 64) {
            throw new RequisicaoInvalidaException("expressao", "Expressão de dados inválida.");
        }

        List<TermoDado> termosDados = new ArrayList<>();
        long somaModificador = 0;
        int totalDados = 0;
        int cursor = 0;

        Matcher matcher = TERMO.matcher(limpa);
        while (cursor < limpa.length()) {
            if (!matcher.find(cursor) || matcher.start() != cursor) {
                throw new RequisicaoInvalidaException("expressao",
                        "Expressão inválida: use formatos como 1d20+5, 2d6 ou 1d8+1d4-1.");
            }
            String sinalTexto = matcher.group(1);
            if (cursor > 0 && sinalTexto.isEmpty()) {
                throw new RequisicaoInvalidaException("expressao", "Faltou o operador + ou - entre os termos.");
            }
            int sinal = "-".equals(sinalTexto) ? -1 : 1;

            if (matcher.group(3) != null) {
                int quantidade = matcher.group(2).isEmpty() ? 1 : parseIntSeguro(matcher.group(2), "expressao");
                int lados = parseIntSeguro(matcher.group(3), "expressao");
                if (quantidade < 1 || quantidade > MAX_DADOS_TOTAL) {
                    throw new RequisicaoInvalidaException("expressao",
                            "Quantidade de dados deve ficar entre 1 e " + MAX_DADOS_TOTAL + ".");
                }
                if (lados < MIN_LADOS || lados > MAX_LADOS) {
                    throw new RequisicaoInvalidaException("expressao",
                            "Número de faces deve ficar entre " + MIN_LADOS + " e " + MAX_LADOS + ".");
                }
                totalDados += quantidade;
                if (totalDados > MAX_DADOS_TOTAL) {
                    throw new RequisicaoInvalidaException("expressao",
                            "Uma rolagem pode ter no máximo " + MAX_DADOS_TOTAL + " dados.");
                }
                termosDados.add(new TermoDado(sinal, quantidade, lados));
            } else {
                int constante = parseIntSeguro(matcher.group(4), "expressao");
                if (constante > MAX_MODIFICADOR) {
                    throw new RequisicaoInvalidaException("expressao",
                            "Modificador deve ficar entre -" + MAX_MODIFICADOR + " e +" + MAX_MODIFICADOR + ".");
                }
                somaModificador += (long) sinal * constante;
            }
            cursor = matcher.end();
        }

        if (termosDados.isEmpty()) {
            throw new RequisicaoInvalidaException("expressao", "A expressão precisa conter pelo menos um dado (ex.: 1d20).");
        }
        if (Math.abs(somaModificador) > MAX_MODIFICADOR) {
            throw new RequisicaoInvalidaException("expressao",
                    "Modificador total deve ficar entre -" + MAX_MODIFICADOR + " e +" + MAX_MODIFICADOR + ".");
        }

        if (modo != ModoRolagem.NORMAL) {
            if (termosDados.size() != 1 || termosDados.getFirst().quantidade() != 1 || termosDados.getFirst().sinal() < 0) {
                throw new RequisicaoInvalidaException("modo",
                        "Vantagem e desvantagem exigem uma rolagem de um único dado positivo (ex.: 1d20+5).");
            }
        }

        return new ExpressaoParseada(termosDados, (int) somaModificador, totalDados, modo);
    }

    private static int parseIntSeguro(String texto, String campo) {
        try {
            return Integer.parseInt(texto);
        } catch (NumberFormatException e) {
            throw new RequisicaoInvalidaException(campo, "Valor numérico muito grande na expressão.");
        }
    }

    private static String formatarExpressao(List<TermoDado> termos, int modificador) {
        var sb = new StringBuilder();
        for (int i = 0; i < termos.size(); i++) {
            TermoDado t = termos.get(i);
            if (i == 0) {
                if (t.sinal() < 0) {
                    sb.append('-');
                }
            } else {
                sb.append(t.sinal() < 0 ? '-' : '+');
            }
            sb.append(t.quantidade()).append('d').append(t.lados());
        }
        if (modificador > 0) {
            sb.append('+').append(modificador);
        } else if (modificador < 0) {
            sb.append(modificador);
        }
        return sb.toString();
    }
}
