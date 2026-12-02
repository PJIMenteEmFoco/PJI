package br.edu.ifsp.mef.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import br.edu.ifsp.mef.model.Aluno;
import br.edu.ifsp.mef.model.Professor;
import br.edu.ifsp.mef.model.Psicopedagogo;
import br.edu.ifsp.mef.model.Usuario;
import br.edu.ifsp.mef.model.UsuarioDetails;
import br.edu.ifsp.mef.repository.UsuarioRepository;

@Service
public class UsuarioDetailsService implements UserDetailsService {

	@Autowired
	UsuarioRepository usuarioRepository;
	@Autowired
	CalendarioService calendarioService;
	@Autowired
	PasswordEncoder encoder;
	@Autowired
	ComprovanteService comprovanteService;
	@Autowired
	JdbcTemplate jdbcTemplate;
	@Autowired
	NivelService nivelService;

	@Transactional
	public boolean cadastrarUsuario(Usuario usuario, String perfil) {
		return cadastrarUsuario(usuario, perfil, null);
	}

	@Transactional
	public boolean cadastrarUsuario(Usuario usuario, String perfil, MultipartFile comprovante) {
		if (perfil == null || !Set.of("ALUNO", "PROFESSOR", "PSICOPEDAGOGO").contains(perfil))
			throw new IllegalArgumentException("Selecione a função no cadastro.");
		if (usuario.getNome() == null || usuario.getNome().isBlank() || usuario.getEmail() == null
				|| usuario.getEmail().isBlank() || usuario.getSenha() == null || usuario.getSenha().isBlank()
				|| usuario.getTelefone() == null || usuario.getTelefone().isBlank())
			throw new IllegalArgumentException("Preencha todos os campos antes de continuar.");
		String email = usuario.getEmail().trim();
		// Serializa cadastros do mesmo endereço no PostgreSQL, inclusive entre instâncias da aplicação.
		jdbcTemplate.queryForObject("SELECT 1 FROM pg_advisory_xact_lock(hashtext(lower(?)))", Integer.class, email);

		Optional<Usuario> usuarioExistente = usuarioRepository.findByEmailIgnoreCase(email);

		if (usuarioExistente.isPresent()) {
			return false;
		}

		Usuario novoUsuario;

		switch (perfil) {
		case "ALUNO":
			Aluno aluno = new Aluno();
			aluno.setNivel(nivelService.nivelInicial());
			novoUsuario = aluno;
			break;

		case "PROFESSOR":
			novoUsuario = new Professor();
			break;

		case "PSICOPEDAGOGO":
			novoUsuario = new Psicopedagogo();
			break;

		default:
			throw new IllegalArgumentException("Perfil inválido");
		}

		novoUsuario.setNome(usuario.getNome());
		novoUsuario.setEmail(email);
		novoUsuario.setSenha(encoder.encode(usuario.getSenha()));
		novoUsuario.setTelefone(usuario.getTelefone());
		novoUsuario.setDataNascimento(usuario.getDataNascimento());
		novoUsuario.setPerfil(perfil);
		novoUsuario.setAtivado(true);
		if (novoUsuario instanceof Psicopedagogo psicopedagogo)
			psicopedagogo.setCaminhoComprovante(comprovanteService.guardar(comprovante));

		usuarioRepository.save(novoUsuario);
		if (perfil.equals("ALUNO")) {
			calendarioService.criarCalendario((Aluno) novoUsuario);
		}
		return true;
	}

	public boolean desativarConta(Long id) {
        Usuario usuario = getById(id);
        if (usuario == null) return false;
        usuario.setAtivado(false);
        usuarioRepository.save(usuario);
        return true;
    }

	public boolean alterarStatusUsuario(Long id) {
		try {
			Usuario user = getById(id);
			if (user == null) {
				return false;
			}
			user.setAtivado(!user.isAtivado());
			usuarioRepository.save(user);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	public Usuario getById(long id) {
		Optional<Usuario> byId = usuarioRepository.findById(id);
		if (byId.isEmpty()) {
			return null;
		}
		return byId.get();
	}

	public Usuario getByEmail(String email) {
		Optional<Usuario> byEmail = usuarioRepository.findByEmailIgnoreCase(email);
		if (byEmail.isEmpty()) {
			return null;
		}
		return byEmail.get();
	}

	public boolean atualizarNome(long id, String nome) {
		Usuario user = getById(id);
		if (user == null) {
			return false;
		}
		user.setNome(nome);
		usuarioRepository.save(user);

		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

		UsuarioDetails details = (UsuarioDetails) authentication.getPrincipal();
		details.getUsuario().setNome(nome);
		return true;
	}

	public boolean atualizarSenha(long id, String senha) {
		Usuario user = getById(id);
		if (user == null) {
			return false;
		}
		user.setSenha(encoder.encode(senha));
		usuarioRepository.save(user);

		return true;
	}

	public boolean atualizarTelefone(long id, String telefone) {
		Usuario user = getById(id);
		if (user == null) {
			return false;
		}
		user.setTelefone((telefone));
		usuarioRepository.save(user);
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

		UsuarioDetails details = (UsuarioDetails) authentication.getPrincipal();
		details.getUsuario().setTelefone(telefone);

		return true;
	}

	@Override
	public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {

		Usuario usuario = usuarioRepository.findByEmailIgnoreCase(username)
				.orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado"));

		return new UsuarioDetails(usuario);
	}

	public List<Usuario> buscarPsicopedagogos() {
		return usuarioRepository.findByPerfil("PSICOPEDAGOGO");
	}

}
