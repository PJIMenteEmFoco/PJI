package br.edu.ifsp.mef.service;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;

import br.edu.ifsp.mef.model.ConviteTurma;
import br.edu.ifsp.mef.model.Turma;
import br.edu.ifsp.mef.repository.ConviteTurmaRepository;

@Service
public class ConviteService {

    private static final Logger log = LoggerFactory.getLogger(ConviteService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern ID_LEGADO = Pattern.compile("[0-9]{1,19}");
    private static final Pattern UUID_TOKEN = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private final ConviteTurmaRepository conviteRepository;
    private final EmailService emailService;

    public ConviteService(ConviteTurmaRepository conviteRepository, EmailService emailService) {
        this.conviteRepository = conviteRepository;
        this.emailService = emailService;
    }

    public ConviteTurma criarConvite(Long idTurma) {
        return salvarConvite(idTurma, null, LocalDateTime.now().plusHours(3));
    }

    public void enviarConvite(Turma turma, String emailInformado) {
        String email = emailInformado.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw new ConviteException("Informe um endereço de e-mail válido.");
        }

        ConviteTurma convite = salvarConvite(turma.getId(), email, LocalDateTime.now().plusDays(7));
        try {
            emailService.enviarConvite(email, turma.getNome(), convite.getToken());
        } catch (MailException e) {
            String categoria = e instanceof org.springframework.mail.MailAuthenticationException ? "AUTENTICACAO" : "ENVIO_OU_CONEXAO";
            Throwable causa = e.getMostSpecificCause();
            log.warn("SMTP convite {}: categoria={}, excecao={}, causa={}", convite.getId(), categoria,
                    e.getClass().getSimpleName(), causa.getClass().getSimpleName());
            throw new ConviteException("Não foi possível confirmar o envio do convite por e-mail.", e);
        }
    }

    private ConviteTurma salvarConvite(Long idTurma, String email, LocalDateTime expiracao) {
        ConviteTurma convite = new ConviteTurma();
        convite.setIdTurma(idTurma);
        convite.setEmail(email);
        convite.setToken(UUID.randomUUID().toString());
        convite.setExpiracao(expiracao);
        return conviteRepository.save(convite);
    }

    public boolean formatoValido(String token) {
        return UUID_TOKEN.matcher(token).matches() || ID_LEGADO.matcher(token).matches();
    }

    public ConviteTurma validarToken(String token) {
        ConviteTurma convite = conviteRepository.findByToken(token)
                .or(() -> buscarConviteLegado(token))
                .orElseThrow(() -> new ConviteException("Este convite é inválido ou já foi utilizado."));

        if (convite.getExpiracao() == null || !convite.getExpiracao().isAfter(LocalDateTime.now())) {
            throw new ConviteException("Este convite expirou. Peça um novo link ao professor.");
        }
        return convite;
    }

    private Optional<ConviteTurma> buscarConviteLegado(String token) {
        if (!ID_LEGADO.matcher(token).matches()) {
            return Optional.empty();
        }
        try {
            return conviteRepository.findByIdAndTokenIsNull(Long.valueOf(token));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    public void removerConvite(Long id) {
        conviteRepository.deleteById(id);
    }

    public static class ConviteException extends RuntimeException {
        public ConviteException(String mensagem) {
            super(mensagem);
        }

        public ConviteException(String mensagem, Throwable causa) {
            super(mensagem, causa);
        }
    }
}
