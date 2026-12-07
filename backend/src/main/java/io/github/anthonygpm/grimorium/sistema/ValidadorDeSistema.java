package io.github.anthonygpm.grimorium.sistema;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Campo;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Derivado;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Grupo;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Recurso;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.TipoCampo;

/**
 * Validação estrutural de uma definição de sistema. Devolve TODOS os problemas
 * encontrados, cada um com o caminho no JSON.
 *
 * <p>Fora do escopo daqui (issue #6, avaliador): calcular as fórmulas, checar a sintaxe
 * completa delas e detectar dependências circulares. Aqui só se garante que toda
 * variável e função citada numa fórmula existe.
 */
@Component
public class ValidadorDeSistema {

    static final Pattern PADRAO_ID = Pattern.compile("[a-z0-9][a-z0-9-]{1,39}");
    static final Pattern PADRAO_CHAVE = Pattern.compile("[a-z][a-z0-9_]{0,49}");
    static final Pattern PADRAO_VERSAO = Pattern.compile("\\d+\\.\\d+\\.\\d+");

    /** Funções aceitas nas fórmulas (as mesmas que o avaliador da #6 vai suportar). */
    static final Set<String> FUNCOES = Set.of("floor", "ceil", "round", "min", "max", "abs", "if");

    private static final Pattern IDENTIFICADOR = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Set<String> LITERAIS = Set.of("true", "false");

    public List<ErroDeDefinicao> validar(DefinicaoSistema definicao) {
        var erros = new Erros();

        validarCabecalho(definicao, erros);

        Set<String> grupos = validarGrupos(definicao.grupos(), erros);
        Set<String> chaves = new HashSet<>();
        validarCampos(definicao.campos(), grupos, chaves, erros);
        validarChavesDerivados(definicao.derivados(), grupos, chaves, erros);
        validarChavesRecursos(definicao.recursos(), chaves, erros);

        // As fórmulas só são checadas depois de conhecer todas as chaves,
        // porque um derivado pode usar outro declarado mais abaixo.
        Set<String> chavesDeFormula = chavesUsaveisEmFormulas(definicao);
        for (int i = 0; i < definicao.derivados().size(); i++) {
            validarFormula(definicao.derivados().get(i).formula(), "derivados[" + i + "].formula", chavesDeFormula, erros);
        }
        for (int i = 0; i < definicao.recursos().size(); i++) {
            validarFormula(definicao.recursos().get(i).maximo(), "recursos[" + i + "].maximo", chavesDeFormula, erros);
        }

        return erros.lista;
    }

    private void validarCabecalho(DefinicaoSistema d, Erros erros) {
        if (d.formato() == null) {
            erros.add("formato", "Informe o formato (versão atual: " + DefinicaoSistema.FORMATO_ATUAL + ").");
        } else if (d.formato() != DefinicaoSistema.FORMATO_ATUAL) {
            erros.add("formato", "Formato " + d.formato() + " não suportado; use " + DefinicaoSistema.FORMATO_ATUAL + ".");
        }
        if (vazio(d.id())) {
            erros.add("id", "Informe o id do sistema.");
        } else if (!PADRAO_ID.matcher(d.id()).matches()) {
            erros.add("id", "Use de 2 a 40 letras minúsculas, números ou hífen (ex.: dnd5e, ordem-paranormal).");
        }
        if (vazio(d.nome())) {
            erros.add("nome", "Informe o nome do sistema.");
        } else if (d.nome().length() > 80) {
            erros.add("nome", "Use no máximo 80 caracteres.");
        }
        if (vazio(d.versao())) {
            erros.add("versao", "Informe a versão (ex.: 1.0.0).");
        } else if (!PADRAO_VERSAO.matcher(d.versao()).matches()) {
            erros.add("versao", "Use o formato número.número.número (ex.: 1.0.0).");
        }
        if (d.campos().isEmpty()) {
            erros.add("campos", "O sistema precisa de pelo menos um campo.");
        }
    }

