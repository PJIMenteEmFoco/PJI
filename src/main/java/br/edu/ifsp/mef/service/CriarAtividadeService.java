package br.edu.ifsp.mef.service;

import br.edu.ifsp.mef.model.CriarAtividadeRequest;
import br.edu.ifsp.mef.model.CriarAtividadeRequest.PerguntaInput;
import br.edu.ifsp.mef.model.CriarAtividadeRequest.PerguntaAbertaInput;
import br.edu.ifsp.mef.model.CriarAtividadeRequest.ParInput;
import br.edu.ifsp.mef.model.CriarAtividadeRequest.PalavraInput;
import br.edu.ifsp.mef.model.*;
import br.edu.ifsp.mef.repository.AtividadeRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Persiste atividade + conteúdo específico numa única transação. Os dados de
 * demonstração do ZIP nunca são persistidos automaticamente.
 */
@Service
public class CriarAtividadeService {

	public record Resultado(Long id, String status, String mensagem) {
	}

	@Autowired
	AtividadeRepository atividadeRepository;
	@Autowired
	UsuarioDetailsService usuarioService;
	@Autowired
	ProfessorService professorService;
	@Autowired
	EntityManager em;
	@Autowired
	NotificacaoService notificacaoService;

	@Value("${mef.leitura.upload-dir:uploads/leitura}")
	private String pastaPdf;

	public CriarAtividadeService(AtividadeRepository atividadeRepository, UsuarioDetailsService usuarioService,
			ProfessorService professorService, EntityManager em,
			NotificacaoService notificacaoService) {
		this.atividadeRepository = atividadeRepository;
		this.usuarioService = usuarioService;
		this.professorService = professorService;
		this.em = em;
		this.notificacaoService = notificacaoService;
	}

	@Transactional
	public Resultado salvar(CriarAtividadeRequest req, String emailAutenticado) {
		return gravar(req, emailAutenticado, null);
	}

	@Transactional
	public Resultado atualizarRascunho(Long id, CriarAtividadeRequest req, String emailAutenticado) {
		return gravar(req, emailAutenticado, id);
	}

