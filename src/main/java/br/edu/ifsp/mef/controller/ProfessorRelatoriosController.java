package br.edu.ifsp.mef.controller;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.mef.model.Aluno;
import br.edu.ifsp.mef.model.Professor;
import br.edu.ifsp.mef.model.RelatorioProfessor;
import br.edu.ifsp.mef.model.Usuario;
import br.edu.ifsp.mef.repository.RelatorioProfessorRepository;
import br.edu.ifsp.mef.repository.TentativaAtividadeRepository;
import br.edu.ifsp.mef.service.ProfessorService;
import br.edu.ifsp.mef.service.UsuarioDetailsService;

@Controller
@RequestMapping("/professor/relatorios")
@Transactional(readOnly = true)
public class ProfessorRelatoriosController {

	private final UsuarioDetailsService usuarioService;
	private final ProfessorService professorService;
	private final TentativaAtividadeRepository tentativaRepository;
	private final RelatorioProfessorRepository relatorioRepository;

	public ProfessorRelatoriosController(UsuarioDetailsService usuarioService, ProfessorService professorService,
			TentativaAtividadeRepository tentativaRepository, RelatorioProfessorRepository relatorioRepository) {
		this.usuarioService = usuarioService;
		this.professorService = professorService;
		this.tentativaRepository = tentativaRepository;
		this.relatorioRepository = relatorioRepository;
	}

	@GetMapping
	public String pagina(Authentication authentication, @RequestParam(name = "aluno", required = false) Long alunoId,
			Model model) {
		preencherAlunos(model, alunosVinculados(exigirProfessor(authentication)), alunoId);
		return "professor/relatorios";
	}

	@GetMapping(value = "/dados", produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseBody
	public List<RelatorioDto> listar(Authentication authentication,
			@RequestParam(name = "aluno", required = false) Long alunoId) {
		Professor professor = exigirProfessor(authentication);
		List<Long> alunoIds = alunosVinculados(professor).stream().map(Aluno::getId)
				.filter(id -> alunoId == null || alunoId.equals(id)).toList();
		if (alunoIds.isEmpty()) {
			return List.of();
		}

		List<RelatorioDto> relatorios = new ArrayList<>();
		tentativaRepository.findByAluno_IdInOrderByFinalizadaEmDescIdDesc(alunoIds).stream()
				.map(RelatorioDto::daTentativa).forEach(relatorios::add);
		relatorioRepository.findByProfessor_IdAndAluno_IdInOrderByDataCriacaoDescIdDesc(professor.getId(), alunoIds)
				.stream().map(relatorio -> paraResumo(relatorio, professor)).forEach(relatorios::add);
		relatorios.sort(Comparator.comparing(RelatorioDto::finishedAt,
				Comparator.nullsLast(Comparator.reverseOrder())));
		return relatorios;
	}

	@GetMapping("/escrever")
	public String paginaEscrever(Authentication authentication,
			@RequestParam(name = "aluno", required = false) Long alunoId, Model model) {
		preencherAlunos(model, alunosVinculados(exigirProfessor(authentication)), alunoId);
		model.addAttribute("modoRelatorio", "criar");
		return "professor/escrever-relatorio";
	}

	@GetMapping("/manuais/{id}/editar")
	public String paginaEditar(@PathVariable("id") Long id, Authentication authentication, Model model) {
		Professor professor = exigirProfessor(authentication);
		RelatorioProfessor relatorio = buscarRelatorio(id, professor);
		List<Aluno> alunos = alunosVinculados(professor);
		Long alunoId = relatorio.getAluno().getId();
		exigirAluno(alunos, alunoId);
		preencherAlunos(model, alunos, alunoId);
		model.addAttribute("modoRelatorio", "editar");
		model.addAttribute("relatorioId", id);
		return "professor/editar-relatorio";
	}

	@GetMapping(value = "/manuais/{id}/dados", produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseBody
	public RelatorioManualDto consultar(@PathVariable("id") Long id, Authentication authentication) {
		Professor professor = exigirProfessor(authentication);
		RelatorioProfessor relatorio = buscarRelatorio(id, professor);
		Aluno aluno = exigirAluno(alunosVinculados(professor), relatorio.getAluno().getId());
		return new RelatorioManualDto(id, aluno.getId(), aluno.getNome(), relatorio.getTitulo(),
				relatorio.getObservacoes(), relatorio.getEstrategias(), relatorio.getProximosPassos());
	}

	@PostMapping(value = "/manuais", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseBody
	@Transactional
	public Map<String, Object> criar(@RequestBody RelatorioManualRequest request, Authentication authentication) {
		Professor professor = exigirProfessor(authentication);
		Aluno aluno = exigirAluno(alunosVinculados(professor), request.alunoId());
		RelatorioProfessor relatorio = new RelatorioProfessor(professor, aluno);
		aplicarConteudo(relatorio, request);
		RelatorioProfessor salvo = relatorioRepository.save(relatorio);
		return Map.of("sucesso", true, "id", salvo.getId(), "alunoId", aluno.getId());
	}

	@PutMapping(value = "/manuais/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseBody
	@Transactional
	public Map<String, Object> atualizar(@PathVariable("id") Long id, @RequestBody RelatorioManualRequest request,
			Authentication authentication) {
		Professor professor = exigirProfessor(authentication);
		RelatorioProfessor relatorio = buscarRelatorio(id, professor);
		Aluno aluno = exigirAluno(alunosVinculados(professor), relatorio.getAluno().getId());
		if (!aluno.getId().equals(request.alunoId())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"O aluno de um relatório existente não pode ser alterado.");
		}
		aplicarConteudo(relatorio, request);
		return Map.of("sucesso", true, "id", relatorio.getId(), "alunoId", aluno.getId());
	}

	private Professor exigirProfessor(Authentication authentication) {
		if (authentication == null || !authentication.isAuthenticated()) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Faça login para acessar os relatórios.");
		}
		Usuario usuario = usuarioService.getByEmail(authentication.getName());
		if (!(usuario instanceof Professor professor) || !"PROFESSOR".equalsIgnoreCase(usuario.getPerfil())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso exclusivo aos professores.");
		}
		return professor;
	}

	private List<Aluno> alunosVinculados(Professor professor) {
		return professorService.buscarAlunosTurma(professor.getId()).stream().filter(Aluno.class::isInstance)
				.map(Aluno.class::cast).sorted(Comparator.comparing(Aluno::getNome, String.CASE_INSENSITIVE_ORDER))
				.toList();
	}

	private Aluno exigirAluno(List<Aluno> alunos, Long alunoId) {
		if (alunoId == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecione um aluno.");
		}
		return alunos.stream().filter(aluno -> aluno.getId().equals(alunoId)).findFirst()
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
						"Aluno não encontrado nas suas turmas."));
	}

