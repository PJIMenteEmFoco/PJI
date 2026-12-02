package br.edu.ifsp.mef.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import br.edu.ifsp.mef.model.Turma;
import br.edu.ifsp.mef.model.Usuario;
import br.edu.ifsp.mef.repository.TurmaRepository;
import br.edu.ifsp.mef.service.ConviteService;
import br.edu.ifsp.mef.service.ConviteService.ConviteException;
import br.edu.ifsp.mef.service.UsuarioDetailsService;

@Controller
public class ProfessorTurmaConviteController {

	@Autowired
	UsuarioDetailsService usuarioDetailsService;
	@Autowired
	TurmaRepository turmaRepository;
	@Autowired
	ConviteService conviteService;

	@PostMapping("/professor/turmas/{id}/convites")
	public String convidarIntegrante(@PathVariable Long id, @RequestParam("email") String emailInformado,
			Authentication authentication, RedirectAttributes redirectAttributes) {
		if (authentication == null || !authentication.isAuthenticated()) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}

		Usuario professor = usuarioDetailsService.getByEmail(authentication.getName());
		if (professor == null || professor.getPerfil() == null
				|| !"PROFESSOR".equalsIgnoreCase(professor.getPerfil())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Apenas professores podem convidar integrantes.");
		}

		Turma turma = turmaRepository.buscarTurmaDoProfessor(id, professor.getId())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Turma não encontrada."));

		try {
			conviteService.enviarConvite(turma, emailInformado);
			redirectAttributes.addFlashAttribute("conviteSucesso", "Convite enviado para " + emailInformado.trim() + ".");
		} catch (ConviteException e) {
			redirectAttributes.addFlashAttribute("conviteErro", e.getMessage());
		}
		return "redirect:/professor/turmas/" + id;
	}
}