	private Resultado gravar(CriarAtividadeRequest req, String emailAutenticado, Long idParaEditar) {
		if (req == null)
			throw new IllegalArgumentException("Envie os dados da atividade.");

		Professor professor = exigirProfessor(emailAutenticado);

		boolean publicar;
		if ("Ativa".equalsIgnoreCase(req.status()))
			publicar = true;
		else if ("Rascunho".equalsIgnoreCase(req.status()))
			publicar = false;
		else
			throw new IllegalArgumentException("Status inválido: use Rascunho ou Ativa.");

		TipoAtividade tipo = switch (texto(req.tipo()).toLowerCase(Locale.ROOT)) {
		case "quiz" -> TipoAtividade.QUIZ;
		case "memoria" -> TipoAtividade.JOGO_DA_MEMORIA;
		case "cruzadas" -> TipoAtividade.CRUZADINHA;
		case "leitura" -> TipoAtividade.LEITURA_GUIADA;
		default -> throw new IllegalArgumentException("Tipo de atividade inválido.");
		};

		String nome = limitado(req.titulo(), 255, "O título", true);
		String descricao = limitado(req.instrucoes(), 255, "As instruções", false);
		if (publicar && req.prazo() == null)
			throw new IllegalArgumentException("Informe o prazo de entrega.");
		DatasAgendamento.validar(req.prazo());

		Set<Long> ids = new HashSet<>(req.alunos() == null ? List.of() : req.alunos());
		if (ids.size() > 500 || ids.contains(null))
			throw new IllegalArgumentException("Lista de alunos inválida.");
		if (publicar && ids.isEmpty())
			throw new IllegalArgumentException("Selecione pelo menos um aluno.");

		// Verifique permissão com o serviço do projeto ANTES de associar os alunos.
		// Não confie no ID fornecido pelo navegador.
		if (!ids.isEmpty()) {
			Set<Long> permitidos = new HashSet<>();
			List<Usuario> alunosAutorizados = professorService.buscarAlunosTurma(professor.getId());
			for (Usuario aluno : alunosAutorizados) {
				permitidos.add(aluno.getId());
			}
			if (!permitidos.containsAll(ids)) {
				throw new ResponseStatusException(HttpStatus.FORBIDDEN,
						"Você só pode enviar atividades aos alunos das suas turmas.");
			}
		}

		// Validar o conteúdo inteiro antes de começar a gravação.
		switch (tipo) {
		case QUIZ -> validarQuiz(req.perguntas(), publicar);
		case JOGO_DA_MEMORIA -> validarMemoria(req.pares(), publicar);
		case CRUZADINHA -> validarPalavras(req.palavras(), publicar);
		case LEITURA_GUIADA -> {
			validarLeitura(req, publicar);
			if (req.perguntas() != null) {
				validarQuiz(req.perguntas(), false);
			}
		}
		}

		Atividade atividade;
		LeituraGuiada leituraExistente = null;
		if (idParaEditar == null) {
			atividade = new Atividade();
		} else {
			atividade = buscarAtividade(idParaEditar, LockModeType.PESSIMISTIC_WRITE);
			if (!pertenceAoAutor(atividade, professor)) {
				throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não pode editar essa atividade.");
			}
			if (atividade.getStatus() != StatusAtividade.NAO_VINCULADO) {
				throw new IllegalArgumentException(
						"A edição desta rota é exclusiva de rascunhos ainda não publicados.");
			}
			if (atividade.getTipoAtividade() == TipoAtividade.LEITURA_GUIADA && tipo == TipoAtividade.LEITURA_GUIADA) {
				leituraExistente = em.find(LeituraGuiada.class, idParaEditar);
			} else {
				// @MapsId exige descarregar a exclusão antes de inserir o novo conteúdo.
				removerConteudo(atividade);
			}
		}
		atividade.setNome(nome);
		atividade.setDescricao(descricao);
		atividade.setPrazo(req.prazo());
		atividade.setTipoAtividade(tipo);
		atividade.setProfessor(professor);
		// O enum existente não tem RASCUNHO: NAO_VINCULADO é o estado reservado.
		atividade.setStatus(publicar ? StatusAtividade.NAO_ACESSADO : StatusAtividade.NAO_VINCULADO);

		// Guardar seleção de rascunhos em tabela própria, sem atribuir aos alunos.
		atividade.getDestinatariosRascunho().clear();
		if (!publicar)
			atividade.getDestinatariosRascunho().addAll(ids);
		atividade.getAlunos().clear();
		if (publicar)
			for (Long id : ids) {
				Aluno aluno = em.find(Aluno.class, id);
				if (aluno == null)
					throw new IllegalArgumentException("Aluno não encontrado: " + id);
				atividade.getAlunos().add(aluno);
			}

		atividadeRepository.saveAndFlush(atividade); // id necessário ao @MapsId
		switch (tipo) {
		case QUIZ -> salvarQuiz(atividade, req.perguntas());
		case JOGO_DA_MEMORIA -> salvarMemoria(atividade, req.pares());
		case CRUZADINHA -> salvarCruzadinha(atividade, req.palavras());
		case LEITURA_GUIADA -> salvarLeitura(atividade, req, leituraExistente);
		}
		em.flush();
		if (publicar)
			notificacaoService.notificarNovaAtividade(atividade);
		return new Resultado(atividade.getId(), publicar ? "Ativa" : "Rascunho",
				publicar ? "Atividade publicada e atribuída aos alunos."
						: "Rascunho salvo. Você pode reabri-lo para editar ou publicar.");
	}

	private Professor exigirProfessor(String email) {
		if (!(usuarioService.getByEmail(email) instanceof Professor professor)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Somente professores podem criar ou editar atividades.");
		}
		return professor;
	}

	private boolean pertenceAoAutor(Atividade atividade, Usuario autor) {
		if (autor instanceof Professor professor) {
			return atividade.getProfessor() != null && atividade.getProfessor().getId().equals(professor.getId())
					&& atividade.getPsicopedagogo() == null;
		}
		if (autor instanceof Psicopedagogo psicopedagogo) {
			return atividade.getPsicopedagogo() != null
					&& atividade.getPsicopedagogo().getId().equals(psicopedagogo.getId())
					&& atividade.getProfessor() == null;
		}
		return false;
	}

