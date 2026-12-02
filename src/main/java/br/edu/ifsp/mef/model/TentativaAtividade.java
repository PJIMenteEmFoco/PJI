package br.edu.ifsp.mef.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.FetchType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.OrderColumn;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
public class TentativaAtividade {
	@Id
	@GeneratedValue
	private Long id;
	@ManyToOne(optional = false, fetch = FetchType.LAZY)
	@JoinColumn(name = "id_atividade")
	private Atividade atividade;
	@ManyToOne(optional = false, fetch = FetchType.LAZY)
	@JoinColumn(name = "id_aluno")
	private Aluno aluno;
	private int acertos;
	private int total;
	private int segundos;
	private LocalDateTime finalizadaEm = LocalDateTime.now();
	private Integer xpRecebido = 0;
	@ElementCollection
	@CollectionTable(name = "tentativa_avaliacao_leitura", joinColumns = @JoinColumn(name = "id_tentativa"))
	@OrderColumn(name = "ordem")
	private List<AvaliacaoRespostaLeitura> avaliacoesLeitura = new ArrayList<>();

	public List<AvaliacaoRespostaLeitura> getAvaliacoesLeitura() {
		return avaliacoesLeitura;
	}

	public int getParciais() {
		if (atividade == null || atividade.getTipoAtividade() != TipoAtividade.LEITURA_GUIADA) {
			return 0;
		}
		return (int) avaliacoesLeitura.stream()
				.filter(a -> a.getClassificacao() == RespostaPerguntaLeituraGuiada.PARCIAL).count();
	}

	public int getPercentual() {
		return total <= 0 ? 0 : (int) Math.round((acertos + 0.5 * getParciais()) * 100 / total);
	}

	public Long getId() {
		return id;
	}

	public Atividade getAtividade() {
		return atividade;
	}

	public void setAtividade(Atividade a) {
		atividade = a;
	}

	public Aluno getAluno() {
		return aluno;
	}

	public void setAluno(Aluno a) {
		aluno = a;
	}

	public int getAcertos() {
		return acertos;
	}

	public void setAcertos(int a) {
		acertos = a;
	}

	public int getTotal() {
		return total;
	}

	public void setTotal(int t) {
		total = t;
	}

	public int getSegundos() {
		return segundos;
	}

	public void setSegundos(int s) {
		segundos = s;
	}

	public LocalDateTime getFinalizadaEm() {
		return finalizadaEm;
	}

	public int getXpRecebido() {
		return xpRecebido == null ? 0 : xpRecebido;
	}

	public void setXpRecebido(Integer xpRecebido) {
		this.xpRecebido = xpRecebido;
	}
}
