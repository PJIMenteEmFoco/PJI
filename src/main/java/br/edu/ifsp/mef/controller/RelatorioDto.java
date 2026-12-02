package br.edu.ifsp.mef.controller;

import java.time.LocalDateTime;

import br.edu.ifsp.mef.model.Aluno;
import br.edu.ifsp.mef.model.Atividade;
import br.edu.ifsp.mef.model.TentativaAtividade;
import br.edu.ifsp.mef.model.Usuario;

public record RelatorioDto(String id, String kind, Long sourceId, Long studentId, String studentName, String title,
		LocalDateTime finishedAt, LocalDateTime updatedAt, String author, String type, Integer correct,
		Integer total, Integer errors, Integer score, Integer seconds, String observations, String strategies,
		String nextSteps, Long taskId) {

	public static RelatorioDto daTentativa(TentativaAtividade tentativa) {
		Atividade atividade = tentativa.getAtividade();
		Aluno aluno = tentativa.getAluno();
		int total = tentativa.getTotal();
		int acertos = tentativa.getAcertos();
		int erros = Math.max(0, total - acertos - tentativa.getParciais());
		int percentual = tentativa.getPercentual();
		Usuario autor = atividade.getProfessor();
		if (autor == null) {
			autor = atividade.getPsicopedagogo();
		}
		return new RelatorioDto("automatico-" + tentativa.getId(), "automatico", tentativa.getId(),
				aluno.getId(), aluno.getNome(), atividade.getNome(), tentativa.getFinalizadaEm(), null,
				autor == null ? "Sistema" : autor.getNome(),
				atividade.getTipoAtividade() == null ? "" : atividade.getTipoAtividade().name(), acertos, total,
				erros, percentual, tentativa.getSegundos(), null, null, null, atividade.getId());
	}
}