	private void salvarQuiz(Atividade a, List<PerguntaInput> itens) {
		Quiz quiz = new Quiz();
		quiz.setAtividade(a);
		if (itens != null)
			for (PerguntaInput item : itens) {
				if (item == null)
					continue;
				Pergunta pergunta = new Pergunta();
				pergunta.setEnunciado(texto(item.pergunta()));
				List<String> opcoes = item.opcoes() == null ? List.of() : item.opcoes();
				for (int i = 0; i < opcoes.size(); i++) {
					switch (i) {
					case 0 -> pergunta.setAlternativa1(texto(opcoes.get(i)));
					case 1 -> pergunta.setAlternativa2(texto(opcoes.get(i)));
					case 2 -> pergunta.setAlternativa3(texto(opcoes.get(i)));
					case 3 -> pergunta.setAlternativa4(texto(opcoes.get(i)));
					case 4 -> pergunta.setAlternativa5(texto(opcoes.get(i)));
					default -> throw new IllegalArgumentException("Máximo de 5 alternativas por pergunta.");
					}
				}
				// Editor envia base 0; entidade usa alternativas numeradas de 1 a 5.
				int indice = item.correta() == null ? -1 : item.correta();
				pergunta.setAlternativaCorreta(indice >= 0 && indice < opcoes.size() ? indice + 1 : 0);
				quiz.addPergunta(pergunta);
			}
		em.persist(quiz); // cascade=ALL grava Pergunta
	}

	private void salvarMemoria(Atividade a, List<ParInput> itens) {
		JogoMemoria jogo = new JogoMemoria();
		jogo.setAtividade(a);
		if (itens != null)
			for (ParInput par : itens) {
				if (par != null)
					jogo.addPar(new ParCarta(texto(par.termo()), texto(par.significado())));
			}
		em.persist(jogo); // cascade=ALL grava ParCarta
	}

	private void salvarCruzadinha(Atividade a, List<PalavraInput> itens) {
		Cruzadinha cruzadinha = new Cruzadinha();
		cruzadinha.setAtividade(a);
		List<MontadorCruzadinha.Entrada> palavras = new ArrayList<>();
		if (itens != null)
			for (PalavraInput item : itens) {
				if (item == null)
					continue;
				String palavra = normalizarPalavra(item.palavra());
				if (!palavra.isEmpty())
					palavras.add(new MontadorCruzadinha.Entrada(palavra, texto(item.dica())));
			}
		if (palavras.size() >= 2 && palavras.stream().allMatch(i -> i.palavra().matches("[A-Z]{2,16}"))) {
			try {
				MontadorCruzadinha.Resultado grade = MontadorCruzadinha.montar(palavras);
				cruzadinha.setLinhas(grade.linhas());
				cruzadinha.setColunas(grade.colunas());
				for (MontadorCruzadinha.Posicao pos : grade.palavras()) {
					PalavraCruzada p = new PalavraCruzada();
					p.setResposta(pos.palavra());
					p.setDica(pos.dica());
					p.setLinha(pos.linha());
					p.setColuna(pos.coluna());
					p.setDirecao(pos.direcao());
					cruzadinha.addPalavra(p);
				}
			} catch (IllegalArgumentException ex) {
				if (a.getStatus() != StatusAtividade.NAO_VINCULADO)
					throw ex;
				posicionarSemCruzamentos(cruzadinha, palavras); // Permite rascunho incompleto.
			}
		} else {
			if (a.getStatus() != StatusAtividade.NAO_VINCULADO) {
				throw new IllegalArgumentException(
						"Para publicar, informe ao menos duas palavras válidas com cruzamentos.");
			}
			posicionarSemCruzamentos(cruzadinha, palavras);
		}
		em.persist(cruzadinha);
	}

	private void posicionarSemCruzamentos(Cruzadinha grade, List<MontadorCruzadinha.Entrada> entradas) {
		int maior = 0;
		for (MontadorCruzadinha.Entrada e : entradas) {
			PalavraCruzada p = new PalavraCruzada();
			p.setResposta(e.palavra());
			p.setDica(e.dica());
			p.setLinha(grade.getPalavraCruzada().size() * 2);
			p.setColuna(0);
			p.setDirecao(Direcao.HORIZONTAL);
			grade.addPalavra(p);
			maior = Math.max(maior, e.palavra().length());
		}
		grade.setLinhas(entradas.isEmpty() ? 0 : entradas.size() * 2 - 1);
		grade.setColunas(maior);
	}

