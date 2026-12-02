package br.edu.ifsp.mef.service;

import br.edu.ifsp.mef.model.*;
import br.edu.ifsp.mef.repository.AtividadeRepository;
import br.edu.ifsp.mef.repository.TentativaAtividadeRepository;
import java.time.LocalDate;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.text.Normalizer;

@Service
public class ExecucaoAtividadeService {
    private static final int XP_PRIMEIRA_CONCLUSAO = 50;

    public record RespostaPalavra(Long id, String texto) {}
    public record RespostaLeitura(Long id, String texto) {}
    public record Respostas(List<Integer> alternativas, List<RespostaPalavra> palavras,
            List<Long> paresEncontrados, Integer segundos, List<RespostaLeitura> respostasLeitura) {}

    private record CorrecaoLeitura(String trecho, String enunciado, String esperada, String criterios, String resposta) {}

    public record AtividadeDoAluno(Atividade atividade, Long tentativaId, boolean atrasada) {
        public boolean concluida() {
            return tentativaId != null;
        }
    }

    private final AtividadeRepository atividades;
    private final UsuarioDetailsService usuarios;
    private final EntityManager em;
    private final TentativaAtividadeRepository tentativas;
    private final AlunoService alunoService;
    private final NotificacaoService notificacaoService;
    private final LeituraIaService leituraIa;
    private final TransactionTemplate leituraTransacao;
    private final TransactionTemplate gravacaoTransacao;
    public ExecucaoAtividadeService(AtividadeRepository atividades,
            UsuarioDetailsService usuarios, EntityManager em,
            TentativaAtividadeRepository tentativas, AlunoService alunoService, NotificacaoService notificacaoService,
            LeituraIaService leituraIa, PlatformTransactionManager transactionManager) {
        this.atividades = atividades;
        this.usuarios = usuarios;
        this.em = em;
        this.tentativas = tentativas;
        this.alunoService = alunoService;
        this.notificacaoService = notificacaoService;
        this.leituraIa = leituraIa;
        this.leituraTransacao = new TransactionTemplate(transactionManager);
        this.leituraTransacao.setReadOnly(true);
        this.gravacaoTransacao = new TransactionTemplate(transactionManager);
    }