	private void preencherAlunos(Model model, List<Aluno> alunos, Long alunoId) {
		model.addAttribute("alunos", alunos);
		boolean vinculado = alunos.stream().anyMatch(aluno -> aluno.getId().equals(alunoId));
		model.addAttribute("alunoSelecionadoId", vinculado ? alunoId : null);
	}

	private RelatorioProfessor buscarRelatorio(Long id, Professor professor) {
		return relatorioRepository.findByIdAndProfessor_Id(id, professor.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Relatório não encontrado."));
	}

	private void aplicarConteudo(RelatorioProfessor relatorio, RelatorioManualRequest request) {
		String titulo = request.titulo() == null ? "" : request.titulo().trim();
		String observacoes = request.observacoes() == null ? "" : request.observacoes().trim();
		String estrategias = request.estrategias() == null ? "" : request.estrategias().trim();
		String proximosPassos = request.proximosPassos() == null ? "" : request.proximosPassos().trim();
		if (titulo.isBlank() || observacoes.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Preencha o título e as observações.");
		}
		if (titulo.length() > 160 || observacoes.length() > 20000 || estrategias.length() > 20000
				|| proximosPassos.length() > 20000) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Um dos campos excede o limite permitido.");
		}
		relatorio.atualizarConteudo(titulo, observacoes, estrategias, proximosPassos);
	}

	private RelatorioDto paraResumo(RelatorioProfessor relatorio, Professor professor) {
		Aluno aluno = relatorio.getAluno();
		return new RelatorioDto("manual-" + relatorio.getId(), "manual", relatorio.getId(), aluno.getId(),
				aluno.getNome(), relatorio.getTitulo(), relatorio.getDataCriacao(), relatorio.getDataAtualizacao(),
				professor.getNome(), "", null, null, null, null, null, relatorio.getObservacoes(),
				relatorio.getEstrategias(), relatorio.getProximosPassos(), null);
	}

	public record RelatorioManualRequest(Long alunoId, String titulo, String observacoes, String estrategias,
			String proximosPassos) {
	}

	public record RelatorioManualDto(Long id, Long alunoId, String alunoNome, String titulo, String observacoes,
			String estrategias, String proximosPassos) {
	}
}