    @Transactional
    public void excluirRascunho(Long id, String email) {
        Professor autor = exigirProfessor(email);
        Atividade a = buscarAtividade(id, LockModeType.PESSIMISTIC_WRITE);
        if (!pertenceAoAutor(a, autor)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Atividade de outro professor.");
        if (a.getStatus() != StatusAtividade.NAO_VINCULADO) throw new IllegalArgumentException("Somente rascunhos podem ser excluídos nesta tela.");
        MidiaAtividade midia = em.find(MidiaAtividade.class,id);
        if(midia != null) em.remove(midia);
        removerConteudo(a);
        atividadeRepository.delete(a);
    }

    @Transactional
    public void salvarMidia(Long id, MultipartFile arquivo, String email) throws IOException {
        Professor autor = exigirProfessor(email);
        Atividade a = buscarAtividade(id, LockModeType.PESSIMISTIC_WRITE);
        if (!pertenceAoAutor(a, autor) || a.getStatus()!=StatusAtividade.NAO_VINCULADO)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Somente o autor pode alterar a mídia do rascunho.");
        if(arquivo.isEmpty() || arquivo.getSize()>5*1024*1024) throw new IllegalArgumentException("Selecione um arquivo de até 5 MB.");
        byte[] b=arquivo.getBytes();
        String tipo=null;
        if(b.length>=8 && (b[0]&255)==137 && b[1]==80 && b[2]==78 && b[3]==71) tipo="image/png";
        else if(b.length>=3 && (b[0]&255)==255 && (b[1]&255)==216 && (b[2]&255)==255) tipo="image/jpeg";
        else if(b.length>=3 && ((b[0]==73 && b[1]==68 && b[2]==51)||((b[0]&255)==255 && (b[1]&224)==224))) tipo="audio/mpeg";
        else if(b.length>=12 && b[4]==102 && b[5]==116 && b[6]==121 && b[7]==112) tipo="video/mp4";
        if(tipo==null) throw new IllegalArgumentException("Use PNG, JPEG, MP3 ou MP4.");
        em.merge(new MidiaAtividade(id,tipo,b));
    }

    @Transactional(readOnly=true)
    public MidiaAtividade consultarMidia(Long id,String email) {
        Atividade a=buscarAtividade(id,LockModeType.NONE);
        Usuario u=usuarioService.getByEmail(email);
        if(!pertenceAoAutor(a,u) && !(u instanceof Aluno && a.isPublicada() && a.getAlunos().stream().anyMatch(x->x.getId().equals(u.getId()))))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Mídia indisponível.");
        MidiaAtividade m=em.find(MidiaAtividade.class,id);
        if(m==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Sem mídia.");
        return m;
    }

	private void removerConteudo(Atividade a) {
		Long id = a.getId();
		switch (a.getTipoAtividade()) {
		case QUIZ -> remover(Quiz.class, id);
		case JOGO_DA_MEMORIA -> remover(JogoMemoria.class, id);
		case CRUZADINHA -> remover(Cruzadinha.class, id);
		case LEITURA_GUIADA -> remover(LeituraGuiada.class, id);
		}
		em.flush();
	}

	private <T> void remover(Class<T> classe, Long id) {
		T anterior = em.find(classe, id);
		if (anterior != null)
			em.remove(anterior);
	}

	@Transactional(readOnly = true)
	public CriarAtividadeRequest buscarRascunho(Long id, String emailAutenticado) {
		Usuario usuario = usuarioService.getByEmail(emailAutenticado);
		if (!(usuario instanceof Professor) && !(usuario instanceof Psicopedagogo)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso exclusivo a professores e psicopedagogos.");
		}
		Atividade a = atividadeRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rascunho não encontrado."));
		if (!pertenceAoAutor(a, usuario)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rascunho de outro usuário.");
		}
		if (a.getStatus() != StatusAtividade.NAO_VINCULADO) {
			throw new IllegalArgumentException("A atividade já foi publicada e não pode ser editada nesta tela.");
		}
		String tipo = switch (a.getTipoAtividade()) {
		case QUIZ -> "quiz";
		case JOGO_DA_MEMORIA -> "memoria";
		case CRUZADINHA -> "cruzadas";
		case LEITURA_GUIADA -> "leitura";
		};
		List<PerguntaInput> perguntas = new ArrayList<>();
		List<ParInput> pares = new ArrayList<>();
		List<PalavraInput> palavras = new ArrayList<>();
		List<String> trechos = new ArrayList<>();
		List<PerguntaAbertaInput> perguntasAbertas = new ArrayList<>();
		boolean pdfAnexado = false;
		switch (a.getTipoAtividade()) {
		case QUIZ -> {
			Quiz quiz = em.find(Quiz.class, id);
			if (quiz != null)
				for (Pergunta p : quiz.getPerguntas().stream().sorted(java.util.Comparator.comparing(Pergunta::getId))
						.toList()) {
					List<String> opcoes = List.of(texto(p.getAlternativa1()), texto(p.getAlternativa2()),
							texto(p.getAlternativa3()), texto(p.getAlternativa4()), texto(p.getAlternativa5()));
					List<String> visiveis = new ArrayList<>(opcoes);
					while (visiveis.size() > 2 && visiveis.get(visiveis.size() - 1).isBlank())
						visiveis.remove(visiveis.size() - 1);
					perguntas.add(new PerguntaInput(texto(p.getEnunciado()), visiveis, p.getAlternativaCorreta() - 1));
				}
		}
		case JOGO_DA_MEMORIA -> {
			JogoMemoria jogo = em.find(JogoMemoria.class, id);
			if (jogo != null)
				for (ParCarta par : jogo.getPares())
					pares.add(new ParInput(par.getCartaA(), par.getCartaB()));
		}
		case CRUZADINHA -> {
			Cruzadinha grade = em.find(Cruzadinha.class, id);
			if (grade != null)
				for (PalavraCruzada p : grade.getPalavraCruzada())
					palavras.add(new PalavraInput(p.getResposta(), p.getDica()));
		}
		case LEITURA_GUIADA -> {
			LeituraGuiada leitura = em.find(LeituraGuiada.class, id);
			if (leitura != null) {
				pdfAnexado = leitura.getArquivoPdf() != null;
				for (TrechoLeitura trecho : leitura.getTrechos().stream()
						.sorted(java.util.Comparator.comparingInt(TrechoLeitura::getOrdem)).toList()) {
					int indice = trechos.size();
					trechos.add(trecho.getTexto());
					for (PerguntaLeitura pergunta : trecho.getPerguntas()) {
						perguntasAbertas.add(new PerguntaAbertaInput(indice, pergunta.getEnunciado(),
								pergunta.getRespostaEsperada(), pergunta.getCriterios()));
					}
				}
				for (PerguntaRascunhoLeitura pergunta : leitura.getPerguntasRascunho()) {
					perguntas.add(new PerguntaInput(pergunta.getEnunciado(), List.copyOf(pergunta.getOpcoes()),
							pergunta.getCorreta()));
				}
			}
		}
		}
		return new CriarAtividadeRequest(a.getNome(), a.getDescricao(), a.getPrazo(), tipo,
				new ArrayList<>(a.getDestinatariosRascunho()), perguntas, pares, palavras, trechos,
				perguntasAbertas, false, pdfAnexado, "Rascunho");
	}

	private void salvarLeitura(Atividade a, CriarAtividadeRequest req, LeituraGuiada existente) {
		LeituraGuiada leitura = existente == null ? new LeituraGuiada() : existente;
		leitura.setAtividade(a);
		leitura.getTrechos().clear();
		leitura.getPerguntasRascunho().clear();
		leitura.setMensagemErro(null);
		boolean publicada = a.getStatus() != StatusAtividade.NAO_VINCULADO;
		leitura.setStatus(publicada ? StatusLeitura.PUBLICADA : StatusLeitura.EM_REVISAO);
		leitura.setPerguntasPorTrecho(2);
		leitura.setNivelEscolar("ENSINO_MEDIO");

		if (req.trechos() != null) {
			for (String item : req.trechos()) {
				leitura.addTrecho(new TrechoLeitura(leitura.getTrechos().size(), texto(item)));
			}
			if (req.perguntasAbertas() != null) {
				for (PerguntaAbertaInput item : req.perguntasAbertas()) {
					var pergunta = new PerguntaLeitura(texto(item.enunciado()), texto(item.respostaEsperada()),
							texto(item.criterios()));
					pergunta.setAprovada(publicada);
					leitura.getTrechos().get(item.trecho()).addPergunta(pergunta);
				}
			}
		}
		if (req.perguntas() != null) {
			for (PerguntaInput item : req.perguntas()) {
				List<String> opcoes = item.opcoes() == null ? List.of() : item.opcoes().stream()
						.map(CriarAtividadeService::texto).toList();
				leitura.addPerguntaRascunho(texto(item.pergunta()), opcoes, item.correta());
			}
		}
		if (existente == null) {
			em.persist(leitura);
		}
	}

	@Transactional
	public void anexarPdf(Long id, MultipartFile arquivo, String emailAutenticado) {
		LeituraGuiada leitura = leituraDoAutor(id, exigirProfessor(emailAutenticado), LockModeType.PESSIMISTIC_WRITE);
		if (arquivo == null || arquivo.isEmpty() || arquivo.getSize() > 2 * 1024 * 1024)
			throw new IllegalArgumentException("Envie um PDF de até 2 MB.");
		Path destino = null;
		try (InputStream in = arquivo.getInputStream()) {
			byte[] cabecalho = in.readNBytes(5);
			if (!java.util.Arrays.equals(cabecalho, "%PDF-".getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
				throw new IllegalArgumentException("O arquivo não possui cabeçalho PDF válido.");
			Path pasta = pastaPdf();
			Files.createDirectories(pasta);
			destino = pasta.resolve(UUID.randomUUID() + ".pdf");
			try (OutputStream saida = Files.newOutputStream(destino, StandardOpenOption.CREATE_NEW)) {
				saida.write(cabecalho);
				in.transferTo(saida);
			}
			Path novoPdf = destino;
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					if (status != STATUS_COMMITTED) {
						apagarPdf(novoPdf);
					}
				}
			});
			leitura.setArquivoPdf(destino.toString());
		} catch (IOException | RuntimeException e) {
			apagarPdf(destino);
			if (e instanceof RuntimeException re)
				throw re;
			throw new IllegalStateException("Não foi possível guardar o arquivo PDF no servidor.", e);
		}
	}

	@Transactional(readOnly = true)
	public void autorizarLeituraRascunho(Long id, String email) {
		leituraDoAutor(id, exigirProfessor(email), LockModeType.NONE);
	}

	@Transactional(readOnly = true)
	public Path localizarPdf(Long id, String email) {
		String arquivo = leituraDoAutor(id, usuarioService.getByEmail(email), LockModeType.NONE).getArquivoPdf();
		if (arquivo != null) {
			Path caminho = Path.of(arquivo).toAbsolutePath().normalize();
			if (pastaPdf().equals(caminho.getParent()) && Files.isRegularFile(caminho)) {
				return caminho;
			}
		}
		throw new ResponseStatusException(HttpStatus.NOT_FOUND, "O rascunho não tem um PDF disponível.");
	}

	private LeituraGuiada leituraDoAutor(Long id, Usuario usuario, LockModeType bloqueio) {
		Atividade a = buscarAtividade(id, bloqueio);
		if (!pertenceAoAutor(a, usuario))
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não é autor desta atividade.");
		if (a.getStatus() != StatusAtividade.NAO_VINCULADO || a.getTipoAtividade() != TipoAtividade.LEITURA_GUIADA)
			throw new IllegalArgumentException("Esta operação exige um rascunho de Leitura Guiada.");
		LeituraGuiada leitura = em.find(LeituraGuiada.class, id);
		if (leitura == null)
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Conteúdo de Leitura Guiada não encontrado.");
		return leitura;
	}

	private Atividade buscarAtividade(Long id, LockModeType bloqueio) {
		Atividade atividade = em.find(Atividade.class, id, bloqueio);
		if (atividade == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Rascunho não encontrado.");
		}
		return atividade;
	}

	private Path pastaPdf() {
		return Path.of(pastaPdf).toAbsolutePath().normalize();
	}

	private static void apagarPdf(Path arquivo) {
		if (arquivo != null) {
			try {
				Files.deleteIfExists(arquivo);
			} catch (IOException ex) {
				arquivo.toFile().deleteOnExit();
			}
		}
	}

	private static void validarQuiz(List<PerguntaInput> itens, boolean publicar) {
		if (itens == null || itens.size() > 50 || (publicar && itens.isEmpty())) {
			throw new IllegalArgumentException("Quiz precisa de 1 a 50 perguntas para envio.");
		}
		for (PerguntaInput item : itens) {
			if (item == null)
				throw new IllegalArgumentException("Pergunta inválida.");
			limitado(item.pergunta(), 255, "O enunciado", publicar);
			List<String> opcoes = item.opcoes() == null ? List.of() : item.opcoes();
			if (opcoes.size() > 5 || (publicar && opcoes.size() < 2)) {
				throw new IllegalArgumentException("Cada pergunta deve ter de 2 a 5 alternativas.");
			}
			for (String opcao : opcoes)
				limitado(opcao, 255, "A alternativa", publicar);
			if (publicar && (item.correta() == null || item.correta() < 0 || item.correta() >= opcoes.size())) {
				throw new IllegalArgumentException("Marque uma alternativa correta em cada pergunta.");
			}
		}
	}

	private static void validarMemoria(List<ParInput> itens, boolean publicar) {
		if (itens == null || itens.size() > 50 || (publicar && itens.size() < 2)) {
			throw new IllegalArgumentException("Memória precisa de pelo menos 2 pares para envio.");
		}
		for (ParInput par : itens) {
			if (par == null)
				throw new IllegalArgumentException("Par de cartas inválido.");
			limitado(par.termo(), 255, "Carta A", publicar);
			limitado(par.significado(), 255, "Carta B", publicar);
		}
	}

	private static void validarPalavras(List<PalavraInput> itens, boolean publicar) {
		if (itens == null || itens.size() > 25 || (publicar && itens.size() < 2)) {
			throw new IllegalArgumentException("Cruzadinha precisa de pelo menos 2 palavras para envio.");
		}
		Set<String> unicas = new HashSet<>();
		for (PalavraInput p : itens) {
			if (p == null)
				throw new IllegalArgumentException("Palavra inválida.");
			String palavra = normalizarPalavra(p.palavra());
			if (publicar && (!palavra.matches("[A-Z]{2,16}") || !unicas.add(palavra))) {
				throw new IllegalArgumentException("Use palavras únicas de 2 a 16 letras, sem espaços ou números.");
			}
			limitado(p.dica(), 255, "A dica", publicar);
		}
	}

	private static void validarLeitura(CriarAtividadeRequest req, boolean publicar) {
		List<String> trechos = req.trechos() == null ? List.of() : req.trechos();
		List<PerguntaAbertaInput> perguntas = req.perguntasAbertas() == null ? List.of() : req.perguntasAbertas();
		if (trechos.size() > 100)
			throw new IllegalArgumentException("Limite de 100 trechos por leitura.");
		for (String trecho : trechos)
			limitado(trecho, 2000, "O trecho de leitura", publicar);
		if (perguntas.size() > 20)
			throw new IllegalArgumentException("Limite de 20 perguntas abertas por leitura.");
		for (PerguntaAbertaInput pergunta : perguntas) {
			if (pergunta == null || pergunta.trecho() == null || pergunta.trecho() < 0
					|| pergunta.trecho() >= trechos.size()) {
				throw new IllegalArgumentException("Cada pergunta aberta precisa estar vinculada a um trecho.");
			}
			limitado(pergunta.enunciado(), 255, "O enunciado", publicar);
			limitado(pergunta.respostaEsperada(), 255, "A resposta esperada", publicar);
			limitado(pergunta.criterios(), 255, "O critério de correção", publicar);
		}
		if (publicar && (perguntas.isEmpty() || !Boolean.TRUE.equals(req.leituraRevisada())))
			throw new IllegalArgumentException("Inclua perguntas abertas e confirme a revisão antes de publicar.");
	}

	private static String texto(String s) {
		return s == null ? "" : s.trim();
	}

	private static String limitado(String valor, int max, String campo, boolean obrigatorio) {
		String s = texto(valor);
		if (obrigatorio && s.isBlank())
			throw new IllegalArgumentException(campo + " é obrigatório(a).");
		if (s.length() > max)
			throw new IllegalArgumentException(
					campo + " excede " + max + " caracteres. É necessária ampliação da coluna no banco.");
		return s;
	}

	private static String normalizarPalavra(String s) {
		return Normalizer.normalize(texto(s), Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toUpperCase(Locale.ROOT);
	}
}