    private record Acesso(Aluno aluno, Atividade atividade) {}
    private Acesso autorizar(Long id, String email) {
        Usuario usuario = usuarios.getByEmail(email);
        if (!(usuario instanceof Aluno aluno)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso exclusivo aos alunos.");
        Atividade a = atividades.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Atividade não encontrada."));
        if (a.getStatus() == StatusAtividade.NAO_VINCULADO)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Atividade indisponível para execução.");
        if (a.getAlunos().stream().noneMatch(v -> v.getId().equals(aluno.getId())))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Atividade não atribuída a este aluno.");
        return new Acesso(aluno, a);
    }

    /** Lista apenas as atividades publicadas e atribuídas ao aluno autenticado. */
    @Transactional(readOnly = true)
    public List<Map<String,Object>> minhasAtividades(String email) {
        Usuario usuario = usuarios.getByEmail(email);
        if (!(usuario instanceof Aluno aluno))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso exclusivo aos alunos.");
        List<Map<String,Object>> saida = new ArrayList<>();
        for (AtividadeDoAluno situacao : listarAtividadesDoAluno(aluno.getId())) {
            Atividade a = situacao.atividade();
            Map<String,Object> item = new LinkedHashMap<>();
            item.put("id", a.getId());item.put("titulo", a.getNome());item.put("tipo", a.getTipoAtividade().name());
            item.put("prazo", a.getPrazo());
            item.put("situacao", situacao.concluida() ? "concluida" : situacao.atrasada() ? "atrasada" : "pendente");
            item.put("tentativaId", situacao.tentativaId());
            saida.add(item);
        }
        return saida;
    }

    @Transactional(readOnly = true)
    public List<AtividadeDoAluno> listarAtividadesDoAluno(Long alunoId) {
        List<Atividade> atribuidas = atividades.findAtividadesDoAluno(alunoId).stream()
                .filter(a -> a.getStatus() != StatusAtividade.NAO_VINCULADO)
                .filter(a -> a.getTipoAtividade() != null)
                .toList();
        if (atribuidas.isEmpty()) {
            return List.of();
        }

        List<Long> leituras = atribuidas.stream().filter(a -> a.getTipoAtividade() == TipoAtividade.LEITURA_GUIADA)
                .map(Atividade::getId).toList();
        Set<Long> publicadas = leituras.isEmpty() ? Set.of() : new HashSet<>(em.createQuery(
                "SELECT l.id FROM LeituraGuiada l WHERE l.id IN :ids AND l.status = :status", Long.class)
                .setParameter("ids", leituras).setParameter("status", StatusLeitura.PUBLICADA).getResultList());
        atribuidas = atribuidas.stream().filter(a -> a.getTipoAtividade() != TipoAtividade.LEITURA_GUIADA
                || publicadas.contains(a.getId())).toList();
        if (atribuidas.isEmpty()) {
            return List.of();
        }
        List<Long> atividadeIds = atribuidas.stream().map(Atividade::getId).toList();
        Map<Long, Long> ultimasTentativas = new HashMap<>();
        for (var tentativa : tentativas.buscarReferenciasDoAluno(alunoId, atividadeIds)) {
            ultimasTentativas.putIfAbsent(tentativa.getAtividadeId(), tentativa.getTentativaId());
        }

        LocalDate hoje = LocalDate.now();
        return atribuidas.stream().map(atividade -> {
            Long tentativaId = ultimasTentativas.get(atividade.getId());
            LocalDate prazo = atividade.getPrazo();
            boolean atrasada = tentativaId == null && prazo != null && prazo.isBefore(hoje);
            return new AtividadeDoAluno(atividade, tentativaId, atrasada);
        }).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dados(Long id, String email) {
        Acesso acesso = autorizar(id, email);
        Atividade a = acesso.atividade();
        Map<String,Object> resultado = new LinkedHashMap<>();
        resultado.put("id", a.getId());
        resultado.put("titulo", a.getNome());
        MidiaAtividade midia=em.find(MidiaAtividade.class,id);
        if(midia!=null) resultado.put("midiaTipo",midia.getTipo());
        resultado.put("instrucoes", a.getDescricao());
        resultado.put("prazo", a.getPrazo());
        resultado.put("xpDisponivel", xpDisponivel(a, acesso.aluno()));
        switch (a.getTipoAtividade()) {
            case QUIZ -> {
                resultado.put("tipo", "quiz");
                Quiz quiz = em.find(Quiz.class, id);
                if (quiz == null) throw new IllegalArgumentException("Quiz não encontrado.");
                List<Map<String,Object>> perguntas = new ArrayList<>();
                for (Pergunta p : quiz.getPerguntas().stream()
                        .sorted(java.util.Comparator.comparing(Pergunta::getId)).toList()) {
                    perguntas.add(Map.of("id", p.getId(), "pergunta", p.getEnunciado(), "opcoes", opcoes(p)));
                }
                resultado.put("perguntas", perguntas); // Não inclui a alternativa correta.
            }
            case JOGO_DA_MEMORIA -> {
                resultado.put("tipo", "memoria");
                JogoMemoria jogo = em.find(JogoMemoria.class, id);
                if (jogo == null) throw new IllegalArgumentException("Jogo não encontrado.");
                List<Map<String,Object>> pares = new ArrayList<>();
                for (ParCarta p : jogo.getPares()) {
                    pares.add(Map.of("id", p.getId(), "termo", p.getCartaA(), "significado", p.getCartaB()));
                }
                resultado.put("pares", pares);
            }
            case CRUZADINHA -> {
                resultado.put("tipo", "cruzadas");
                Cruzadinha c = em.find(Cruzadinha.class, id);
                if (c == null) throw new IllegalArgumentException("Cruzadinha não encontrada.");
                resultado.put("linhas", c.getLinhas());
                resultado.put("colunas", c.getColunas());
                List<Map<String,Object>> itens = new ArrayList<>();
                for (PalavraCruzada p : c.getPalavraCruzada()) {
                    itens.add(Map.of("id", p.getId(), "dica", p.getDica(), "linha", p.getLinha(),
                          "coluna", p.getColuna(), "direcao", p.getDirecao().name(), "tamanho", p.getResposta().length()));
                }
                resultado.put("palavras", itens); // Não envia letras/respostas ao aluno.
            }
            case LEITURA_GUIADA -> {
                resultado.put("tipo", "leitura");
                resultado.put("trechos", trechosPublicados(id).stream().map(trecho -> Map.of(
                        "texto", trecho.getTexto(),
                        "perguntas", trecho.getPerguntas().stream().filter(PerguntaLeitura::isAprovada)
                                .map(p -> Map.of("id", p.getId(), "enunciado", p.getEnunciado())).toList())).toList());
            }
        }
        return resultado;
    }


    private Aluno bloquearAlunoPorEmail(String email) {
        // Bloqueia apenas a linha que guarda o XP, sem bloquear as associações carregadas pelo Hibernate.
        List<?> encontrados = em.createNativeQuery("""
                SELECT a.id FROM aluno a JOIN usuario u ON u.id = a.id
                WHERE LOWER(u.email) = LOWER(:email)
                ORDER BY a.id LIMIT 1 FOR UPDATE OF a
                """)
                .setParameter("email", email)
                .getResultList();
        if (encontrados.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso exclusivo aos alunos.");
        }
        Aluno aluno = em.find(Aluno.class, ((Number) encontrados.get(0)).longValue());
        em.refresh(aluno);
        return aluno;
    }

    public Map<String,Object> concluir(Long id, String email, Respostas respostas) {
        if (respostas == null) throw new IllegalArgumentException("Envie as respostas.");
        List<AvaliacaoRespostaLeitura> avaliacoes = new ArrayList<>();
        if (respostas.respostasLeitura() != null) {
            List<CorrecaoLeitura> itens = leituraTransacao.execute(tx ->
                    prepararCorrecao(id, email, respostas.respostasLeitura()));
            // A chamada ao modelo ocorre fora da transação e do bloqueio de XP do aluno.
            for (CorrecaoLeitura item : itens) {
                var correcao = leituraIa.corrigir(item.trecho(), item.enunciado(), item.esperada(),
                        item.criterios(), item.resposta());
                avaliacoes.add(new AvaliacaoRespostaLeitura(item.enunciado(), item.resposta(),
                        correcao.classificacao(), correcao.feedback()));
            }
        }
        return gravacaoTransacao.execute(tx -> registrarTentativa(id, email, respostas, avaliacoes));
    }

    private List<TrechoLeitura> trechosPublicados(Long id) {
        LeituraGuiada leitura = em.find(LeituraGuiada.class, id);
        if (leitura == null || leitura.getStatus() != StatusLeitura.PUBLICADA) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Leitura Guiada ainda indisponível.");
        }
        return leitura.getTrechos().stream().sorted(Comparator.comparingInt(TrechoLeitura::getOrdem)).toList();
    }

    private List<CorrecaoLeitura> prepararCorrecao(Long id, String email, List<RespostaLeitura> respostas) {
        if (autorizar(id, email).atividade().getTipoAtividade() != TipoAtividade.LEITURA_GUIADA) {
            throw new IllegalArgumentException("Esta atividade não aceita respostas de Leitura Guiada.");
        }
        if (respostas.isEmpty() || respostas.size() > 20) {
            throw new IllegalArgumentException("Responda a todas as perguntas abertas.");
        }
        Map<Long, String> porId = new HashMap<>();
        for (RespostaLeitura resposta : respostas) {
            if (resposta == null || resposta.id() == null || resposta.texto() == null || resposta.texto().isBlank()
                    || resposta.texto().length() > 1200 || porId.put(resposta.id(), resposta.texto().strip()) != null) {
                throw new IllegalArgumentException("Envie uma resposta de até 1.200 caracteres para cada pergunta.");
            }
        }
        List<CorrecaoLeitura> itens = new ArrayList<>();
        for (TrechoLeitura trecho : trechosPublicados(id)) {
            for (PerguntaLeitura pergunta : trecho.getPerguntas()) {
                if (!pergunta.isAprovada()) continue;
                String resposta = porId.remove(pergunta.getId());
                if (resposta == null) {
                    throw new IllegalArgumentException("Responda a todas as perguntas abertas.");
                }
                itens.add(new CorrecaoLeitura(trecho.getTexto(), pergunta.getEnunciado(), pergunta.getRespostaEsperada(),
                        pergunta.getCriterios(), resposta));
            }
        }
        if (itens.isEmpty() || !porId.isEmpty()) {
            throw new IllegalArgumentException("As respostas não correspondem às perguntas publicadas.");
        }
        return itens;
    }

    private Map<String, Object> registrarTentativa(Long id, String email, Respostas respostas,
            List<AvaliacaoRespostaLeitura> avaliacoes) {
        // Bloqueia o registro do aluno antes das leituras normais da transação. Assim, duas requisições
        // simultâneas do mesmo aluno não conseguem conceder a recompensa duas vezes para a mesma atividade.
        Aluno alunoBloqueado = bloquearAlunoPorEmail(email);
        Acesso acesso = autorizar(id,email);
        if (!alunoBloqueado.getId().equals(acesso.aluno().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Aluno autenticado inválido.");
        }
        Atividade a = acesso.atividade();
        int total, acertos = 0;
        switch (a.getTipoAtividade()) {
            case QUIZ -> {
                Quiz quiz = em.find(Quiz.class,id);
                List<Pergunta> perguntas = quiz.getPerguntas().stream()
                        .sorted(java.util.Comparator.comparing(Pergunta::getId)).toList();
                total = perguntas.size();
                if (total == 0 || respostas.alternativas() == null || respostas.alternativas().size() != total)
                    throw new IllegalArgumentException("Responda todas as perguntas.");
                for (int i = 0; i < total; i++) {
                    Integer r = respostas.alternativas().get(i);
                    if (r == null || r < 0 || r >= opcoes(perguntas.get(i)).size()) throw new IllegalArgumentException("Resposta inválida.");
                    if (r + 1 == perguntas.get(i).getAlternativaCorreta()) acertos++;
                }
            }
            case JOGO_DA_MEMORIA -> {
                JogoMemoria jogo = em.find(JogoMemoria.class,id);
                Set<Long> esperados = new HashSet<>();
                for (ParCarta p : jogo.getPares()) esperados.add(p.getId());
                List<Long> enviados = respostas.paresEncontrados();
                if (enviados == null || enviados.size() != esperados.size() ||
                    new HashSet<>(enviados).size() != enviados.size() || !esperados.equals(new HashSet<>(enviados)))
                    throw new IllegalArgumentException("Conclua todos os pares antes de enviar.");
                total = esperados.size(); acertos = total;
            }
            case CRUZADINHA -> {
                Cruzadinha cruz = em.find(Cruzadinha.class,id);
                List<PalavraCruzada> palavras = cruz.getPalavraCruzada();
                total = palavras.size();
                List<RespostaPalavra> enviadas = respostas.palavras();
                if (enviadas == null || enviadas.size() != total) throw new IllegalArgumentException("Preencha todas as palavras.");
                Map<Long,String> mapa = new HashMap<>();
                for (RespostaPalavra r : enviadas) {
                    if (r == null || r.id() == null || mapa.put(r.id(), normalizar(r.texto())) != null)
                        throw new IllegalArgumentException("Palavras duplicadas ou inválidas.");
                }
                for (PalavraCruzada p : palavras) {
                    if (!mapa.containsKey(p.getId())) throw new IllegalArgumentException("Faltam palavras.");
                    if (normalizar(p.getResposta()).equals(mapa.get(p.getId()))) acertos++;
                }
            }
            case LEITURA_GUIADA -> {
                if (avaliacoes.isEmpty()) throw new IllegalArgumentException("Envie as respostas da Leitura Guiada.");
                total = avaliacoes.size();
                acertos = (int) avaliacoes.stream()
                        .filter(aLeitura -> aLeitura.getClassificacao() == RespostaPerguntaLeituraGuiada.CORRETA).count();
            }
            default -> throw new IllegalArgumentException("Tipo indisponível.");
        }
        // Verifica o histórico somente depois de obter o bloqueio do aluno.
        // A primeira tentativa dessa atividade recebe os 50 XP; as seguintes recebem zero.
        int xpRecebido = xpDisponivel(a, alunoBloqueado);

        TentativaAtividade tentativa = new TentativaAtividade();
        tentativa.setAtividade(a);
        tentativa.setAluno(alunoBloqueado);
        tentativa.setAcertos(acertos);
        tentativa.setTotal(total);
        tentativa.getAvaliacoesLeitura().addAll(avaliacoes);
        tentativa.setSegundos(respostas.segundos() == null ? 0 : Math.max(0, Math.min(86400, respostas.segundos())));
        tentativa.setXpRecebido(xpRecebido);
        em.persist(tentativa);
        em.flush();

        boolean subiuNivel = false;
        if (xpRecebido > 0) {
            // A soma de XP e a tentativa são parte da mesma transação: se uma falhar, ambas são revertidas.
            subiuNivel = alunoService.receberXp(alunoBloqueado.getId(), xpRecebido);
            em.flush();
        }
        notificacaoService.notificarConclusaoAtividade(a, alunoBloqueado, tentativa.getId());
        Map<String,Object> resultado = new LinkedHashMap<>();
        resultado.put("sucesso", true);
        resultado.put("tentativaId", tentativa.getId());
        resultado.put("acertos", acertos);
        resultado.put("total", total);
        resultado.put("percentual", avaliacoes.isEmpty() ? (total == 0 ? 0 : acertos * 100 / total)
                : tentativa.getPercentual());
        resultado.put("xpRecebido", xpRecebido);
        resultado.put("xpTotal", alunoBloqueado.getXp());
        resultado.put("subiuNivel", subiuNivel);
        resultado.put("mensagem", xpRecebido > 0
                ? "Atividade concluída! Você ganhou " + xpRecebido + " XP pela primeira conclusão."
                : "Nova tentativa registrada. Os XP desta atividade já foram concedidos na primeira conclusão.");
        return resultado;
    }

    private int xpDisponivel(Atividade atividade, Aluno aluno) {
        return tentativas.existsByAtividade_IdAndAluno_Id(atividade.getId(), aluno.getId())
                ? 0 : XP_PRIMEIRA_CONCLUSAO;
    }

    private static List<String> opcoes(Pergunta p) {
        List<String> a = new ArrayList<>();
        for (String s : new String[]{p.getAlternativa1(), p.getAlternativa2(), p.getAlternativa3(), p.getAlternativa4(), p.getAlternativa5()}) {
            if (s != null && !s.isBlank()) a.add(s);
        }
        return a;
    }
    private static String normalizar(String s) {
        return Normalizer.normalize(s == null ? "" : s.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toUpperCase(Locale.ROOT);
    }
}