    private Set<String> validarGrupos(List<Grupo> grupos, Erros erros) {
        Set<String> chaves = new HashSet<>();
        for (int i = 0; i < grupos.size(); i++) {
            Grupo grupo = grupos.get(i);
            String caminho = "grupos[" + i + "]";
            if (grupo == null) {
                erros.add(caminho, "Grupo vazio.");
                continue;
            }
            if (validarChave(grupo.chave(), caminho + ".chave", erros) && !chaves.add(grupo.chave())) {
                erros.add(caminho + ".chave", "Grupo \"" + grupo.chave() + "\" repetido.");
            }
            exigirRotulo(grupo.rotulo(), caminho, erros);
        }
        return chaves;
    }

    private void validarCampos(List<Campo> campos, Set<String> grupos, Set<String> chaves, Erros erros) {
        for (int i = 0; i < campos.size(); i++) {
            Campo campo = campos.get(i);
            String caminho = "campos[" + i + "]";
            if (campo == null) {
                erros.add(caminho, "Campo vazio.");
                continue;
            }
            registrarChave(campo.chave(), caminho, chaves, erros);
            exigirRotulo(campo.rotulo(), caminho, erros);
            validarReferenciaAGrupo(campo.grupo(), caminho, grupos, erros);

            if (campo.tipo() == null) {
                erros.add(caminho + ".tipo", "Informe o tipo: \"inteiro\" ou \"booleano\".");
            } else if (campo.tipo() == TipoCampo.INTEIRO) {
                validarCampoInteiro(campo, caminho, erros);
            } else {
                validarCampoBooleano(campo, caminho, erros);
            }
        }
    }

    private void validarCampoInteiro(Campo campo, String caminho, Erros erros) {
        if (campo.min() != null && campo.max() != null && campo.min() > campo.max()) {
            erros.add(caminho + ".min", "O mínimo (" + campo.min() + ") é maior que o máximo (" + campo.max() + ").");
        }
        if (campo.padrao() == null) {
            return;
        }
        if (!(campo.padrao() instanceof Integer padrao)) {
            erros.add(caminho + ".padrao", "O padrão de um campo inteiro precisa ser um número inteiro.");
            return;
        }
        if (campo.min() != null && padrao < campo.min() || campo.max() != null && padrao > campo.max()) {
            erros.add(caminho + ".padrao", "O padrão (" + padrao + ") está fora do intervalo do campo.");
        }
    }

    private void validarCampoBooleano(Campo campo, String caminho, Erros erros) {
        if (campo.min() != null || campo.max() != null) {
            erros.add(caminho, "Campos booleanos não têm mínimo nem máximo.");
        }
        if (campo.padrao() != null && !(campo.padrao() instanceof Boolean)) {
            erros.add(caminho + ".padrao", "O padrão de um campo booleano precisa ser true ou false.");
        }
    }

    private void validarChavesDerivados(List<Derivado> derivados, Set<String> grupos, Set<String> chaves, Erros erros) {
        for (int i = 0; i < derivados.size(); i++) {
            Derivado derivado = derivados.get(i);
            String caminho = "derivados[" + i + "]";
            if (derivado == null) {
                erros.add(caminho, "Derivado vazio.");
                continue;
            }
            registrarChave(derivado.chave(), caminho, chaves, erros);
            exigirRotulo(derivado.rotulo(), caminho, erros);
            validarReferenciaAGrupo(derivado.grupo(), caminho, grupos, erros);
        }
    }

    private void validarChavesRecursos(List<Recurso> recursos, Set<String> chavesDaFicha, Erros erros) {
        Set<String> chaves = new HashSet<>();
        for (int i = 0; i < recursos.size(); i++) {
            Recurso recurso = recursos.get(i);
            String caminho = "recursos[" + i + "]";
            if (recurso == null) {
                erros.add(caminho, "Recurso vazio.");
                continue;
            }
            if (validarChave(recurso.chave(), caminho + ".chave", erros)) {
                if (!chaves.add(recurso.chave())) {
                    erros.add(caminho + ".chave", "Recurso \"" + recurso.chave() + "\" repetido.");
                } else if (chavesDaFicha.contains(recurso.chaveDoMaximo())) {
                    erros.add(caminho + ".chave", "A chave \"" + recurso.chaveDoMaximo() + "\" já é usada por outro campo.");
                }
            }
            exigirRotulo(recurso.rotulo(), caminho, erros);
        }
    }

