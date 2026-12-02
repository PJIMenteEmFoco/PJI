package br.edu.ifsp.mef.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.UriComponentsBuilder;
import br.edu.ifsp.mef.model.CodigoVerificacao;
import br.edu.ifsp.mef.model.Usuario;
import br.edu.ifsp.mef.repository.CodigoVerificacaoRepository;
import br.edu.ifsp.mef.repository.UsuarioRepository;

@Service
public class EmailService {

	private static final Logger log = LoggerFactory.getLogger(EmailService.class);

	@Autowired
	UsuarioRepository usuarioRepository;
	@Autowired
	CodigoVerificacaoRepository codigoVerificacaoRepository;
	@Autowired
	UsuarioDetailsService usuarioService;
	@Autowired
	JavaMailSender mailSender;
	@Autowired
	SecureRandom random;
	@Value("${mef.convites.url-base:http://localhost:8081}")
	private String urlBaseConvites;
    @Value("${spring.mail.username:}")
    private String remetente;

	public void enviarConvite(String destinatario, String nomeTurma, String token) {
		String link = UriComponentsBuilder.fromUriString(urlBaseConvites).pathSegment("convite", token)
				.build().toUriString();

		SimpleMailMessage mensagem = new SimpleMailMessage();
		if (remetente == null || remetente.isBlank()) throw new org.springframework.mail.MailAuthenticationException("Remetente SMTP não configurado");
        mensagem.setFrom(remetente);
        mensagem.setTo(destinatario);
		mensagem.setSubject("Convite para a turma " + nomeTurma + " - Mente em Foco");
		mensagem.setText("Olá!\n\n"
				+ "Você foi convidado(a) para participar da turma " + nomeTurma + " no Mente em Foco.\n"
				+ "Código do convite: " + token + "\n\n"
                + "Acesse o link abaixo para entrar:\n" + link + "\n\n"
				+ "Se você não esperava este e-mail, pode ignorá-lo.");
		mailSender.send(mensagem);
	}

	@Async
	public void enviarEmailRecuperacaoConta(String email, String assunto, String texto, String link, Long id) {

		SimpleMailMessage mensagem = new SimpleMailMessage();

		mensagem.setTo(email);
		mensagem.setSubject("Recuperação de conta - Mente em Foco");
		mensagem.setText("Ola! /n/n" + "Você desativou sua conta, caso tenha sido um acidente, "
				+ "clique no link abaixo para reativa-la" + link + usuarioService.getById(id));

		mailSender.send(mensagem);
	}

	@Async
	public void enviarCodigoRecuperacao(String email, String codigo, String nome) {

		SimpleMailMessage mensagem = new SimpleMailMessage();

		mensagem.setTo(email);
		mensagem.setSubject("Recuperação de senha - Mente em Foco");

		mensagem.setText("Olá! " + nome + "\n\n" + "Seu código para recuperação de senha é: " + codigo + "\n\n"
				+ "Se você não solicitou essa recuperação, ignore este e-mail.");

		mailSender.send(mensagem);
	}

	public void envioNotificacaoAtividade(String email) {
		SimpleMailMessage mensagem = new SimpleMailMessage();
		mensagem.setTo(email);
		mensagem.setSubject("Nova atividade - Mente em Foco");
		mensagem.setText("Olá!\n\nHá uma nova atividade disponível na página de tarefas do Mente em Foco.");
		mailSender.send(mensagem);
	}

	@TransactionalEventListener
	void enviarNotificacaoAposPublicacao(NotificacaoService.NovaAtividadePorEmail evento) {
		try {
			envioNotificacaoAtividade(evento.email());
		} catch (MailException e) {
			log.warn("Falha ao enviar notificação da atividade {} por e-mail ({})",
					evento.atividadeId(), e.getClass().getSimpleName());
		}
	}

	public String gerarCodigo() {
		return String.format("%06d", random.nextInt(1000000));
	}

	public String salvarCodigoVerificacao(String email) {
		CodigoVerificacao codigo = new CodigoVerificacao();
		codigo.setCodigo(gerarCodigo());
		codigo.setExpiracao(LocalDateTime.now().plusMinutes(10));
		codigo.setUtilizado(false);
		codigo.setUsuario(usuarioService.getByEmail(email));
		return codigo.getCodigo();
	}

	public boolean verificarCodigo(String codigo, String email) {
		Usuario usuario = usuarioRepository.findByEmailIgnoreCase(email).orElse(null);
		CodigoVerificacao verificacao = codigoVerificacaoRepository.findByUsuario(usuario).orElse(null);

		if (verificacao == null) {
			return false;
		}

		if (verificacao.isUtilizado()) {
			return false;
		}

		if (LocalDateTime.now().isAfter(verificacao.getExpiracao())) {
			return false;
		}

		if (!verificacao.getCodigo().equals(codigo)) {
			return false;
		}

		excluirCodigoVerificacao(verificacao);
		return true;
	}

	public void excluirCodigoVerificacao(CodigoVerificacao codigo) {
		codigoVerificacaoRepository.delete(codigo);
	}
}
