package io.github.anthonygpm.grimorium.sistema;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import io.github.anthonygpm.grimorium.imagem.FormatoDeImagem;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Campo;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Derivado;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Grupo;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.Recurso;
import io.github.anthonygpm.grimorium.sistema.DefinicaoSistema.TipoCampo;

/**
 * Validação estrutural de uma definição de sistema. Devolve TODOS os problemas
 * encontrados, cada um com o caminho no JSON.
 *
 * <p>Fórmulas: toda variável e função citada precisa existir, a sintaxe precisa ser
 * aceita pelo EvalEx e os derivados não podem depender uns dos outros em ciclo.
 */
@Component
public class ValidadorDeSistema {


    static final Pattern PADRAO_ID = Pattern.compile("[a-z0-9][a-z0-9-]{1,39}");
    static final Pattern PADRAO_CHAVE = Pattern.compile("[a-z][a-z0-9_]{0,49}");
    static final Pattern PADRAO_VERSAO = Pattern.compile("\\d+\\.\\d+\\.\\d+");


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
        boolean formulasValidas = true;
        for (int i = 0; i < definicao.derivados().size(); i++) {
            var derivado = definicao.derivados().get(i);
            if (derivado != null) {
                formulasValidas &= validarFormula(derivado.formula(), "derivados[" + i + "].formula", chavesDeFormula, erros);
            }
        }
        // Só procura ciclos quando todas as fórmulas são válidas; antes disso o grafo está incompleto.
        if (formulasValidas) {
            OrdemDeCalculo.calcular(definicao.derivados()).ciclo().ifPresent(ciclo -> erros.add(
                    "derivados[" + ciclo.indice() + "].formula",
                    "Dependência circular: " + ciclo.descricao() + "."));
        }
        for (int i = 0; i < definicao.recursos().size(); i++) {
            var recurso = definicao.recursos().get(i);
            if (recurso != null) {
                validarFormula(recurso.maximo(), "recursos[" + i + "].maximo", chavesDeFormula, erros);
            }
        }
        for (int i = 0; i < definicao.campos().size(); i++) {
            var campo = definicao.campos().get(i);
            if (campo != null && campo.rolagem() != null) {
                validarRolagem(campo.rolagem(), "campos[" + i + "].rolagem", chavesDeFormula, erros);
            }
            if (campo != null && campo.ehTeste() && campo.rolagem() == null) {
                erros.add("campos[" + i + "].teste", "\"teste\" só vale junto de \"rolagem\".");
            }
        }
        for (int i = 0; i < definicao.derivados().size(); i++) {
            var derivado = definicao.derivados().get(i);
            if (derivado != null && derivado.rolagem() != null) {
                validarRolagem(derivado.rolagem(), "derivados[" + i + "].rolagem", chavesDeFormula, erros);
            }
            if (derivado != null && derivado.ehTeste() && derivado.rolagem() == null) {
                erros.add("derivados[" + i + "].teste", "\"teste\" só vale junto de \"rolagem\".");
            }
        }
        if (definicao.dadoDePavor() != null) {
            var pavor = definicao.dadoDePavor();
            String campoDoPavor = pavor.campo();
            if (campoDoPavor != null && !chavesDeFormula.contains(campoDoPavor)) {
                erros.add("dadoDePavor.campo", "\"" + campoDoPavor + "\" não é um campo nem um derivado deste sistema.");
            }
            if (pavor.inicial() != null && !PassosDeDado.valido(pavor.inicial())) {
                erros.add("dadoDePavor.inicial", "Use 4, 6, 8, 10 ou 12 (as faces do dado).");
            }
            if (pavor.recurso() != null && definicao.recursos().stream()
                    .noneMatch(r -> r != null && pavor.recurso().equals(r.chave()))) {
                erros.add("dadoDePavor.recurso", "\"" + pavor.recurso() + "\" não é um recurso deste sistema.");
            }
            if (pavor.custoControlar() != null && (pavor.custoControlar() < 0 || pavor.custoControlar() > 100)) {
                erros.add("dadoDePavor.custoControlar", "Use de 0 a 100.");
            }
            if (pavor.custoAbracar() != null && (pavor.custoAbracar() < 0 || pavor.custoAbracar() > 100)) {
                erros.add("dadoDePavor.custoAbracar", "Use de 0 a 100.");
            }
        }
        if (definicao.critico() != null) {
            var critico = definicao.critico();
            if (critico.iguaisMinimo() != null && critico.iguaisMinimo() < 1) {
                erros.add("critico.iguaisMinimo", "Use 1 ou mais.");
            }
            if (critico.descartarMenorCom() != null && critico.descartarMenorCom() < 2) {
                erros.add("critico.descartarMenorCom", "Use 2 ou mais.");
            }
        }

        validarPersonagens(definicao, erros);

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

