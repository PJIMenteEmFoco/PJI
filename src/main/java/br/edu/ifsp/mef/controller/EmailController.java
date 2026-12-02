package br.edu.ifsp.mef.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import br.edu.ifsp.mef.model.Turma;
import br.edu.ifsp.mef.model.Usuario;
import br.edu.ifsp.mef.model.UsuarioDetails;
import br.edu.ifsp.mef.service.ConviteService;
import br.edu.ifsp.mef.service.ConviteService.ConviteException;
import br.edu.ifsp.mef.service.EmailService;
import br.edu.ifsp.mef.service.NotificacaoService;
import br.edu.ifsp.mef.service.ProfessorService;

@Controller
@RequestMapping(value = "/email")
public class EmailController {

	@Autowired
	EmailService emailService;
	@Autowired
	ProfessorService professorService;
	@Autowired
	ConviteService conviteService;
	@Autowired
	NotificacaoService notificacaoService;

	@GetMapping("/recuperacao")
	public String emailRecuperacao(@RequestParam("email") String email, @RequestParam("nome") String nome) {
		emailService.enviarCodigoRecuperacao(email, emailService.gerarCodigo(), nome);
		return "redirect:/";
	}
	
	@PostMapping("/verificar")
	public String verificar(@RequestParam String codigo, String email) {
		emailService.verificarCodigo(codigo, email);
	    return "redirect:/login";
	}
	
	@PostMapping("/notificacaoAtividade")
	public ResponseEntity<Void> notificarNovaAtividade(@RequestParam("email") String email,
			@AuthenticationPrincipal UsuarioDetails professor) {
		String endereco = email.trim();
		Usuario aluno = professorService.buscarAlunosTurma(professor.getId()).stream()
				.filter(usuario -> endereco.equalsIgnoreCase(usuario.getEmail()))
				.findFirst().orElse(null);
		if (aluno == null) {
			return ResponseEntity.notFound().build();
		}
		if (!notificacaoService.receberNotificacoes(aluno)) {
			return ResponseEntity.status(HttpStatus.CONFLICT).build();
		}
		try {
			emailService.envioNotificacaoAtividade(aluno.getEmail());
			return ResponseEntity.noContent().build();
		} catch (MailException e) {
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
		}
	}
	
	@PostMapping("/notificacaoConviteTurma")
	public ResponseEntity<Void> notificarConviteTurma(@RequestParam("email") String email,
			@RequestParam("idTurma") Long idTurma, @AuthenticationPrincipal UsuarioDetails professor) {
		Turma turma = professorService.buscarTurmaDoProfessor(idTurma, professor.getId()).orElse(null);
		if (turma == null) {
			return ResponseEntity.notFound().build();
		}
		try {
			conviteService.enviarConvite(turma, email);
			return ResponseEntity.noContent().build();
		} catch (ConviteException e) {
			if (e.getCause() instanceof MailException) {
				return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
			}
			return ResponseEntity.badRequest().build();
		}
	}
}
