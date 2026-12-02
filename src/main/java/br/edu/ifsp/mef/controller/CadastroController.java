package br.edu.ifsp.mef.controller;

import java.beans.PropertyEditorSupport;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import br.edu.ifsp.mef.model.Usuario;
import br.edu.ifsp.mef.service.UsuarioDetailsService;

@Controller
public class CadastroController {
	private final UsuarioDetailsService usuarioDetailsService;
	private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT)
			.withResolverStyle(ResolverStyle.STRICT);

	public CadastroController(UsuarioDetailsService usuarioDetailsService) {
		this.usuarioDetailsService = usuarioDetailsService;
	}

	@InitBinder("usuario")
	void configurarCadastro(WebDataBinder binder) {
		binder.setAllowedFields("nome", "email", "senha", "telefone", "perfil", "dataNascimento");
		binder.registerCustomEditor(LocalDate.class, "dataNascimento", new PropertyEditorSupport() {
			@Override
			public void setAsText(String texto) {
				setValue(texto == null || texto.isBlank() ? null : LocalDate.parse(texto.trim(), FORMATO_DATA));
			}

			@Override
			public String getAsText() {
				return getValue() instanceof LocalDate data ? data.format(FORMATO_DATA) : "";
			}
		});
	}
	
	@GetMapping("/cadastro")
	public String cadastro(@ModelAttribute("usuario") Usuario usuario) {
	    return "cadastro";
	}
	
	@PostMapping("/cadastrar")
	public String postCadastro(@ModelAttribute("usuario") Usuario usuario, BindingResult erros,
			@RequestParam(value = "comprovante", required = false) MultipartFile comprovante,
			Model model, RedirectAttributes redirect) {
		if (erros.hasErrors() || usuario.getDataNascimento() == null
				|| usuario.getDataNascimento().isAfter(LocalDate.now())) {
			return erroCadastro(usuario, model, "Informe uma data de nascimento válida no formato dd/mm/aaaa.");
		}
		try {
			boolean cadastrado = usuarioDetailsService.cadastrarUsuario(usuario, usuario.getPerfil(), comprovante);
			if (!cadastrado)
				return erroCadastro(usuario, model, "Este e-mail já está cadastrado. Entre na sua conta ou use outro e-mail.");
		} catch (IllegalArgumentException e) {
			return erroCadastro(usuario, model, e.getMessage());
		} catch (DataAccessException | IllegalStateException e) {
			return erroCadastro(usuario, model, "Não foi possível concluir o cadastro. Tente novamente.");
		}
		redirect.addFlashAttribute("sucessoCadastro", true);
		return "redirect:/login";
	}

	private String erroCadastro(Usuario usuario, Model model, String mensagem) {
		usuario.setSenha(null);
		model.addAttribute("erroCadastro", mensagem);
		return "cadastro";
	}
}
