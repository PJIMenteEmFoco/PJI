package br.edu.ifsp.mef.controller;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import br.edu.ifsp.mef.model.TentativaAtividade;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import br.edu.ifsp.mef.model.Aluno;
import br.edu.ifsp.mef.model.Atividade;
import br.edu.ifsp.mef.model.Calendario;
import br.edu.ifsp.mef.model.Evento;
import br.edu.ifsp.mef.model.Feriado;
import br.edu.ifsp.mef.model.TipoAtividade;
import br.edu.ifsp.mef.model.Usuario;
import br.edu.ifsp.mef.model.UsuarioDetails;
import br.edu.ifsp.mef.repository.TentativaAtividadeRepository;
import br.edu.ifsp.mef.service.AlunoService;
import br.edu.ifsp.mef.service.CalendarioService;
import br.edu.ifsp.mef.service.ExecucaoAtividadeService;
import br.edu.ifsp.mef.service.ExecucaoAtividadeService.AtividadeDoAluno;
import br.edu.ifsp.mef.service.FeriadoService;

@Controller
public class AlunoViewController {

	@Autowired
	AlunoService alunoService;
	@Autowired
	ExecucaoAtividadeService execucaoAtividadeService;
	@Autowired
	CalendarioService calendarioService;
	@Autowired
	FeriadoService feriadoService;
	@Autowired
	TentativaAtividadeRepository tentativaAtividadeRepository;

	@GetMapping("/aluno/dashboard")
	public String dashboard(Model model, Authentication authentication) {
		String emailLogado = authentication.getName();
		Usuario aluno = alunoService.getByEmail(emailLogado);
		List<AtividadeDoAluno> atividades = execucaoAtividadeService.listarAtividadesDoAluno(aluno.getId());
		List<Atividade> pendentes = new ArrayList<>();
		List<Atividade> atrasadas = new ArrayList<>();
		List<Atividade> concluidas = new ArrayList<>();
		for (AtividadeDoAluno item : atividades) {
			if (item.concluida()) {
				concluidas.add(item.atividade());
			} else if (item.atrasada()) {
				atrasadas.add(item.atividade());
			} else {
				pendentes.add(item.atividade());
			}
		}
		model.addAttribute("atividadesPendentes", pendentes);
		model.addAttribute("atividadesAtrasadas", atrasadas);
		model.addAttribute("atividadesConcluidas", concluidas);
		model.addAttribute("metaConcluidas", concluidas.size());
		model.addAttribute("metaTotal", atividades.size());
		model.addAttribute("metaPorcentagem",
				atividades.isEmpty() ? 0 : Math.round(concluidas.size() * 100.0 / atividades.size()));
		model.addAttribute("metaMensagem", "Seu progresso é atualizado conforme as atividades são concluídas.");

		return "aluno/dashboard_aluno";
	}

	@GetMapping("/aluno/tarefas")
	public String tarefas() {
		return "aluno/tarefas_aluno";
	}

	/*@GetMapping("/aluno/atividade/executar")
	public String executarAtividade(@RequestParam(required = false) Long id, Authentication authentication,
			Model model) {
		if (id != null) {
			Long usuarioId = ((UsuarioDetails) authentication.getPrincipal()).getId();
			alunoService.buscarAtividades(usuarioId).stream().filter(a -> id.equals(a.getId())).findFirst()
					.ifPresent(a -> model.addAttribute("atividade", a));
		}
		return "aluno/executar_atividade";
	}
*/
	@GetMapping("/aluno/desempenho")
	@Transactional(readOnly = true)
	public String relatorioDesempenho(@RequestParam(name = "tentativaId", required = false) Long tentativaId,
			Authentication authentication, Model model) {
		if (authentication == null || !authentication.isAuthenticated()
				|| "anonymousUser".equals(String.valueOf(authentication.getPrincipal()))) {
			return "redirect:/login";
		}
		if (!(authentication.getPrincipal() instanceof UsuarioDetails detalhes)
				|| !(detalhes.getUsuario() instanceof Aluno aluno)) {
			return "redirect:/aluno/tarefas";
		}
		if (tentativaId == null || tentativaId <= 0) {
			return "redirect:/aluno/tarefas";
		}

		TentativaAtividade tentativa = tentativaAtividadeRepository.buscarTentativaDoAluno(tentativaId, aluno.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
						"Resultado não encontrado para este aluno."));

		int percentual = tentativa.getPercentual();
		int segundos = Math.max(0, tentativa.getSegundos());
		String tempoFormatado = String.format(java.util.Locale.ROOT, "%02d:%02d", segundos / 60, segundos % 60);
		String primeiroNome = detalhes.getPrimeiroNome();

		model.addAttribute("tituloResultado", "Atividade concluída, " + primeiroNome + "!");
		model.addAttribute("nomeAtividade", tentativa.getAtividade().getNome());
		model.addAttribute("pontuacao", percentual + "%");
		model.addAttribute("tempoGasto", tempoFormatado);
		model.addAttribute("xpGanho", tentativa.getXpRecebido() + " XP");
		model.addAttribute("atividadeId", tentativa.getAtividade().getId());
		if (tentativa.getAtividade().getTipoAtividade() == TipoAtividade.LEITURA_GUIADA) {
			model.addAttribute("avaliacoesLeitura", List.copyOf(tentativa.getAvaliacoesLeitura()));
		}
		return "aluno/relatorio_desempenho";
	}

	@GetMapping("/aluno/calendario")
	public String calendario(Authentication authentication, Model model) {
		UsuarioDetails usuarioLogado = (UsuarioDetails) authentication.getPrincipal();
		Aluno aluno = (Aluno) usuarioLogado.getUsuario();

		Calendario calendario = calendarioService.buscarOpcionalPorAluno(aluno)
				.orElseGet(() -> calendarioService.criarCalendario(aluno));
		List<Atividade> atividadesDoAluno = alunoService.buscarAtividades(usuarioLogado.getId());
		List<Evento> eventosCalendario = calendarioService.listarEventos(calendario.getId());

		int anoAtual = LocalDate.now().getYear();
		List<Feriado> feriados;
		try {
			feriados = feriadoService.buscarOuSincronizarAno(anoAtual);
		} catch (RuntimeException exception) {
			feriados = feriadoService.buscarEntre(LocalDate.of(anoAtual, 1, 1), LocalDate.of(anoAtual, 12, 31));
		}

		model.addAttribute("calendario", calendario);
		model.addAttribute("calendarioId", calendario.getId());
		model.addAttribute("eventosCalendario", eventosCalendario);
		model.addAttribute("atividadesDoAluno", atividadesDoAluno);
		model.addAttribute("feriados", feriados);
		return "aluno/calendario_aluno";
	}

	@GetMapping("/aluno/chat")
	public String chat(Authentication authentication, Model model) {
		UsuarioDetails aluno = (UsuarioDetails) authentication.getPrincipal();
		List<Usuario> contatos = alunoService.buscarContatosChat(aluno.getId());
		model.addAttribute("usuarioLogadoId", aluno.getId());
		model.addAttribute("contatos", contatos);
		model.addAttribute("usuarioLogado", aluno);

		return "aluno/chatAluno";
	}

	@GetMapping("/aluno/atividade/executar")
	public String executarAtividade(@RequestParam(required = false) Long id) {
		if (id == null || id <= 0) {
			return "redirect:/aluno/tarefas";
		}
		return "redirect:/aluno/tarefas/" + id + "/executar";
	}

	@GetMapping("/aluno/configuracoes")
	public String configuracoes() {
		return "aluno/configuracoes_aluno";
	}
}