    private void validarFormula(String formula, String caminho, Set<String> chavesConhecidas, Erros erros) {
        if (vazio(formula)) {
            erros.add(caminho, "Informe a fórmula.");
            return;
        }
        Matcher matcher = IDENTIFICADOR.matcher(formula);
        while (matcher.find()) {
            String nome = matcher.group();
            if (ehChamadaDeFuncao(formula, matcher.end())) {
                if (!FUNCOES.contains(nome.toLowerCase(Locale.ROOT))) {
                    erros.add(caminho, "Função \"" + nome + "\" não existe. Disponíveis: " + String.join(", ", FUNCOES.stream().sorted().toList()) + ".");
                }
            } else if (!LITERAIS.contains(nome) && !chavesConhecidas.contains(nome)) {
                erros.add(caminho, "\"" + nome + "\" não é um campo nem um derivado deste sistema.");
            }
        }
    }

    private static boolean ehChamadaDeFuncao(String formula, int fimDoNome) {
        int i = fimDoNome;
        while (i < formula.length() && Character.isWhitespace(formula.charAt(i))) {
            i++;
        }
        return i < formula.length() && formula.charAt(i) == '(';
    }

    private static Set<String> chavesUsaveisEmFormulas(DefinicaoSistema d) {
        Set<String> chaves = new HashSet<>();
        d.campos().stream().filter(c -> c != null && c.chave() != null).forEach(c -> chaves.add(c.chave()));
        d.derivados().stream().filter(c -> c != null && c.chave() != null).forEach(c -> chaves.add(c.chave()));
        return chaves;
    }

    private void registrarChave(String chave, String caminho, Set<String> chaves, Erros erros) {
        if (!validarChave(chave, caminho + ".chave", erros)) {
            return;
        }
        if (chave.startsWith(DefinicaoSistema.PREFIXO_MAXIMO)) {
            erros.add(caminho + ".chave", "O prefixo \"" + DefinicaoSistema.PREFIXO_MAXIMO + "\" é reservado para recursos.");
        } else if (FUNCOES.contains(chave) || LITERAIS.contains(chave)) {
            erros.add(caminho + ".chave", "\"" + chave + "\" é uma palavra reservada das fórmulas.");
        } else if (!chaves.add(chave)) {
            erros.add(caminho + ".chave", "A chave \"" + chave + "\" já foi usada em outro campo ou derivado.");
        }
    }

    private boolean validarChave(String chave, String caminho, Erros erros) {
        if (vazio(chave)) {
            erros.add(caminho, "Informe a chave.");
            return false;
        }
        if (!PADRAO_CHAVE.matcher(chave).matches()) {
            erros.add(caminho, "Use letras minúsculas sem acento, números e _, começando por letra (ex.: mod_forca).");
            return false;
        }
        return true;
    }

    private void exigirRotulo(String rotulo, String caminho, Erros erros) {
        if (vazio(rotulo)) {
            erros.add(caminho + ".rotulo", "Informe o rótulo que aparece na tela.");
        }
    }

    private void validarReferenciaAGrupo(String grupo, String caminho, Set<String> grupos, Erros erros) {
        if (grupo != null && !grupos.contains(grupo)) {
            erros.add(caminho + ".grupo", "O grupo \"" + grupo + "\" não foi declarado em \"grupos\".");
        }
    }

    private static boolean vazio(String texto) {
        return texto == null || texto.isBlank();
    }

    private static final class Erros {
        private final List<ErroDeDefinicao> lista = new ArrayList<>();

        void add(String caminho, String mensagem) {
            lista.add(new ErroDeDefinicao(caminho, mensagem));
        }
    }
}
