package br.edu.ifsp.mef.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import br.edu.ifsp.mef.model.UsuarioDetails;
import br.edu.ifsp.mef.service.ConviteService;
import br.edu.ifsp.mef.service.ConviteService.ConviteException;
import br.edu.ifsp.mef.service.TurmaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Controller
public class LinkAcessoController {

    public static final String CAMINHO_CONVITE = "/convite/";
    public static final String TOKEN_PENDENTE = "tokenConvitePendente";

    private final TurmaService turmaService;
    private final ConviteService conviteService;

    public LinkAcessoController(TurmaService turmaService, ConviteService conviteService) {
        this.turmaService = turmaService;
        this.conviteService = conviteService;
    }

    @GetMapping(CAMINHO_CONVITE + "{token}")
    public String acessarConvite(@PathVariable String token, @AuthenticationPrincipal UsuarioDetails usuario,
            HttpServletRequest request, HttpServletResponse response, RedirectAttributes redirectAttributes,
            Model model) {
        String destino = usuario == null ? "/login" : switch (usuario.getUsuario().getPerfil()) {
            case "ALUNO" -> "/aluno/dashboard";
            case "PROFESSOR" -> "/professor/turmas";
            case "PSICOPEDAGOGO" -> "/psicopedagogo/turmas";
            default -> "/";
        };
        try {
            if (!conviteService.formatoValido(token)) {
                throw new ConviteException("Este convite é inválido.");
            }
            if (usuario == null) {
                request.getSession().setAttribute(TOKEN_PENDENTE, token);
                return "redirect:/login";
            }
            String nomeTurma = turmaService.aceitarConvite(token, usuario.getId());
            String mensagem = "Você entrou na turma " + nomeTurma + ".";
            if ("/".equals(destino)) {
                model.addAttribute("mensagem", mensagem);
                model.addAttribute("destino", destino);
                return "convite";
            }
            redirectAttributes.addFlashAttribute("matriculaSucesso", mensagem);
            return "redirect:" + destino;
        } catch (ConviteException e) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("mensagem", e.getMessage());
            model.addAttribute("destino", destino);
            return "convite";
        }
    }
}