    /** @return true se a fórmula passou em todas as checagens */
    private boolean validarFormula(String formula, String caminho, Set<String> chavesConhecidas, Erros erros) {
        if (vazio(formula)) {
            erros.add(caminho, "Informe a fórmula.");
            return false;
        }
        int antes = erros.lista.size();
        for (String funcao : Formulas.funcoesDesconhecidas(formula)) {
            erros.add(caminho, "Função \"" + funcao + "\" não existe. Disponíveis: "
                    + String.join(", ", Formulas.FUNCOES.stream().sorted().toList()) + ".");
        }
        for (String variavel : Formulas.variaveis(formula)) {
            if (!chavesConhecidas.contains(variavel)) {
                erros.add(caminho, "\"" + variavel + "\" não é um campo nem um derivado deste sistema.");
            }
        }
        if (erros.lista.size() > antes) {
            return false;
        }
        String sintaxe = Formulas.erroDeSintaxe(formula);
        if (sintaxe != null) {
            erros.add(caminho, "Erro de sintaxe: " + sintaxe);
            return false;
        }
        return true;
    }

    private static Set<String> chavesUsaveisEmFormulas(DefinicaoSistema d) {
        Set<String> chaves = new HashSet<>();
        d.campos().stream().filter(c -> c != null && c.chave() != null).forEach(c -> chaves.add(c.chave()));
        d.derivados().stream().filter(c -> c != null && c.chave() != null).forEach(c -> chaves.add(c.chave()));
        return chaves;
    }

    /** Personagens prontos: chave única, nome, valores que existem no sistema com o tipo certo e foto válida. */
    private void validarPersonagens(DefinicaoSistema definicao, Erros erros) {
        Map<String, Campo> campos = new HashMap<>();
        for (Campo campo : definicao.campos()) {
            if (campo != null && campo.chave() != null) {
                campos.put(campo.chave(), campo);
            }
        }
        Set<String> chaves = new HashSet<>();
        for (int i = 0; i < definicao.personagens().size(); i++) {
            var personagem = definicao.personagens().get(i);
            String caminho = "personagens[" + i + "]";
            if (personagem == null) {
                erros.add(caminho, "Personagem vazio.");
                continue;
            }
            if (personagem.chave() == null || !PADRAO_CHAVE.matcher(personagem.chave()).matches()) {
                erros.add(caminho + ".chave", "Use letras minúsculas, números e _, começando por letra.");
            } else if (!chaves.add(personagem.chave())) {
                erros.add(caminho + ".chave", "Chave repetida: \"" + personagem.chave() + "\".");
            }
            if (personagem.nome() == null || personagem.nome().isBlank() || personagem.nome().length() > 80) {
                erros.add(caminho + ".nome", "Informe um nome de até 80 caracteres.");
            }
            if (personagem.descricao() != null && personagem.descricao().length() > 300) {
                erros.add(caminho + ".descricao", "Use no máximo 300 caracteres.");
            }
            personagem.valoresBase().forEach((chave, valor) -> {
                Campo campo = campos.get(chave);
                if (campo == null) {
                    erros.add(caminho + ".valoresBase." + chave, "\"" + chave + "\" não é um campo deste sistema.");
                } else if (campo.tipo() == TipoCampo.BOOLEANO ? !(valor instanceof Boolean) : !(valor instanceof Integer)) {
                    erros.add(caminho + ".valoresBase." + chave, campo.tipo() == TipoCampo.BOOLEANO
                            ? "Use true ou false." : "Use um número inteiro.");
                }
            });
            if (personagem.foto() != null && FormatoDeImagem.deDataUrl(personagem.foto()).isEmpty()) {
                erros.add(caminho + ".foto",
                        "Use uma data URL de imagem PNG, JPEG ou WebP (data:image/...;base64,...) de até 512 KB.");
            }
        }
    }

    private void validarRolagem(String modelo, String caminho, Set<String> chavesDaFicha, Erros erros) {
        String problema = ExpressaoDeRolagem.problemaDeFormato(modelo);
        if (problema != null) {
            erros.add(caminho, problema);
            return;
        }
        for (String chave : ExpressaoDeRolagem.chavesCitadas(modelo)) {
            if (!chavesDaFicha.contains(chave)) {
                erros.add(caminho, "\"" + chave + "\" não é um campo nem um derivado deste sistema.");
            }
        }
    }

    private void registrarChave(String chave, String caminho, Set<String> chaves, Erros erros) {
        if (!validarChave(chave, caminho + ".chave", erros)) {
            return;
        }
        if (chave.startsWith(DefinicaoSistema.PREFIXO_MAXIMO)) {
            erros.add(caminho + ".chave", "O prefixo \"" + DefinicaoSistema.PREFIXO_MAXIMO + "\" é reservado para recursos.");
        } else if (Formulas.FUNCOES.contains(chave) || Formulas.LITERAIS.contains(chave)) {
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
