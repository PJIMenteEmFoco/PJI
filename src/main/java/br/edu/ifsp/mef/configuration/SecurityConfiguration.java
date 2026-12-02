package br.edu.ifsp.mef.configuration;

import static br.edu.ifsp.mef.controller.LinkAcessoController.CAMINHO_CONVITE;
import static br.edu.ifsp.mef.controller.LinkAcessoController.TOKEN_PENDENTE;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import br.edu.ifsp.mef.model.Usuario;
import br.edu.ifsp.mef.model.UsuarioDetails;
import br.edu.ifsp.mef.repository.UsuarioRepository;
import jakarta.servlet.http.HttpSession;

import java.security.SecureRandom;

import org.springframework.boot.CommandLineRunner;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

	@Bean
	public SecurityFilterChain seguranca(HttpSecurity https) throws Exception {
		return https
				.authorizeHttpRequests((auth) -> auth
						.requestMatchers(HttpMethod.GET, CAMINHO_CONVITE + "{token}").permitAll()
						.requestMatchers("/login", "/cadastro", "/cadastrar", "/email-verificacao", "/codigo-verificacao", "/nova-senha", "/css/**", "/img/**", "/script/**", "/error")
						.permitAll().requestMatchers("/categoria/excluirContaPsico/**")
						.hasAnyRole("PSICOPEDAGOGO", "ADMIN").requestMatchers("/categoria/excluirContaProfessor/**")
						.hasAnyRole("PROFESSOR", "ADMIN").requestMatchers("/categoria/excluirContaAluno/**")
						.hasAnyRole("ALUNO", "PSICOPEDAGOGO", "ADMIN")
						.requestMatchers("/professor/tarefas/**").hasRole("PROFESSOR")
						.requestMatchers("/email/notificacaoAtividade", "/email/notificacaoConviteTurma").hasRole("PROFESSOR")
						.requestMatchers("/psicopedagogo/tarefas/nova", "/psicopedagogo/tarefas/{id}/editar").denyAll()
						.requestMatchers(HttpMethod.POST, "/psicopedagogo/tarefas/salvar",
								"/psicopedagogo/tarefas/{id}/pdf", "/psicopedagogo/tarefas/{id}/leitura/**").denyAll()
						.requestMatchers(HttpMethod.PUT, "/psicopedagogo/tarefas/{id}").denyAll()
						.anyRequest().authenticated())
				.formLogin(login -> login.loginPage("/login").successHandler(authenticationSuccessHandler())
						.failureUrl("/login?error").permitAll())
				.logout(sair -> sair.logoutSuccessUrl("/?logout").permitAll()).build();
	}

	@Bean
	CommandLineRunner criarAdmin(UsuarioRepository repoUsuario, PasswordEncoder encoder,
			@Value("${mef.admin.email:}") String emailAdmin,
			@Value("${mef.admin.senha:}") String senhaAdmin) {
		return args -> {
			String email = emailAdmin.strip();
			if (email.isEmpty() || senhaAdmin.isBlank()) {
				return;
			}
			if (repoUsuario.findByEmailIgnoreCase(email).isEmpty()) {
				Usuario user = new Usuario();
				user.setEmail(email);
				user.setNome("MEF");
				user.setSenha(encoder.encode(senhaAdmin));
				user.setTelefone("");
				user.setPerfil("ADMIN");
				user.setAtivado(true);
				repoUsuario.save(user);
			}
		};
	};

	@Bean
	public AuthenticationSuccessHandler authenticationSuccessHandler() {
		return (request, response, authentication) -> {
			HttpSession session = request.getSession(false);
			if (session != null && session.getAttribute(TOKEN_PENDENTE) instanceof String token) {
				session.removeAttribute(TOKEN_PENDENTE);
				response.sendRedirect(request.getContextPath() + CAMINHO_CONVITE + token);
				return;
			}
			Object principal = authentication.getPrincipal();
			String redirectUrl = "/dashboard";

			if (principal instanceof UsuarioDetails usuarioDetails) {
				String perfil = usuarioDetails.getUsuario().getPerfil();
				if ("ALUNO".equals(perfil)) {
					redirectUrl = "/aluno/dashboard";
				} else if ("PROFESSOR".equals(perfil)) {
					redirectUrl = "/professor/dashboard";
				} else if ("PSICOPEDAGOGO".equals(perfil)) {
					redirectUrl = "/psicopedagogo/dashboard";
				}
			}

			response.sendRedirect(redirectUrl);
		};
	}

	@Bean
	public PasswordEncoder encoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public SecureRandom secureRandom() {
		return new SecureRandom();
	}

}
