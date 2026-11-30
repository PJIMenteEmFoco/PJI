package br.edu.ifsp.mef.controller;

import br.edu.ifsp.mef.model.CriarAtividadeRequest;
import br.edu.ifsp.mef.model.Psicopedagogo;
import br.edu.ifsp.mef.model.Usuario;
import br.edu.ifsp.mef.service.CriarAtividadeService;
import br.edu.ifsp.mef.service.UsuarioDetailsService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@Controller
public class PsicopedagogoAtividadeCriacaoController {

	private final CriarAtividadeService criacao;
	private final UsuarioDetailsService usuarioService;

	public PsicopedagogoAtividadeCriacaoController(CriarAtividadeService criacao, UsuarioDetailsService usuarioService) {
		this.criacao = criacao;
		this.usuarioService = usuarioService;
	}

	@GetMapping(value = "/psicopedagogo/tarefas/{id}/dados", produces = MediaType.APPLICATION_JSON_VALUE)
	@ResponseBody
	public CriarAtividadeRequest dados(@PathVariable Long id, Authentication auth) {
		exigirPsicopedagogo(auth);
		return criacao.buscarRascunho(id, auth.getName());
	}

	private void exigirPsicopedagogo(Authentication auth) {
		if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(String.valueOf(auth.getPrincipal()))) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Faça login para continuar.");
		}
		Usuario usuario = usuarioService.getByEmail(auth.getName());
		if (!(usuario instanceof Psicopedagogo)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso exclusivo a psicopedagogos.");
		}
	}

	@ExceptionHandler(IllegalArgumentException.class)
	@ResponseBody
	public ResponseEntity<Map<String, Object>> entradaInvalida(IllegalArgumentException e) {
		return ResponseEntity.badRequest().body(Map.of("sucesso", false, "mensagem",
				e.getMessage() == null ? "Os dados informados são inválidos." : e.getMessage()));
	}
}
